package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class ItemPortPolicyTest {
    private static final ItemPortId PORT = new ItemPortId("test_port");
    private static final ItemPortId UNKNOWN = new ItemPortId("unknown");

    private @NonNull PortPolicy<ItemPortId, ItemPortMode> createPolicy(
        AtomicReference<ItemPortMode> mode,
        AtomicBoolean available
    )
    {
        return new PortPolicy<>() {
            @Override
            public ItemPortMode getMode(@NonNull ItemPortId portId) {
                return PORT.equals(portId) ? mode.get() : DISABLED;
            }

            @Override
            public boolean isAvailable(@NonNull ItemPortId portId) {
                return PORT.equals(portId) && available.get();
            }

            @Override
            public boolean canChangeMode(
                @NonNull ItemPortId portId,
                @NonNull ItemPortMode newMode
            )
            {
                return false;
            }
        };
    }

    @Test
    void shouldRespectAllModesAndAvailability() {
        for (ItemPortMode mode : ItemPortMode.values()) {
            for (boolean available : new boolean[]{true, false}) {
                PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(
                    new AtomicReference<>(mode),
                    new AtomicBoolean(available)
                );

                assertAll(
                    () -> assertEquals(available && mode == INPUT, policy.allowsInsert(PORT)),
                    () -> assertEquals(
                        available && (mode == OUTPUT || mode == SERVICE),
                        policy.allowsExtract(PORT)
                    )
                );
            }
        }
    }

    @Test
    void shouldSkipModeLookupWhenUnavailable() {
        PortPolicy<ItemPortId, ItemPortMode> policy = new PortPolicy<ItemPortId, ItemPortMode>() {
            @Override
            public ItemPortMode getMode(@NonNull ItemPortId portId) {
                throw new AssertionError("Mode must not be queried");
            }

            @Override
            public boolean isAvailable(@NonNull ItemPortId portId) {
                return false;
            }

            @Override
            public boolean canChangeMode(
                @NonNull ItemPortId portId,
                @NonNull ItemPortMode newMode
            )
            {
                return false;
            }
        };

        assertAll(
            () -> assertFalse(policy.allowsInsert(PORT)),
            () -> assertFalse(policy.allowsExtract(PORT))
        );
    }

    @Test
    void shouldDenyOperationsForUnknownPort() {
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(
            new AtomicReference<>(OUTPUT),
            new AtomicBoolean(true)
        );

        assertAll(
            () -> assertFalse(policy.allowsInsert(UNKNOWN)),
            () -> assertFalse(policy.allowsExtract(UNKNOWN))
        );
    }

    @Test
    void shouldRejectNullPortInAllowsInsert() {
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(new AtomicReference<>(INPUT), new AtomicBoolean(true));

        assertThrows(NullPointerException.class, () -> policy.allowsInsert(null));
    }

    @Test
    void shouldRejectNullPortInAllowsExtract() {
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(
            new AtomicReference<>(OUTPUT),
            new AtomicBoolean(true)
        );

        assertThrows(NullPointerException.class, () -> policy.allowsExtract(null));
    }

    @Test
    void shouldObserveCurrentModeOnEveryCall() {
        AtomicReference<ItemPortMode> mode = new AtomicReference<>(INPUT);
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(mode, new AtomicBoolean(true));

        assertTrue(policy.allowsInsert(PORT));
        assertFalse(policy.allowsExtract(PORT));
        mode.set(SERVICE);
        assertFalse(policy.allowsInsert(PORT));
        assertTrue(policy.allowsExtract(PORT));
        mode.set(DISABLED);
        assertFalse(policy.allowsExtract(PORT));
        mode.set(INPUT);
        assertTrue(policy.allowsInsert(PORT));
    }

    @Test
    void shouldObserveCurrentAvailabilityOnEveryCall() {
        AtomicBoolean available = new AtomicBoolean(true);
        AtomicReference<ItemPortMode> mode = new AtomicReference<>(INPUT);
        PortPolicy<ItemPortId, ItemPortMode> policy = createPolicy(mode, available);

        assertTrue(policy.allowsInsert(PORT));
        available.set(false);
        assertFalse(policy.allowsInsert(PORT));
        mode.set(OUTPUT);
        assertFalse(policy.allowsExtract(PORT));
        available.set(true);
        assertTrue(policy.allowsExtract(PORT));
        available.set(false);
        assertFalse(policy.allowsExtract(PORT));
    }
}
