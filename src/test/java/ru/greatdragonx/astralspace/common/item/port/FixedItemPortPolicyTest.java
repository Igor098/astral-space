package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class FixedItemPortPolicyTest {
    private static final ItemPortId IN = new ItemPortId("input");
    private static final ItemPortId OUT = new ItemPortId("output");
    private static final ItemPortId OFF = new ItemPortId("disabled");
    private static final ItemPortId MAINTENANCE = new ItemPortId("service");
    private static final ItemPortId UNKNOWN = new ItemPortId("unknown");

    private static final Map<ItemPortId, ItemPortMode> MODES = Map.of(
        IN,
        INPUT,
        OUT,
        OUTPUT,
        OFF,
        DISABLED,
        MAINTENANCE,
        SERVICE
    );

    @Test
    void shouldReturnConfiguredPortModes() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(MODES, DISABLED, id -> true);

        MODES.forEach((id, mode) -> assertEquals(mode, policy.getMode(id)));
    }

    @Test
    void shouldRespectFixedInputOutputAndServiceModes() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(MODES, DISABLED, id -> true);

        assertAll(
            () -> assertTrue(policy.allowsInsert(IN)),
            () -> assertFalse(policy.allowsExtract(IN)),
            () -> assertFalse(policy.allowsInsert(OUT)),
            () -> assertTrue(policy.allowsExtract(OUT)),
            () -> assertFalse(policy.allowsInsert(MAINTENANCE)),
            () -> assertTrue(policy.allowsExtract(MAINTENANCE))
        );
    }

    @Test
    void shouldDenyTransfersForDisabledPort() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(MODES, DISABLED, id -> true);

        assertAll(
            () -> assertTrue(policy.isAvailable(OFF)),
            () -> assertFalse(policy.allowsInsert(OFF)),
            () -> assertFalse(policy.allowsExtract(OFF))
        );
    }

    @Test
    void shouldDenyUnknownPortsWithoutCheckingAvailability() {
        AtomicInteger checks = new AtomicInteger();
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            MODES, DISABLED, id -> {
            checks.incrementAndGet();
            return true;
        }
        );

        assertAll(
            () -> assertEquals(DISABLED, policy.getMode(UNKNOWN)),
            () -> assertFalse(policy.isAvailable(UNKNOWN)),
            () -> assertFalse(policy.allowsInsert(UNKNOWN)),
            () -> assertFalse(policy.allowsExtract(UNKNOWN)),
            () -> assertEquals(0, checks.get())
        );
    }

    @Test
    void shouldNeverAllowChangingFixedPortMode() {
        for (boolean available : new boolean[]{true, false}) {
            FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(MODES, DISABLED, id -> available);
            for (ItemPortId portId : MODES.keySet()) {
                for (ItemPortMode mode : ItemPortMode.values()) {
                    assertFalse(policy.canChangeMode(portId, mode));
                    assertFalse(policy.canChangeMode(UNKNOWN, mode));
                }
            }
        }
    }

    @Test
    void shouldObserveDynamicAvailabilityChanges() {
        AtomicBoolean available = new AtomicBoolean(true);
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            MODES, DISABLED, id -> available.get()
        );

        assertTrue(policy.isAvailable(OUT));
        assertTrue(policy.allowsExtract(OUT));
        available.set(false);
        assertFalse(policy.isAvailable(OUT));
        assertFalse(policy.allowsExtract(OUT));
        assertEquals(OUTPUT, policy.getMode(OUT));
        available.set(true);
        assertTrue(policy.isAvailable(OUT));
    }

    @Test
    void shouldCheckAvailabilityIndependentlyForEachPort() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            MODES,
            DISABLED,
            id -> id.equals(IN) || id.equals(OFF)
        );

        assertAll(
            () -> assertTrue(policy.isAvailable(IN)),
            () -> assertTrue(policy.isAvailable(OFF)),
            () -> assertFalse(policy.isAvailable(OUT)),
            () -> assertFalse(policy.isAvailable(MAINTENANCE)),
            () -> assertEquals(SERVICE, policy.getMode(MAINTENANCE)),
            () -> assertEquals(OUTPUT, policy.getMode(OUT)),
            () -> assertTrue(policy.allowsInsert(IN)),
            () -> assertFalse(policy.allowsExtract(MAINTENANCE))
        );
    }

    @Test
    void shouldDefensivelyCopyPortConfiguration() {
        Map<ItemPortId, ItemPortMode> source = new HashMap<>(MODES);
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(source, DISABLED, id -> true);
        source.put(IN, SERVICE);
        source.remove(OUT);
        source.put(UNKNOWN, INPUT);

        assertAll(
            () -> assertEquals(INPUT, policy.getMode(IN)),
            () -> assertEquals(OUTPUT, policy.getMode(OUT)),
            () -> assertEquals(DISABLED, policy.getMode(UNKNOWN)),
            () -> assertFalse(policy.isAvailable(UNKNOWN))
        );
    }

    @Test
    void shouldSupportEmptyPortConfiguration() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            Map.of(), DISABLED, id -> {
            throw new AssertionError();
        }
        );

        assertAll(
            () -> assertEquals(DISABLED, policy.getMode(IN)),
            () -> assertFalse(policy.isAvailable(IN)),
            () -> assertFalse(policy.canChangeMode(IN, INPUT))
        );
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new FixedPortPolicy<ItemPortId, ItemPortMode>(null, DISABLED, id -> true)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new FixedPortPolicy<ItemPortId, ItemPortMode>(MODES, DISABLED, null)
            )
        );
    }

    @Test
    void shouldRejectNullPortIdsAndModesInConfiguration() {
        Map<ItemPortId, ItemPortMode> nullKey = new HashMap<>();
        nullKey.put(null, INPUT);
        Map<ItemPortId, ItemPortMode> nullValue = new HashMap<>();
        nullValue.put(IN, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new FixedPortPolicy<ItemPortId, ItemPortMode>(nullKey, DISABLED, id -> true)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new FixedPortPolicy<ItemPortId, ItemPortMode>(nullValue, DISABLED, id -> true)
            )
        );
    }

    @Test
    void shouldRejectNullArgumentsInPortOperations() {
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(MODES, DISABLED, id -> true);

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> policy.getMode(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.isAvailable(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.canChangeMode(null, INPUT)),
            () -> assertThrows(NullPointerException.class, () -> policy.canChangeMode(IN, null)),
            () -> assertThrows(
                NullPointerException.class,
                () -> policy.canChangeMode(UNKNOWN, null)
            ),
            () -> assertThrows(NullPointerException.class, () -> policy.allowsInsert(null)),
            () -> assertThrows(NullPointerException.class, () -> policy.allowsExtract(null))
        );
    }

    @Test
    void shouldNotCheckAvailabilityDuringConstructionOrModeLookup() {
        AtomicInteger checks = new AtomicInteger();
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            MODES, DISABLED, id -> {
            checks.incrementAndGet();
            return false;
        }
        );

        assertEquals(0, checks.get());
        assertEquals(INPUT, policy.getMode(IN));
        assertEquals(DISABLED, policy.getMode(UNKNOWN));
        assertFalse(policy.canChangeMode(IN, OUTPUT));
        assertEquals(0, checks.get());
        assertFalse(policy.isAvailable(IN));
        assertEquals(1, checks.get());
    }

    @Test
    void shouldPropagateAvailabilityException() {
        RuntimeException failure = new IllegalStateException("availability failed");
        FixedPortPolicy<ItemPortId, ItemPortMode> policy = new FixedPortPolicy<>(
            MODES, DISABLED, id -> {
            throw failure;
        }
        );

        assertSame(failure, assertThrows(RuntimeException.class, () -> policy.isAvailable(IN)));
    }
}
