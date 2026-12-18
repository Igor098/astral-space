package ru.greatdragonx.astralspace.common.fluid.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class MachineFluidStoragePersistenceTest {
    private static final String STACKS_KEY = "stacks";

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    private static HolderLookup.@NonNull Provider registries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static @NonNull FluidResource lava() {
        return FluidResource.of(Fluids.LAVA);
    }

    private static @NonNull FluidResource water() {
        return FluidResource.of(Fluids.WATER);
    }

    private static @NonNull FluidResource namedLava() {
        return lava().with(DataComponents.CUSTOM_NAME, Component.literal("Saved lava"));
    }

    private static @NonNull MachineFluidStorage storage(
        AtomicInteger notifications,
        int size,
        int capacity,
        Predicate<FluidResource> filter
    )
    {
        List<FluidTankDefinition> definitions = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            definitions.add(new FluidTankDefinition(
                new FluidTankId("tank_" + index),
                index == 0 ? FluidTankRole.INPUT : FluidTankRole.OUTPUT,
                capacity,
                filter
            ));
        }
        return new MachineFluidStorage(definitions, notifications::incrementAndGet);
    }

    private static @NonNull CompoundTag save(MachineFluidStorage storage) {
        TagValueOutput output = TagValueOutput.createWithContext(
            ProblemReporter.DISCARDING,
            registries()
        );
        storage.serialize(output);
        return output.buildResult();
    }

    private static @NonNull ValueInput input(CompoundTag tag) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries(), tag);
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

    private static void assertOriginalContents(
        MachineFluidStorage storage,
        AtomicInteger notifications
    )
    {
        assertEquals(2, storage.size());
        assertEquals(OptionalInt.of(0), storage.findTankIndex(new FluidTankId("tank_0")));
        assertEquals(OptionalInt.of(1), storage.findTankIndex(new FluidTankId("tank_1")));
        assertContents(storage, 0, namedLava(), 700);
        assertContents(storage, 1, water(), 300);
        assertEquals(0, notifications.get());
    }

    private static @NonNull MachineFluidStorage populatedStorage(AtomicInteger notifications) {
        MachineFluidStorage storage = storage(notifications, 2, 8_000, resource -> true);
        storage.set(0, namedLava(), 700);
        storage.set(1, water(), 300);
        notifications.set(0);
        return storage;
    }

    private static @NonNull CompoundTag invalidFluidTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "astralspace:nonexistent_test_fluid");
        tag.putInt("amount", 300);
        return tag;
    }

    @Test
    void shouldRestoreContentsWithComponentsOrderAndEmptyTanksWithoutNotification() {
        MachineFluidStorage source = storage(new AtomicInteger(), 3, 8_000, resource -> true);
        source.set(0, namedLava(), 1_100);
        source.set(2, water(), 500);
        AtomicInteger notifications = new AtomicInteger();
        AtomicInteger evaluations = new AtomicInteger();
        MachineFluidStorage restored = storage(
            notifications, 3, 8_000, resource -> {
                evaluations.incrementAndGet();
                return true;
            }
        );
        restored.set(1, lava(), 400);
        notifications.set(0);
        CompoundTag tag = save(source);

        restored.deserialize(input(tag));

        assertEquals(3, restored.size());
        assertContents(restored, 0, namedLava(), 1_100);
        assertContents(restored, 1, FluidResource.EMPTY, 0);
        assertContents(restored, 2, water(), 500);
        assertEquals(
            Component.literal("Saved lava"),
            restored.copyToList().get(0).get(DataComponents.CUSTOM_NAME)
        );
        assertEquals(tag, save(restored));
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());
        assertEquals(Transaction.Lifecycle.NONE, Transaction.getLifecycle());
    }

    @Test
    void shouldPreserveTankIndicesAndTransactionJournalsAfterRestore() {
        MachineFluidStorage source = storage(new AtomicInteger(), 2, 8_000, resource -> true);
        source.set(0, lava(), 1_000);
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage restored = storage(notifications, 2, 8_000, resource -> true);
        restored.deserialize(input(save(source)));
        assertEquals(OptionalInt.of(0), restored.findTankIndex(new FluidTankId("tank_0")));
        assertEquals(OptionalInt.of(1), restored.findTankIndex(new FluidTankId("tank_1")));
        assertEquals(0, notifications.get());

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(400, restored.extract(0, lava(), 400, tx));
            assertEquals(300, restored.insert(1, water(), 300, tx));
            assertContents(restored, 0, lava(), 600);
            assertContents(restored, 1, water(), 300);
            assertEquals(0, notifications.get());
        }
        assertContents(restored, 0, lava(), 1_000);
        assertContents(restored, 1, FluidResource.EMPTY, 0);
        assertEquals(0, notifications.get());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(400, restored.extract(0, lava(), 400, tx));
            assertEquals(300, restored.insert(1, water(), 300, tx));
            tx.commit();
        }
        assertContents(restored, 0, lava(), 600);
        assertContents(restored, 1, water(), 300);
        assertEquals(2, notifications.get());
        assertEquals(2, restored.size());
        assertEquals(OptionalInt.of(1), restored.findTankIndex(new FluidTankId("tank_1")));
    }

    @Test
    void shouldRestorePreviouslyAcceptedContentsWithoutFilteringOrClamping() {
        MachineFluidStorage source = storage(new AtomicInteger(), 1, 8_000, resource -> true);
        source.set(0, namedLava(), 1_600);
        AtomicInteger notifications = new AtomicInteger();
        AtomicInteger evaluations = new AtomicInteger();
        AtomicBoolean accepted = new AtomicBoolean(false);
        MachineFluidStorage restored = storage(
            notifications, 1, 400, resource -> {
                evaluations.incrementAndGet();
                return accepted.get();
            }
        );
        restored.deserialize(input(save(source)));
        assertContents(restored, 0, namedLava(), 1_600);
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, restored.insert(0, namedLava(), 100, tx));
            tx.commit();
        }
        evaluations.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(600, restored.extract(0, namedLava(), 600, tx));
            tx.commit();
        }
        assertEquals(0, evaluations.get());
        assertContents(restored, 0, namedLava(), 1_000);
        assertEquals(1, notifications.get());

        accepted.set(true);
        assertEquals(400, restored.getCapacityAsInt(0, namedLava()));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, restored.insert(0, namedLava(), 100, tx));
            tx.commit();
        }
        assertContents(restored, 0, namedLava(), 1_000);
        assertEquals(1, notifications.get());
    }

    @Test
    void shouldKeepRestoredContentsIndependentOfSourceAndOtherRestoredStorage() {
        MachineFluidStorage source = storage(new AtomicInteger(), 2, 8_000, resource -> true);
        source.set(0, namedLava(), 1_000);
        CompoundTag tag = save(source);
        ValueInput input = input(tag);
        AtomicInteger firstNotifications = new AtomicInteger();
        AtomicInteger secondNotifications = new AtomicInteger();
        MachineFluidStorage first = storage(firstNotifications, 2, 8_000, resource -> true);
        MachineFluidStorage second = storage(secondNotifications, 2, 8_000, resource -> true);
        first.deserialize(input);
        second.deserialize(input);
        assertEquals(0, firstNotifications.get());
        assertEquals(0, secondNotifications.get());

        source.set(0, water(), 200);
        tag.remove(STACKS_KEY);
        first.copyToList().get(0).set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(400, first.extract(0, namedLava(), 400, tx));
            tx.commit();
        }
        assertContents(first, 0, namedLava(), 600);
        assertContents(second, 0, namedLava(), 1_000);
        assertContents(source, 0, water(), 200);
        assertEquals(1, firstNotifications.get());
        assertEquals(0, secondNotifications.get());
    }

    @Test
    void shouldRejectNullInputWithoutChangingContents() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage storage = populatedStorage(notifications);
        assertThrows(NullPointerException.class, () -> storage.deserialize(null));
        assertOriginalContents(storage, notifications);
    }

    @Test
    void shouldRejectIncompatibleSmallerAndLargerTankLists() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        for (int size : new int[]{1, 3}) {
            MachineFluidStorage source = storage(
                new AtomicInteger(),
                size,
                8_000,
                resource -> true
            );
            source.set(0, lava(), 900);
            target.deserialize(input(save(source)));
            assertOriginalContents(target, notifications);
        }
        CompoundTag emptyList = new CompoundTag();
        emptyList.put(STACKS_KEY, new ListTag());
        target.deserialize(input(emptyList));
        assertOriginalContents(target, notifications);
    }

    @Test
    void shouldPreserveContentsWhenStacksKeyIsMissingOrHasWrongType() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        CompoundTag wrongType = new CompoundTag();
        wrongType.putString(STACKS_KEY, "not a list");
        for (CompoundTag tag : List.of(new CompoundTag(), wrongType)) {
            target.deserialize(input(tag));
            assertOriginalContents(target, notifications);
        }
    }

    @Test
    void shouldRejectEntireListWhenOneEntryCannotBeDecoded() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        MachineFluidStorage source = storage(new AtomicInteger(), 2, 8_000, resource -> true);
        source.set(0, lava(), 1_200);
        source.set(1, water(), 900);
        CompoundTag tag = save(source);
        ListTag list = tag.getListOrEmpty(STACKS_KEY);
        assertEquals(2, list.size());
        list.set(1, invalidFluidTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    @Test
    void shouldRejectListWhenNoEntryCanBeDecoded() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(invalidFluidTag());
        list.add(invalidFluidTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    @Test
    void shouldRejectPartialDecodeEvenIfRemainingValidEntriesMatchExpectedSize() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        MachineFluidStorage source = storage(new AtomicInteger(), 3, 8_000, resource -> true);
        source.set(0, lava(), 1_200);
        source.set(1, water(), 900);
        source.set(2, lava(), 400);
        CompoundTag tag = save(source);
        ListTag list = tag.getListOrEmpty(STACKS_KEY);
        assertEquals(3, list.size());
        list.set(1, invalidFluidTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    @Test
    void shouldSerializeCurrentContentsAfterRejectingInvalidDataAndRemainUsable() {
        AtomicInteger notifications = new AtomicInteger();
        MachineFluidStorage target = populatedStorage(notifications);
        CompoundTag malformed = new CompoundTag();
        malformed.putInt(STACKS_KEY, 42);
        CompoundTag original = save(target);
        target.deserialize(input(malformed));
        assertOriginalContents(target, notifications);
        assertEquals(original, save(target));

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, target.extract(0, namedLava(), 200, tx));
            tx.commit();
        }
        MachineFluidStorage restored = storage(new AtomicInteger(), 2, 8_000, resource -> true);
        restored.deserialize(input(save(target)));
        assertContents(restored, 0, namedLava(), 500);
        assertContents(restored, 1, water(), 300);
        assertEquals(1, notifications.get());
    }
}
