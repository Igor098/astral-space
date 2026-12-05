package ru.greatdragonx.astralspace.common.item.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.item.ItemResource;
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

class MachineItemStoragePersistenceTest {
    private static final String STACKS_KEY = "stacks";

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    private static HolderLookup.@NonNull Provider registries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static @NonNull ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static @NonNull ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private static @NonNull ItemResource namedCoal() {
        return coal().with(DataComponents.CUSTOM_NAME, Component.literal("Saved fuel"));
    }

    private static @NonNull MachineItemStorage storage(
        AtomicInteger notifications,
        int size,
        int capacity,
        Predicate<ItemResource> filter
    )
    {
        List<ItemSlotDefinition> definitions = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            definitions.add(new ItemSlotDefinition(
                new ItemSlotId("slot_" + index),
                index == 0 ? ItemSlotRole.INPUT : ItemSlotRole.OUTPUT,
                capacity,
                filter
            ));
        }
        return new MachineItemStorage(definitions, notifications::incrementAndGet);
    }

    private static @NonNull CompoundTag save(MachineItemStorage storage) {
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
        MachineItemStorage storage,
        int index,
        ItemResource resource,
        int amount
    )
    {
        assertAll(
            () -> assertEquals(resource, storage.getResource(index)),
            () -> assertEquals(amount, storage.getAmountAsInt(index))
        );
    }

    private static void assertOriginalContents(
        MachineItemStorage storage,
        AtomicInteger notifications
    )
    {
        assertEquals(2, storage.size());
        assertEquals(OptionalInt.of(0), storage.findSlotIndex(new ItemSlotId("slot_0")));
        assertEquals(OptionalInt.of(1), storage.findSlotIndex(new ItemSlotId("slot_1")));
        assertContents(storage, 0, namedCoal(), 7);
        assertContents(storage, 1, iron(), 3);
        assertEquals(0, notifications.get());
    }

    private static @NonNull MachineItemStorage populatedStorage(AtomicInteger notifications) {
        MachineItemStorage storage = storage(notifications, 2, 64, resource -> true);
        storage.set(0, namedCoal(), 7);
        storage.set(1, iron(), 3);
        notifications.set(0);
        return storage;
    }

    private static @NonNull CompoundTag invalidItemTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "astralspace:nonexistent_test_item");
        tag.putInt("count", 3);
        return tag;
    }

    // INBT-01, INBT-04
    @Test
    void shouldRestoreContentsWithComponentsOrderAndEmptySlotsWithoutNotification() {
        MachineItemStorage source = storage(new AtomicInteger(), 3, 64, resource -> true);
        source.set(0, namedCoal(), 11);
        source.set(2, iron(), 5);
        AtomicInteger notifications = new AtomicInteger();
        AtomicInteger evaluations = new AtomicInteger();
        MachineItemStorage restored = storage(
            notifications, 3, 64, resource -> {
                evaluations.incrementAndGet();
                return true;
            }
        );
        restored.set(1, coal(), 4);
        notifications.set(0);
        CompoundTag tag = save(source);

        restored.deserialize(input(tag));

        assertEquals(3, restored.size());
        assertContents(restored, 0, namedCoal(), 11);
        assertContents(restored, 1, ItemResource.EMPTY, 0);
        assertContents(restored, 2, iron(), 5);
        assertEquals(
            Component.literal("Saved fuel"),
            restored.copyToList().get(0).get(DataComponents.CUSTOM_NAME)
        );
        assertEquals(tag, save(restored));
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());
        assertEquals(Transaction.Lifecycle.NONE, Transaction.getLifecycle());
    }

    // INBT-02
    @Test
    void shouldPreserveSlotIndicesAndTransactionJournalsAfterRestore() {
        MachineItemStorage source = storage(new AtomicInteger(), 2, 64, resource -> true);
        source.set(0, coal(), 10);
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage restored = storage(notifications, 2, 64, resource -> true);
        restored.deserialize(input(save(source)));
        assertEquals(OptionalInt.of(0), restored.findSlotIndex(new ItemSlotId("slot_0")));
        assertEquals(OptionalInt.of(1), restored.findSlotIndex(new ItemSlotId("slot_1")));
        assertEquals(0, notifications.get());

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, restored.extract(0, coal(), 4, tx));
            assertEquals(3, restored.insert(1, iron(), 3, tx));
            assertContents(restored, 0, coal(), 6);
            assertContents(restored, 1, iron(), 3);
            assertEquals(0, notifications.get());
        }
        assertContents(restored, 0, coal(), 10);
        assertContents(restored, 1, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, restored.extract(0, coal(), 4, tx));
            assertEquals(3, restored.insert(1, iron(), 3, tx));
            tx.commit();
        }
        assertContents(restored, 0, coal(), 6);
        assertContents(restored, 1, iron(), 3);
        assertEquals(2, notifications.get());
        assertEquals(2, restored.size());
        assertEquals(OptionalInt.of(1), restored.findSlotIndex(new ItemSlotId("slot_1")));
    }

    // INBT-03, INBT-04
    @Test
    void shouldRestorePreviouslyAcceptedContentsWithoutFilteringOrClamping() {
        MachineItemStorage source = storage(new AtomicInteger(), 1, 64, resource -> true);
        source.set(0, namedCoal(), 16);
        AtomicInteger notifications = new AtomicInteger();
        AtomicInteger evaluations = new AtomicInteger();
        AtomicBoolean accepted = new AtomicBoolean(false);
        MachineItemStorage restored = storage(
            notifications, 1, 4, resource -> {
                evaluations.incrementAndGet();
                return accepted.get();
            }
        );
        restored.deserialize(input(save(source)));
        assertContents(restored, 0, namedCoal(), 16);
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, restored.insert(0, namedCoal(), 1, tx));
            tx.commit();
        }
        evaluations.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(6, restored.extract(0, namedCoal(), 6, tx));
            tx.commit();
        }
        assertEquals(0, evaluations.get());
        assertContents(restored, 0, namedCoal(), 10);
        assertEquals(1, notifications.get());

        accepted.set(true);
        assertEquals(4, restored.getCapacityAsInt(0, namedCoal()));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, restored.insert(0, namedCoal(), 1, tx));
            tx.commit();
        }
        assertContents(restored, 0, namedCoal(), 10);
        assertEquals(1, notifications.get());
    }

    // INBT-04: external ownership of the restored contents through the real Value I/O path.
    @Test
    void shouldKeepRestoredContentsIndependentOfSourceAndOtherRestoredStorage() {
        MachineItemStorage source = storage(new AtomicInteger(), 2, 64, resource -> true);
        source.set(0, namedCoal(), 10);
        CompoundTag tag = save(source);
        ValueInput input = input(tag);
        AtomicInteger firstNotifications = new AtomicInteger();
        AtomicInteger secondNotifications = new AtomicInteger();
        MachineItemStorage first = storage(firstNotifications, 2, 64, resource -> true);
        MachineItemStorage second = storage(secondNotifications, 2, 64, resource -> true);
        first.deserialize(input);
        second.deserialize(input);
        assertEquals(0, firstNotifications.get());
        assertEquals(0, secondNotifications.get());

        source.set(0, iron(), 2);
        tag.remove(STACKS_KEY);
        first.copyToList().get(0).set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, first.extract(0, namedCoal(), 4, tx));
            tx.commit();
        }
        assertContents(first, 0, namedCoal(), 6);
        assertContents(second, 0, namedCoal(), 10);
        assertContents(source, 0, iron(), 2);
        assertEquals(1, firstNotifications.get());
        assertEquals(0, secondNotifications.get());
    }

    // INBT-05
    @Test
    void shouldRejectNullInputWithoutChangingContents() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = populatedStorage(notifications);
        assertThrows(NullPointerException.class, () -> storage.deserialize(null));
        assertOriginalContents(storage, notifications);
    }

    // INBT-05
    @Test
    void shouldRejectIncompatibleSmallerAndLargerSlotLists() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        for (int size : new int[]{1, 3}) {
            MachineItemStorage source = storage(new AtomicInteger(), size, 64, resource -> true);
            source.set(0, coal(), 9);
            target.deserialize(input(save(source)));
            assertOriginalContents(target, notifications);
        }
    }

    // INBT-06
    @Test
    void shouldPreserveContentsWhenStacksKeyIsMissingOrHasWrongType() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        CompoundTag wrongType = new CompoundTag();
        wrongType.putString(STACKS_KEY, "not a list");
        for (CompoundTag tag : List.of(new CompoundTag(), wrongType)) {
            target.deserialize(input(tag));
            assertOriginalContents(target, notifications);
        }
    }

    // INBT-06
    @Test
    void shouldRejectEntireListWhenOneEntryCannotBeDecoded() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        MachineItemStorage source = storage(new AtomicInteger(), 2, 64, resource -> true);
        source.set(0, coal(), 12);
        source.set(1, iron(), 9);
        CompoundTag tag = save(source);
        ListTag list = tag.getListOrEmpty(STACKS_KEY);
        assertEquals(2, list.size());
        list.set(1, invalidItemTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    // INBT-06
    @Test
    void shouldRejectListWhenNoEntryCanBeDecoded() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        list.add(invalidItemTag());
        list.add(invalidItemTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    // INBT-06: size validation alone must not accidentally accept a partial decode.
    @Test
    void shouldRejectPartialDecodeEvenIfRemainingValidEntriesMatchExpectedSize() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        MachineItemStorage source = storage(new AtomicInteger(), 3, 64, resource -> true);
        source.set(0, coal(), 12);
        source.set(1, iron(), 9);
        source.set(2, coal(), 4);
        CompoundTag tag = save(source);
        ListTag list = tag.getListOrEmpty(STACKS_KEY);
        assertEquals(3, list.size());
        list.set(1, invalidItemTag());
        tag.put(STACKS_KEY, list);

        target.deserialize(input(tag));

        assertOriginalContents(target, notifications);
    }

    // INBT-08: storage-level behavior only; owner/runtime integration is a separate test.
    @Test
    void shouldSerializeCurrentContentsAfterRejectingInvalidDataAndRemainUsable() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage target = populatedStorage(notifications);
        CompoundTag malformed = new CompoundTag();
        malformed.putInt(STACKS_KEY, 42);
        CompoundTag original = save(target);
        target.deserialize(input(malformed));
        assertOriginalContents(target, notifications);
        assertEquals(original, save(target));

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(2, target.extract(0, namedCoal(), 2, tx));
            tx.commit();
        }
        MachineItemStorage restored = storage(new AtomicInteger(), 2, 64, resource -> true);
        restored.deserialize(input(save(target)));
        assertContents(restored, 0, namedCoal(), 5);
        assertContents(restored, 1, iron(), 3);
        assertEquals(1, notifications.get());
    }
}
