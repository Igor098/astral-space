package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class ItemPortConfigurationTest {
    private static final ItemPortId FIRST = new ItemPortId("input");
    private static final ItemPortId SECOND = new ItemPortId("output");
    private static final ItemPortId THIRD = new ItemPortId("service");
    private static final ItemPortId UNKNOWN = new ItemPortId("unknown");

    private PortConfiguration<ItemPortId, ItemPortMode> createConfiguration() {
        return new PortConfiguration<>(
            Map.of(FIRST, INPUT, SECOND, OUTPUT), DISABLED, ignored -> {
        }
        );
    }

    private PortPolicy<ItemPortId, ItemPortMode> createPolicy(
        PortConfiguration<ItemPortId, ItemPortMode> configuration
    )
    {
        return new ConfigurablePortPolicy<>(
            Map.of(
                FIRST,
                Set.of(INPUT, SERVICE, DISABLED),
                SECOND,
                Set.of(OUTPUT, DISABLED),
                THIRD,
                Set.of(SERVICE, DISABLED)
            ), DISABLED, configuration::getMode, id -> true
        );
    }

    @Test
    void shouldReturnInitialPortModes() {
        PortConfiguration<ItemPortId, ItemPortMode> configuration = createConfiguration();

        assertAll(
            () -> assertEquals(INPUT, configuration.getMode(FIRST)),
            () -> assertEquals(OUTPUT, configuration.getMode(SECOND)),
            () -> assertEquals(Map.of(FIRST, INPUT, SECOND, OUTPUT), configuration.snapshot())
        );
    }

    @Test
    void shouldAcceptEmptyInitialModesAndNotAddMissingPort() {
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(), DISABLED, ignored -> {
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
                () -> new PortConfiguration<ItemPortId, ItemPortMode>(
                    null, DISABLED, ignored -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<ItemPortId, ItemPortMode>(Map.of(), DISABLED, null)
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
                () -> new PortConfiguration<ItemPortId, ItemPortMode>(
                    nullKey, DISABLED, ignored -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<ItemPortId, ItemPortMode>(
                    nullValue, DISABLED, ignored -> {
                }
                )
            )
        );
    }

    @Test
    void shouldDefensivelyCopyInitialModes() {
        Map<ItemPortId, ItemPortMode> source = new HashMap<>(Map.of(FIRST, INPUT));
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            source, DISABLED, ignored -> {
        }
        );
        source.put(FIRST, SERVICE);
        source.put(SECOND, OUTPUT);

        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
    }

    @Test
    void shouldNotNotifyOnConstructionOrReads() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = createConfiguration();
        Map<ItemPortId, ItemPortMode> previous = configuration.snapshot();

        assertTrue(configuration.changeMode(FIRST, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT, SECOND, OUTPUT), previous);
        assertEquals(Map.of(FIRST, SERVICE, SECOND, OUTPUT), configuration.snapshot());
    }

    @Test
    void shouldChangeAllowedModeAndNotify() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), DISABLED, changes::add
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );

        assertFalse(configuration.changeMode(FIRST, OUTPUT, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldNotNotifyWhenModeAlreadySelected() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );

        assertFalse(configuration.changeMode(FIRST, INPUT, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectUnknownPort() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );

        assertFalse(configuration.changeMode(UNKNOWN, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRejectChangesWithFixedPolicy() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );
        PortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(Map.of(FIRST, INPUT), DISABLED, id -> true);

        assertFalse(configuration.changeMode(FIRST, SERVICE, policy));
        assertFalse(configuration.changeMode(FIRST, INPUT, policy));
        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldAllowConfigurationWhilePortIsUnavailable() {
        PortConfiguration<ItemPortId, ItemPortMode> configuration = createConfiguration();
        PortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(
                FIRST,
                Set.of(INPUT, SERVICE)
            ), DISABLED, configuration::getMode, id -> false
        );

        assertFalse(policy.isAvailable(FIRST));
        assertTrue(configuration.changeMode(FIRST, SERVICE, policy));
        assertEquals(SERVICE, configuration.getMode(FIRST));
    }

    @Test
    void shouldRejectNullChangeArguments() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(configuration);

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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(), DISABLED, changes::add
        );

        assertTrue(configuration.changeMode(THIRD, SERVICE, createPolicy(configuration)));
        assertEquals(Map.of(THIRD, SERVICE), configuration.snapshot());
        assertEquals(List.of(THIRD), changes);
    }

    @Test
    void shouldTreatMissingPortDisabledModeAsNoChange() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(), DISABLED, changes::add
        );

        assertFalse(configuration.changeMode(THIRD, DISABLED, createPolicy(configuration)));
        assertTrue(configuration.snapshot().isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldNotifyOnlyChangedPortsInChangeOrder() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), DISABLED, changes::add
        );
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(configuration);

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
        AtomicReference<PortConfiguration<ItemPortId, ItemPortMode>> reference = new AtomicReference<>();
        List<ItemPortMode> observed = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT), DISABLED, id -> {
            changes.add(id);
            throw failure;
        }
        );
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(configuration);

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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), DISABLED, changes::add
        );

        configuration.restoreModes(Map.of(FIRST, SERVICE), createPolicy(configuration));

        assertEquals(Map.of(FIRST, SERVICE, SECOND, OUTPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldIgnoreForbiddenAndUnknownRestoredModes() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), DISABLED, changes::add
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );

        configuration.restoreModes(Map.of(), createPolicy(configuration));

        assertEquals(Map.of(FIRST, INPUT), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldRestoreRegisteredPortMissingFromInitialModes() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(), DISABLED, changes::add
        );

        configuration.restoreModes(Map.of(THIRD, SERVICE), createPolicy(configuration));

        assertEquals(Map.of(THIRD, SERVICE), configuration.snapshot());
        assertTrue(changes.isEmpty());
    }

    @Test
    void shouldExplicitlyRestoreDisabledForKnownPorts() {
        List<ItemPortId> changes = new ArrayList<>();
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(
                FIRST,
                INPUT,
                SECOND,
                OUTPUT
            ), DISABLED, changes::add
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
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
        PortConfiguration<ItemPortId, ItemPortMode> configuration = new PortConfiguration<>(
            Map.of(FIRST, INPUT),
            DISABLED,
            changes::add
        );
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(configuration);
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
