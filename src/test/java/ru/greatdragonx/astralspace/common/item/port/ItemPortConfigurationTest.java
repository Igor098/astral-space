package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class ItemPortConfigurationTest {
    private static final ItemPortId FIRST = new ItemPortId("input");
    private static final ItemPortId SECOND = new ItemPortId("output");
    private static final ItemPortId THIRD = new ItemPortId("service");
    private static final ItemPortId UNKNOWN = new ItemPortId("unknown");

    private ItemPortConfiguration createConfiguration() {
        return new ItemPortConfiguration(
            Map.of(FIRST, INPUT, SECOND, OUTPUT), ignored -> {
        }
        );
    }

    private ItemPortPolicy createPolicy(ItemPortConfiguration configuration) {
        return new ConfigurableItemPortPolicy(
            Map.of(
                FIRST,
                Set.of(INPUT, SERVICE, DISABLED),
                SECOND,
                Set.of(OUTPUT, DISABLED),
                THIRD,
                Set.of(SERVICE, DISABLED)
            ), configuration::getMode, id -> true
        );
    }

    @Test
    void shouldReturnInitialPortModes() {
        ItemPortConfiguration configuration = createConfiguration();

        assertAll(
            () -> assertEquals(INPUT, configuration.getMode(FIRST)),
            () -> assertEquals(OUTPUT, configuration.getMode(SECOND)),
            () -> assertEquals(Map.of(FIRST, INPUT, SECOND, OUTPUT), configuration.snapshot())
        );
    }

    @Test
    void shouldAcceptEmptyInitialModesAndNotAddMissingPort() {
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(), ignored -> {
        }
        );

        assertEquals(DISABLED, configuration.getMode(UNKNOWN));
        assertTrue(configuration.snapshot().isEmpty());
    }

    @Test
    void shouldRejectNullPortId() {
        assertThrows(NullPointerException.class, () -> createConfiguration().getMode(null));
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortConfiguration(
                    null, ignored -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortConfiguration(Map.of(), null)
            )
        );
    }

    @Test
    void shouldRejectNullKeysAndValues() {
        Map<ItemPortId, ItemPortMode> nullKey = new HashMap<>();
        nullKey.put(null, INPUT);
        Map<ItemPortId, ItemPortMode> nullValue = new HashMap<>();
        nullValue.put(FIRST, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortConfiguration(
                    nullKey, ignored -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortConfiguration(
                    nullValue, ignored -> {
                }
                )
            )
        );
    }

    @Test
    void shouldDefensivelyCopyInitialModes() {
        Map<ItemPortId, ItemPortMode> source = new HashMap<>(Map.of(FIRST, INPUT));
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            source, ignored -> {
        }
        );
        source.put(FIRST, SERVICE);
        source.put(SECOND, OUTPUT);

        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
    }

    @Test
    void shouldNotNotifyOnConstructionOrReads() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        assertEquals(INPUT, configuration.getMode(FIRST));
        assertEquals(DISABLED, configuration.getMode(UNKNOWN));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldReturnUnmodifiableSnapshot() {
        Map<ItemPortId, ItemPortMode> snapshot = createConfiguration().snapshot();

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.put(FIRST, SERVICE)
            ),
            () -> assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(FIRST)),
            () -> assertThrows(UnsupportedOperationException.class, snapshot::clear)
        );
    }

    @Test
    void shouldKeepPreviousSnapshotsUnchanged() {
        ItemPortConfiguration configuration = createConfiguration();
        Map<ItemPortId, ItemPortMode> previous = configuration.snapshot();

        assertTrue(configuration.changeMode(FIRST, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT, SECOND, OUTPUT), previous);
        assertEquals(Map.of(FIRST, SERVICE, SECOND, OUTPUT), configuration.snapshot());
    }

    @Test
    void shouldChangeAllowedModeAndNotify() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), changes::add
        );

        assertTrue(configuration.changeMode(FIRST, SERVICE, createPolicy(configuration)));
        assertAll(
            () -> assertEquals(SERVICE, configuration.getMode(FIRST)),
            () -> assertEquals(OUTPUT, configuration.getMode(SECOND)),
            () -> assertEquals(List.of(FIRST), changes)
        );
    }

    @Test
    void shouldRejectForbiddenModeWithoutChanges() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        assertFalse(configuration.changeMode(FIRST, OUTPUT, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldNotNotifyWhenModeAlreadySelected() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        assertFalse(configuration.changeMode(FIRST, INPUT, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectUnknownPort() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        assertFalse(configuration.changeMode(UNKNOWN, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectChangesWithFixedPolicy() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );
        ItemPortPolicy policy = new FixedItemPortPolicy(Map.of(FIRST, INPUT), id -> true);

        assertFalse(configuration.changeMode(FIRST, SERVICE, policy));
        assertFalse(configuration.changeMode(FIRST, INPUT, policy));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldAllowConfigurationWhilePortIsUnavailable() {
        ItemPortConfiguration configuration = createConfiguration();
        ItemPortPolicy policy = new ConfigurableItemPortPolicy(
            Map.of(
                FIRST,
                Set.of(INPUT, SERVICE)
            ), configuration::getMode, id -> false
        );

        assertFalse(policy.isAvailable(FIRST));
        assertTrue(configuration.changeMode(FIRST, SERVICE, policy));
        assertEquals(SERVICE, configuration.getMode(FIRST));
    }

    @Test
    void shouldRejectNullChangeArguments() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );
        ItemPortPolicy policy = createPolicy(configuration);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(null, SERVICE, policy)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(FIRST, null, policy)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(FIRST, SERVICE, null)
            )
        );
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldConfigureRegisteredPortMissingFromInitialModes() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(Map.of(), changes::add);

        assertTrue(configuration.changeMode(THIRD, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(THIRD, SERVICE), configuration.snapshot());
        assertEquals(List.of(THIRD), changes);
    }

    @Test
    void shouldTreatMissingPortDisabledModeAsNoChange() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(Map.of(), changes::add);

        assertFalse(configuration.changeMode(THIRD, DISABLED, createPolicy(configuration)));
        assertTrue(configuration.snapshot().isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldNotifyOnlyChangedPortsInChangeOrder() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), changes::add
        );
        ItemPortPolicy policy = createPolicy(configuration);

        assertTrue(configuration.changeMode(FIRST, SERVICE, policy));
        assertTrue(configuration.changeMode(SECOND, DISABLED, policy));
        assertFalse(configuration.changeMode(FIRST, OUTPUT, policy));
        assertFalse(configuration.changeMode(FIRST, SERVICE, policy));
        assertTrue(configuration.changeMode(FIRST, DISABLED, policy));
        assertEquals(List.of(FIRST, SECOND, FIRST), changes);
        assertEquals(Map.of(FIRST, DISABLED, SECOND, DISABLED), configuration.snapshot());
    }

    @Test
    void shouldNotifyAfterNewModeIsStored() {
        AtomicReference<ItemPortConfiguration> reference = new AtomicReference<>();
        List<ItemPortMode> observed = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            id -> observed.add(reference.get().getMode(id))
        );
        reference.set(configuration);

        assertTrue(configuration.changeMode(FIRST, SERVICE, createPolicy(configuration)));
        assertEquals(List.of(SERVICE), observed);
    }

    @Test
    void shouldKeepNewModeWhenCallbackThrows() {
        RuntimeException failure = new IllegalStateException("callback failed");
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT), id -> {
            changes.add(id);
            throw failure;
        }
        );
        ItemPortPolicy policy = createPolicy(configuration);

        assertSame(
            failure,
            assertThrows(
                RuntimeException.class,
                () -> configuration.changeMode(FIRST, SERVICE, policy)
            )
        );
        assertEquals(Map.of(FIRST, SERVICE), configuration.snapshot());
        assertEquals(List.of(FIRST), changes);
        assertFalse(configuration.changeMode(FIRST, SERVICE, policy));
        assertEquals(List.of(FIRST), changes);
    }

    @Test
    void shouldRestoreAllowedModesWithoutNotification() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), changes::add
        );

        configuration.restoreModes(Map.of(FIRST, SERVICE), createPolicy(configuration));

        assertEquals(Map.of(FIRST, SERVICE, SECOND, OUTPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldIgnoreForbiddenAndUnknownRestoredModes() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), changes::add
        );

        configuration.restoreModes(
            Map.of(FIRST, OUTPUT, UNKNOWN, SERVICE),
            createPolicy(configuration)
        );

        assertEquals(Map.of(FIRST, INPUT, SECOND, OUTPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldKeepModesWhenRestoredMapIsEmpty() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        configuration.restoreModes(Map.of(), createPolicy(configuration));

        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRestoreRegisteredPortMissingFromInitialModes() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(Map.of(), changes::add);

        configuration.restoreModes(Map.of(THIRD, SERVICE), createPolicy(configuration));

        assertEquals(Map.of(THIRD, SERVICE), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldExplicitlyRestoreDisabledForKnownPorts() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        configuration.restoreModes(
            Map.of(FIRST, DISABLED, THIRD, DISABLED),
            createPolicy(configuration)
        );

        assertEquals(Map.of(FIRST, DISABLED, THIRD, DISABLED), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRestoreMultiplePortsIndependently() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), changes::add
        );

        configuration.restoreModes(
            Map.of(
                FIRST,
                SERVICE,
                SECOND,
                DISABLED,
                THIRD,
                INPUT,
                UNKNOWN,
                OUTPUT
            ), createPolicy(configuration)
        );

        assertEquals(Map.of(FIRST, SERVICE, SECOND, DISABLED), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectNullRestoreArguments() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(null, createPolicy(configuration))
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(Map.of(FIRST, SERVICE), null)
            )
        );
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectMalformedMapBeforeChangingState() {
        List<ItemPortId> changes = new ArrayList<>();
        ItemPortConfiguration configuration = new ItemPortConfiguration(
            Map.of(FIRST, INPUT),
            changes::add
        );
        ItemPortPolicy policy = createPolicy(configuration);
        Map<ItemPortId, ItemPortMode> nullKey = new LinkedHashMap<>();
        nullKey.put(FIRST, SERVICE);
        nullKey.put(null, INPUT);
        Map<ItemPortId, ItemPortMode> nullValue = new LinkedHashMap<>();
        nullValue.put(FIRST, SERVICE);
        nullValue.put(SECOND, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(nullKey, policy)
            ),
            () -> assertEquals(Map.of(FIRST, INPUT), configuration.snapshot()),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(nullValue, policy)
            ),
            () -> assertEquals(Map.of(FIRST, INPUT), configuration.snapshot()),
            () -> assertTrue(changes.isEmpty())
        );
    }
}
