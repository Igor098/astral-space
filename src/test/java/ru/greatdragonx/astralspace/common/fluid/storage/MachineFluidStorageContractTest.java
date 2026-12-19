package ru.greatdragonx.astralspace.common.fluid.storage;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MachineFluidStorageContractTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    private static @NonNull FluidResource lava() {
        return FluidResource.of(Fluids.LAVA);
    }

    private static @NonNull FluidResource water() {
        return FluidResource.of(Fluids.WATER);
    }

    private static @NonNull FluidResource namedLava() {
        return lava().with(DataComponents.CUSTOM_NAME, Component.literal("Fuel"));
    }

    private static @NonNull MachineFluidStorage storage(
        AtomicInteger notifications,
        int size,
        Predicate<FluidResource> filter
    )
    {
        List<FluidTankDefinition> definitions = IntStream.range(0, size)
            .mapToObj(index -> new FluidTankDefinition(
                new FluidTankId("tank_" + index),
                FluidTankRole.BIDIRECTIONAL,
                8_000,
                filter
            ))
            .toList();
        return new MachineFluidStorage(definitions, notifications::incrementAndGet);
    }

    private static void assertContents(
        MachineFluidStorage storage,
        int index,
        FluidResource resource,
        int amount
    )
    {
        assertAll(
            () -> assertEquals(resource, storage.getResource(index)),
            () -> assertEquals(amount, storage.getAmountAsInt(index))
        );
    }

    @Test
    void shouldRejectInvalidIndicesAndEmptyResourceWithoutEvaluatingFilter() {
        MachineFluidStorage storage = storage(
            new AtomicInteger(),
            1,
            resource -> fail("Filter must not be evaluated")
        );

        assertAll(
            () -> assertFalse(storage.isValid(-1, lava())),
            () -> assertFalse(storage.isValid(1, lava())),
            () -> assertFalse(storage.isValid(-1, null)),
            () -> assertFalse(storage.isValid(1, null)),
            () -> assertFalse(storage.isValid(0, FluidResource.EMPTY)),
            () -> assertThrows(NullPointerException.class, () -> storage.isValid(0, null))
        );
    }

    @Test
    void shouldReportGeneralCapacityForEmptyResourceWithoutEvaluatingFilter() {
        MachineFluidStorage storage = storage(
            new AtomicInteger(),
            1,
            resource -> fail("Filter must not be evaluated")
        );

        assertEquals(8_000L, storage.getCapacityAsLong(0, FluidResource.EMPTY));
    }

    @Test
    void shouldEvaluateCurrentFilterExactlyOncePerValidQuery() {
        AtomicInteger evaluations = new AtomicInteger();
        AtomicBoolean accepted = new AtomicBoolean(true);
        MachineFluidStorage storage = storage(
            new AtomicInteger(), 1, resource -> {
                evaluations.incrementAndGet();
                return accepted.get();
            }
        );

        assertTrue(storage.isValid(0, lava()));
        assertEquals(1, evaluations.get());
        accepted.set(false);
        assertFalse(storage.isValid(0, lava()));
        assertEquals(2, evaluations.get());
    }

    @Test
    void shouldPropagateFilterException() {
        IllegalStateException failure = new IllegalStateException("Filter failure");
        MachineFluidStorage storage = storage(
            new AtomicInteger(), 1, resource -> {
                throw failure;
            }
        );

        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> storage.isValid(0, lava()))
        );
    }

    @Test
    void shouldCopyContentsWithOrderAmountsComponentsAndEmptyTanks() {
        MachineFluidStorage storage = storage(new AtomicInteger(), 3, resource -> true);
        storage.set(0, water(), 300);
        storage.set(2, namedLava(), 700);
        NonNullList<FluidStack> copy = storage.copyToList();

        assertAll(
            () -> assertEquals(3, copy.size()),
            () -> assertTrue(water().matches(copy.get(0))),
            () -> assertEquals(300, copy.get(0).getAmount()),
            () -> assertTrue(copy.get(1).isEmpty()),
            () -> assertTrue(namedLava().matches(copy.get(2))),
            () -> assertEquals(700, copy.get(2).getAmount()),
            () -> assertEquals(
                Component.literal("Fuel"),
                copy.get(2).get(DataComponents.CUSTOM_NAME)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> copy.add(water().toStack(1))
            )
        );
    }

    @Test
    void shouldReturnIndependentSnapshotsAndProtectStoredStacksFromMutation() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage storage = storage(notifications, 3, resource -> true);
        storage.set(0, water(), 300);
        storage.set(2, namedLava(), 700);
        notifications.set(0);
        NonNullList<FluidStack> first = storage.copyToList();
        NonNullList<FluidStack> second = storage.copyToList();

        assertNotSame(first.get(0), second.get(0));
        assertNotSame(first.get(2), second.get(2));
        first.set(0, lava().toStack(100));
        first.get(2).setAmount(100);
        first.get(2).set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        assertContents(storage, 0, water(), 300);
        assertContents(storage, 2, namedLava(), 700);
        assertEquals(300, second.get(0).getAmount());
        assertTrue(water().matches(second.get(0)));
        assertEquals(700, second.get(2).getAmount());
        assertTrue(namedLava().matches(second.get(2)));
        assertEquals(0, notifications.get());
        storage.set(2, water(), 400);
        assertTrue(namedLava().matches(second.get(2)));
        assertEquals(700, second.get(2).getAmount());
        assertEquals(1, notifications.get());
    }

    @Test
    void shouldCopyVisiblePendingContentsWithoutEvaluatingFilterOrNotifying() {
        AtomicInteger evaluations = new AtomicInteger();
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage storage = storage(
            notifications, 1, resource -> {
                evaluations.incrementAndGet();
                return true;
            }
        );
        NonNullList<FluidStack> snapshot;
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(600, storage.insert(0, namedLava(), 600, tx));
            int previousEvaluations = evaluations.get();
            snapshot = storage.copyToList();
            assertEquals(previousEvaluations, evaluations.get());
            assertTrue(namedLava().matches(snapshot.get(0)));
            assertEquals(600, snapshot.get(0).getAmount());
            assertEquals(0, notifications.get());
        }
        assertContents(storage, 0, FluidResource.EMPTY, 0);
        assertTrue(namedLava().matches(snapshot.get(0)));
        assertEquals(600, snapshot.get(0).getAmount());
        assertEquals(0, notifications.get());
    }

    @Test
    void shouldNotExposeMutableStoredStackThroughFluidResourceConversion() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage storage = storage(notifications, 1, resource -> true);
        storage.set(0, namedLava(), 700);
        notifications.set(0);

        FluidStack converted = storage.getResource(0).toStack(100);
        converted.setAmount(50);
        converted.set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));

        assertContents(storage, 0, namedLava(), 700);
        assertEquals(0, notifications.get());
    }
}
