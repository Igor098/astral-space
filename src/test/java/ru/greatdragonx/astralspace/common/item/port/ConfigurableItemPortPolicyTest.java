package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class ConfigurableItemPortPolicyTest {
    private static final ItemPortId PORT = new ItemPortId("main");
    private static final ItemPortId UNKNOWN = new ItemPortId("unknown");
    private static final Set<ItemPortMode> ALL_MODES = Set.of(INPUT, OUTPUT, DISABLED, SERVICE);

    private ConfigurablePortPolicy<ItemPortId, ItemPortMode> createPolicy(Map<ItemPortId, Set<ItemPortMode>> allowed) {
        return new ConfigurablePortPolicy<>(allowed, DISABLED, id -> INPUT, id -> true);
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ConfigurablePortPolicy<ItemPortId, ItemPortMode>(null, DISABLED, id -> INPUT, id -> true)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ConfigurablePortPolicy<ItemPortId, ItemPortMode>(
                    Map.of(PORT, ALL_MODES), DISABLED, null, id -> true
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ConfigurablePortPolicy<ItemPortId, ItemPortMode>(
                    Map.of(PORT, ALL_MODES), DISABLED, id -> INPUT, null
                )
            )
        );
    }

    @Test
    void shouldRejectNullPortIdInConfiguration() {
        Map<ItemPortId, Set<ItemPortMode>> allowed = new HashMap<>();
        allowed.put(null, ALL_MODES);

        assertThrows(NullPointerException.class, () -> createPolicy(allowed));
    }

    @Test
    void shouldRejectNullAllowedModesSet() {
        Map<ItemPortId, Set<ItemPortMode>> allowed = new HashMap<>();
        allowed.put(PORT, null);

        assertThrows(NullPointerException.class, () -> createPolicy(allowed));
    }

    @Test
    void shouldRejectNullModeInsideAllowedSet() {
        Set<ItemPortMode> modes = new HashSet<>();
        modes.add(INPUT);
        modes.add(null);

        assertThrows(NullPointerException.class, () -> createPolicy(Map.of(PORT, modes)));
    }

    @Test
    void shouldRejectEmptyAllowedModesSet() {
        assertThrows(IllegalArgumentException.class, () -> createPolicy(Map.of(PORT, Set.of())));
    }

    @Test
    void shouldSupportEmptyPortConfiguration() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(), DISABLED, id -> {
            throw new AssertionError();
        }, id -> {
            throw new AssertionError();
        }
        );

        assertAll(
            () -> assertEquals(DISABLED, policy.getMode(PORT)),
            () -> assertFalse(policy.isAvailable(PORT)),
            () -> assertFalse(policy.canChangeMode(PORT, INPUT)),
            () -> assertFalse(policy.allowsInsert(PORT)),
            () -> assertFalse(policy.allowsExtract(PORT))
        );
    }

    @Test
    void shouldAcceptSingleAllowedMode() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(Map.of(PORT, Set.of(INPUT)));

        assertEquals(INPUT, policy.getMode(PORT));
        assertTrue(policy.canChangeMode(PORT, INPUT));
        assertFalse(policy.canChangeMode(PORT, DISABLED));
    }

    @Test
    void shouldAcceptAllowedModesWithoutDisabled() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(Map.of(PORT, Set.of(INPUT, SERVICE)));

        assertAll(
            () -> assertEquals(INPUT, policy.getMode(PORT)),
            () -> assertTrue(policy.canChangeMode(PORT, SERVICE)),
            () -> assertFalse(policy.canChangeMode(PORT, DISABLED))
        );
    }

    @Test
    void shouldDefensivelyCopyAllowedModesAndSets() {
        Set<ItemPortMode> modes = EnumSet.of(INPUT, SERVICE);
        Map<ItemPortId, Set<ItemPortMode>> allowed = new HashMap<>(Map.of(PORT, modes));
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(allowed);
        modes.remove(INPUT);
        modes.add(OUTPUT);
        allowed.clear();
        allowed.put(UNKNOWN, Set.of(INPUT));

        assertAll(
            () -> assertEquals(INPUT, policy.getMode(PORT)),
            () -> assertTrue(policy.canChangeMode(PORT, SERVICE)),
            () -> assertFalse(policy.canChangeMode(PORT, OUTPUT)),
            () -> assertFalse(policy.canChangeMode(UNKNOWN, INPUT)),
            () -> assertFalse(policy.isAvailable(UNKNOWN))
        );
    }

    @Test
    void shouldNotCallDependenciesDuringConstruction() {
        AtomicInteger modeChecks = new AtomicInteger();
        AtomicInteger availabilityChecks = new AtomicInteger();
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES), DISABLED, id -> {
            modeChecks.incrementAndGet();
            return INPUT;
        }, id -> {
            availabilityChecks.incrementAndGet();
            return true;
        }
        );

        assertEquals(0, modeChecks.get());
        assertEquals(0, availabilityChecks.get());
        assertEquals(INPUT, policy.getMode(PORT));
        assertTrue(policy.isAvailable(PORT));
        assertEquals(1, modeChecks.get());
        assertEquals(1, availabilityChecks.get());
    }

    @Test
    void shouldObserveEveryAllowedModeWithoutRecreation() {
        AtomicReference<ItemPortMode> mode = new AtomicReference<>(INPUT);
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> mode.get(),
            id -> true
        );

        for (ItemPortMode current : ItemPortMode.values()) {
            mode.set(current);
            assertAll(
                () -> assertEquals(current, policy.getMode(PORT)),
                () -> assertEquals(current == INPUT, policy.allowsInsert(PORT)),
                () -> assertEquals(
                    current == OUTPUT || current == SERVICE,
                    policy.allowsExtract(PORT)
                )
            );
        }
    }

    @Test
    void shouldDisableMissingCurrentMode() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> null,
            id -> true
        );

        assertEquals(DISABLED, policy.getMode(PORT));
        assertTrue(policy.isAvailable(PORT));
        assertFalse(policy.allowsInsert(PORT));
        assertFalse(policy.allowsExtract(PORT));
    }

    @Test
    void shouldDisableInvalidCurrentMode() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(
                PORT,
                Set.of(INPUT, DISABLED)
            ), DISABLED, id -> SERVICE, id -> true
        );

        assertEquals(DISABLED, policy.getMode(PORT));
        assertTrue(policy.isAvailable(PORT));
        assertFalse(policy.allowsInsert(PORT));
        assertFalse(policy.allowsExtract(PORT));
    }

    @Test
    void shouldDisableInvalidOrMissingModeEvenWithoutDisabledInAllowedModes() {
        AtomicReference<ItemPortMode> mode = new AtomicReference<>(OUTPUT);
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(
                PORT,
                Set.of(INPUT, SERVICE)
            ), DISABLED, id -> mode.get(), id -> true
        );

        assertEquals(DISABLED, policy.getMode(PORT));
        assertFalse(policy.canChangeMode(PORT, DISABLED));
        assertTrue(policy.isAvailable(PORT));
        assertFalse(policy.allowsInsert(PORT));
        assertFalse(policy.allowsExtract(PORT));
        mode.set(null);
        assertEquals(DISABLED, policy.getMode(PORT));
        assertFalse(policy.allowsInsert(PORT));
        assertFalse(policy.allowsExtract(PORT));
    }

    @Test
    void shouldDenyUnknownPortWithoutCallingProviders() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> {
                throw new AssertionError();
            },
            id -> {
                throw new AssertionError();
            }
        );

        assertAll(
            () -> assertEquals(DISABLED, policy.getMode(UNKNOWN)),
            () -> assertFalse(policy.isAvailable(UNKNOWN)),
            () -> assertFalse(policy.allowsInsert(UNKNOWN)),
            () -> assertFalse(policy.allowsExtract(UNKNOWN)),
            () -> assertFalse(policy.canChangeMode(UNKNOWN, INPUT))
        );
    }

    @Test
    void shouldNotCheckAvailabilityDuringModeLookup() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> SERVICE,
            id -> {
                throw new AssertionError();
            }
        );

        assertEquals(SERVICE, policy.getMode(PORT));
    }

    @Test
    void shouldPropagateModeProviderException() {
        RuntimeException failure = new IllegalStateException("mode provider failed");
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> {
                throw failure;
            },
            id -> true
        );

        assertSame(failure, assertThrows(RuntimeException.class, () -> policy.getMode(PORT)));
    }

    @Test
    void shouldRespectDynamicAvailabilityWithoutCallingModeProvider() {
        AtomicBoolean available = new AtomicBoolean(true);
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> {
                throw new AssertionError();
            },
            id -> available.get()
        );

        assertTrue(policy.isAvailable(PORT));
        available.set(false);
        assertFalse(policy.isAvailable(PORT));
        available.set(true);
        assertTrue(policy.isAvailable(PORT));
    }

    @Test
    void shouldPropagateAvailabilityException() {
        RuntimeException failure = new IllegalStateException("availability failed");
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, ALL_MODES),
            DISABLED,
            id -> INPUT,
            id -> {
                throw failure;
            }
        );

        assertSame(failure, assertThrows(RuntimeException.class, () -> policy.isAvailable(PORT)));
    }

    @Test
    void shouldAllowOnlyConfiguredModeChangesWithoutCallingDependencies() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(
                PORT,
                Set.of(INPUT, SERVICE)
            ), DISABLED, id -> {
            throw new AssertionError();
        }, id -> {
            throw new AssertionError();
        }
        );

        assertAll(
            () -> assertTrue(policy.canChangeMode(PORT, INPUT)),
            () -> assertTrue(policy.canChangeMode(PORT, SERVICE)),
            () -> assertFalse(policy.canChangeMode(PORT, OUTPUT)),
            () -> assertFalse(policy.canChangeMode(PORT, DISABLED))
        );
    }

    @Test
    void shouldAllowCurrentModeAndIgnoreAvailabilityWhenChangingMode() {
        AtomicBoolean available = new AtomicBoolean(true);
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(
                PORT,
                Set.of(INPUT, SERVICE)
            ), DISABLED, id -> INPUT, id -> available.get()
        );

        assertEquals(INPUT, policy.getMode(PORT));
        assertTrue(policy.canChangeMode(PORT, INPUT));
        assertTrue(policy.canChangeMode(PORT, SERVICE));
        available.set(false);
        assertFalse(policy.isAvailable(PORT));
        assertTrue(policy.canChangeMode(PORT, INPUT));
        assertTrue(policy.canChangeMode(PORT, SERVICE));
        assertFalse(policy.canChangeMode(PORT, OUTPUT));
    }

    @Test
    void shouldRejectNullPortArguments() {
        ConfigurablePortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(Map.of(PORT, ALL_MODES));

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> policy.getMode(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.isAvailable(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.canChangeMode(null, INPUT)),
            () -> assertThrows(NullPointerException.class, () -> policy.canChangeMode(PORT, null)),
            () -> assertThrows(
                NullPointerException.class,
                () -> policy.canChangeMode(UNKNOWN, null)
            ),
            () -> assertThrows(NullPointerException.class, () -> policy.allowsInsert(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.allowsExtract(null))
        );
    }
}
