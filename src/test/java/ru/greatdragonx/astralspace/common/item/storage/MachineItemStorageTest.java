package ru.greatdragonx.astralspace.common.item.storage;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class MachineItemStorageTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    private static @NonNull ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static @NonNull ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private static @NonNull ItemResource namedCoal() {
        return coal().with(DataComponents.CUSTOM_NAME, Component.literal("Fuel"));
    }

    private static @NonNull ItemSlotDefinition slot(
        String id,
        ItemSlotRole role,
        int capacity,
        Predicate<ItemResource> filter
    )
    {
        return new ItemSlotDefinition(new ItemSlotId(id), role, capacity, filter);
    }

    private static @NonNull MachineItemStorage storage(
        @NonNull AtomicInteger notifications,
        ItemSlotDefinition... definitions
    )
    {
        return new MachineItemStorage(List.of(definitions), notifications::incrementAndGet);
    }

    private static @NonNull MachineItemStorage anyItemStorage(
        AtomicInteger notifications,
        int capacity
    )
    {
        return storage(
            notifications,
            slot("input", ItemSlotRole.INPUT, capacity, resource -> true)
        );
    }

    private static @NonNull MachineItemStorage mixedStorage(AtomicInteger notifications) {
        return storage(
            notifications,
            slot("fuel", ItemSlotRole.INPUT, 32, resource -> resource.equals(coal())),
            slot("material", ItemSlotRole.INPUT, 16, resource -> resource.equals(iron())),
            slot("product", ItemSlotRole.OUTPUT, 64, resource -> true)
        );
    }

    private static int insertCommitted(
        MachineItemStorage storage,
        int index,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = storage.insert(index, resource, amount, tx);
            tx.commit();
            return inserted;
        }
    }

    private static int extractCommitted(
        MachineItemStorage storage,
        int index,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = storage.extract(index, resource, amount, tx);
            tx.commit();
            return extracted;
        }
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
            () -> assertEquals(amount, storage.getAmountAsInt(index)),
            () -> assertEquals(amount, storage.getAmountAsLong(index))
        );
    }

    // IST-01
    @Test
    void shouldCreateSingleAndMultipleEmptySlots() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage single = anyItemStorage(notifications, 1);
        MachineItemStorage multiple = mixedStorage(notifications);

        assertEquals(1, single.size());
        assertEquals(3, multiple.size());
        assertContents(single, 0, ItemResource.EMPTY, 0);
        for (int index = 0; index < multiple.size(); index++) {
            assertContents(multiple, index, ItemResource.EMPTY, 0);
        }
        assertEquals(0, notifications.get());
    }

    // IST-02
    @Test
    void shouldRejectNullDefinitionsElementsAndChangeListener() {
        ItemSlotDefinition definition = slot("fuel", ItemSlotRole.INPUT, 64, resource -> true);

        assertAll(
            () -> assertThrows(
                NullPointerException.class, () -> new MachineItemStorage(
                    null, () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new MachineItemStorage(
                    Arrays.asList(definition, null), () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new MachineItemStorage(List.of(definition), null)
            )
        );
    }

    // IST-03
    @Test
    void shouldRejectEmptyDefinitionsList() {
        assertThrows(
            IllegalArgumentException.class, () -> new MachineItemStorage(
                List.of(), () -> {
            }
            )
        );
    }

    // IST-04
    @Test
    void shouldRejectDuplicateSlotIdWithDifferentProperties() {
        assertThrows(
            IllegalArgumentException.class, () -> new MachineItemStorage(
                List.of(
                    slot("fuel", ItemSlotRole.INPUT, 1, resource -> true),
                    slot("fuel", ItemSlotRole.OUTPUT, 64, resource -> false)
                ), () -> {
            }
            )
        );
    }

    // IST-05, IST-07
    @Test
    void shouldDefensivelyCopyDefinitionsAndPreserveSlotIndices() {
        List<ItemSlotDefinition> definitions = new ArrayList<>(List.of(
            slot("fuel", ItemSlotRole.INPUT, 8, coal()::equals),
            slot("output", ItemSlotRole.OUTPUT, 16, iron()::equals)
        ));
        MachineItemStorage storage = new MachineItemStorage(
            definitions, () -> {
        }
        );

        definitions.clear();
        definitions.add(slot("other", ItemSlotRole.INPUT, 1, resource -> false));

        assertAll(
            () -> assertEquals(2, storage.size()),
            () -> assertEquals(OptionalInt.of(0), storage.findSlotIndex(new ItemSlotId("fuel"))),
            () -> assertEquals(OptionalInt.of(1), storage.findSlotIndex(new ItemSlotId("output"))),
            () -> assertEquals(OptionalInt.empty(), storage.findSlotIndex(new ItemSlotId("other"))),
            () -> assertEquals(8, storage.getCapacityAsInt(0, coal())),
            () -> assertEquals(16, storage.getCapacityAsInt(1, iron())),
            () -> assertFalse(storage.isValid(0, iron())),
            () -> assertFalse(storage.isValid(1, coal()))
        );
    }

    // IST-06, IST-09
    @Test
    void shouldNotEvaluateFiltersOrNotifyDuringConstructionAndLookup() {
        AtomicInteger evaluations = new AtomicInteger();
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications, slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    evaluations.incrementAndGet();
                    return true;
                }
            )
        );

        assertEquals(OptionalInt.of(0), storage.findSlotIndex(new ItemSlotId("fuel")));
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());

        storage.set(0, coal(), 8);
        notifications.set(0);
        assertEquals(OptionalInt.of(0), storage.findSlotIndex(new ItemSlotId("fuel")));
        assertEquals(OptionalInt.empty(), storage.findSlotIndex(new ItemSlotId("Fuel")));
        assertContents(storage, 0, coal(), 8);
        assertEquals(0, evaluations.get());
        assertEquals(0, notifications.get());
    }

    // IST-08
    @Test
    void shouldReturnEmptyForUnknownSlotIdAndRejectNullId() {
        MachineItemStorage storage = mixedStorage(new AtomicInteger());
        assertAll(
            () -> assertEquals(
                OptionalInt.empty(),
                storage.findSlotIndex(new ItemSlotId("unknown"))
            ),
            () -> assertThrows(NullPointerException.class, () -> storage.findSlotIndex(null))
        );
    }

    // IST-10
    @Test
    void shouldRejectInvalidIndicesWhenReadingContents() {
        MachineItemStorage storage = anyItemStorage(new AtomicInteger(), 64);
        for (int index : new int[]{-1, storage.size()}) {
            assertAll(
                () -> assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> storage.getResource(index)
                ),
                () -> assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> storage.getAmountAsLong(index)
                )
            );
        }
    }

    // IST-11, IST-12
    @Test
    void shouldLimitCapacityByDefinitionAndActualResourceStackSize() {
        MachineItemStorage storage = storage(
            new AtomicInteger(),
            slot("single", ItemSlotRole.INPUT, 1, resource -> true),
            slot("small", ItemSlotRole.INPUT, 8, resource -> true),
            slot("large", ItemSlotRole.OUTPUT, Integer.MAX_VALUE, resource -> true)
        );
        ItemResource pearls = ItemResource.of(Items.ENDER_PEARL);
        ItemResource pickaxe = ItemResource.of(Items.DIAMOND_PICKAXE);
        ItemResource limited = coal().with(DataComponents.MAX_STACK_SIZE, 4);
        ItemResource expanded = coal().with(
            DataComponents.MAX_STACK_SIZE,
            Item.ABSOLUTE_MAX_STACK_SIZE
        );

        assertAll(
            () -> assertEquals(1, storage.getCapacityAsInt(0, coal())),
            () -> assertEquals(8, storage.getCapacityAsInt(1, coal())),
            () -> assertEquals(64, storage.getCapacityAsInt(2, coal())),
            () -> assertEquals(16, storage.getCapacityAsInt(2, pearls)),
            () -> assertEquals(1, storage.getCapacityAsInt(2, pickaxe)),
            () -> assertEquals(4, storage.getCapacityAsInt(1, limited)),
            () -> assertEquals(4, storage.getCapacityAsInt(2, limited)),
            () -> assertEquals(Item.ABSOLUTE_MAX_STACK_SIZE, storage.getCapacityAsInt(2, expanded))
        );
    }

    // IST-13
    @Test
    void shouldReportGeneralCapacityForEmptyResourceWithoutEvaluatingFilter() {
        MachineItemStorage storage = storage(
            new AtomicInteger(),
            slot("small", ItemSlotRole.INPUT, 8, resource -> fail("Filter must not be evaluated")),
            slot(
                "large",
                ItemSlotRole.OUTPUT,
                Integer.MAX_VALUE,
                resource -> fail("Filter must not be evaluated")
            )
        );

        assertAll(
            () -> assertEquals(8, storage.getCapacityAsInt(0, ItemResource.EMPTY)),
            () -> assertEquals(
                Item.ABSOLUTE_MAX_STACK_SIZE,
                storage.getCapacityAsLong(1, ItemResource.EMPTY)
            )
        );
    }

    // IST-14
    @Test
    void shouldReportZeroCapacityForForbiddenResource() {
        MachineItemStorage storage = mixedStorage(new AtomicInteger());
        assertAll(
            () -> assertEquals(0, storage.getCapacityAsInt(0, iron())),
            () -> assertEquals(0L, storage.getCapacityAsLong(1, coal()))
        );
    }

    // IST-15, IST-22
    @Test
    void shouldReportCapacityAndValidityIndependentlyOfContentsAndRole() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications,
            slot("input", ItemSlotRole.INPUT, 16, resource -> true),
            slot("output", ItemSlotRole.OUTPUT, 16, resource -> true)
        );
        storage.set(0, coal(), 16);
        storage.set(1, coal(), 5);
        notifications.set(0);

        for (int index = 0; index < storage.size(); index++) {
            assertTrue(storage.isValid(index, iron()));
            assertEquals(16, storage.getCapacityAsInt(index, iron()));
            assertEquals(16L, storage.getCapacityAsLong(index, iron()));
            assertEquals(16, storage.getCapacityAsInt(index, coal()));
        }
        assertContents(storage, 0, coal(), 16);
        assertContents(storage, 1, coal(), 5);
        assertEquals(0, notifications.get());
    }

    // IST-16
    @Test
    void shouldRejectInvalidIndicesAndNullResourceInCapacityQueries() {
        MachineItemStorage storage = anyItemStorage(new AtomicInteger(), 64);
        assertAll(
            () -> assertThrows(
                IndexOutOfBoundsException.class,
                () -> storage.getCapacityAsLong(-1, coal())
            ),
            () -> assertThrows(
                IndexOutOfBoundsException.class,
                () -> storage.getCapacityAsInt(1, coal())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> storage.getCapacityAsLong(0, null)
            ),
            () -> assertThrows(NullPointerException.class, () -> storage.getCapacityAsInt(0, null))
        );
    }

    // IST-17
    @Test
    void shouldApplyIndividualItemFilters() {
        MachineItemStorage storage = mixedStorage(new AtomicInteger());
        assertAll(
            () -> assertTrue(storage.isValid(0, coal())),
            () -> assertFalse(storage.isValid(0, iron())),
            () -> assertTrue(storage.isValid(1, iron())),
            () -> assertFalse(storage.isValid(1, coal())),
            () -> assertTrue(storage.isValid(2, coal())),
            () -> assertTrue(storage.isValid(2, iron()))
        );
    }

    // IST-18, IST-19
    @Test
    void shouldRejectInvalidIndicesAndEmptyResourceWithoutEvaluatingFilter() {
        MachineItemStorage storage = storage(
            new AtomicInteger(),
            slot("input", ItemSlotRole.INPUT, 64, resource -> fail("Filter must not be evaluated"))
        );
        assertAll(
            () -> assertFalse(storage.isValid(-1, coal())),
            () -> assertFalse(storage.isValid(1, coal())),
            () -> assertFalse(storage.isValid(-1, null)),
            () -> assertFalse(storage.isValid(1, null)),
            () -> assertFalse(storage.isValid(0, ItemResource.EMPTY)),
            () -> assertThrows(NullPointerException.class, () -> storage.isValid(0, null))
        );
    }

    // IST-20
    @Test
    void shouldEvaluateCurrentFilterExactlyOncePerValidQuery() {
        AtomicBoolean accepted = new AtomicBoolean(true);
        AtomicInteger evaluations = new AtomicInteger();
        MachineItemStorage storage = storage(
            new AtomicInteger(), slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    evaluations.incrementAndGet();
                    return accepted.get();
                }
            )
        );
        assertTrue(storage.isValid(0, coal()));
        assertEquals(1, evaluations.get());
        accepted.set(false);
        assertFalse(storage.isValid(0, coal()));
        assertEquals(2, evaluations.get());
        accepted.set(true);
        assertTrue(storage.isValid(0, coal()));
        assertEquals(3, evaluations.get());
    }

    // IST-21
    @Test
    void shouldPropagateFilterException() {
        IllegalStateException failure = new IllegalStateException("filter failed");
        MachineItemStorage storage = storage(
            new AtomicInteger(), slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    throw failure;
                }
            )
        );
        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> storage.isValid(0, coal()))
        );
        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> storage.getCapacityAsInt(0, coal()))
        );
    }

    // IST-23, IST-38
    @Test
    void shouldInsertResourceWithComponentsAndNotifyAfterRootCommit() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        ItemResource resource = namedCoal();

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(12, storage.insert(0, resource, 12, tx));
            assertContents(storage, 0, resource, 12);
            assertEquals(0, notifications.get());
            tx.commit();
        }
        assertContents(storage, 0, resource, 12);
        assertEquals(1, notifications.get());
        assertEquals(
            Component.literal("Fuel"),
            storage.copyToList().get(0).get(DataComponents.CUSTOM_NAME)
        );
    }

    // IST-24
    @Test
    void shouldPartiallyInsertAndRejectInsertWhenSlotIsFull() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 10);
        assertEquals(7, insertCommitted(storage, 0, coal(), 7));
        assertEquals(3, insertCommitted(storage, 0, coal(), 12));
        assertEquals(0, insertCommitted(storage, 0, coal(), 1));
        assertContents(storage, 0, coal(), 10);
        assertEquals(2, notifications.get());
    }

    // IST-25
    @Test
    void shouldNotMixDifferentItemsOrComponentsInSameSlot() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        assertEquals(5, insertCommitted(storage, 0, namedCoal(), 5));
        assertEquals(0, insertCommitted(storage, 0, iron(), 1));
        assertEquals(0, insertCommitted(storage, 0, coal(), 1));
        assertContents(storage, 0, namedCoal(), 5);
        assertEquals(1, notifications.get());
    }

    // IST-26
    @Test
    void shouldRejectForbiddenItemWithoutNotification() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        assertEquals(0, insertCommitted(storage, 0, iron(), 12));
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-27, IST-29
    @Test
    void shouldExtractRequestedOrStoredAmountAndAcceptDifferentItemAfterEmptying() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        assertEquals(10, insertCommitted(storage, 0, coal(), 10));
        assertEquals(4, extractCommitted(storage, 0, coal(), 4));
        assertContents(storage, 0, coal(), 6);
        assertEquals(6, extractCommitted(storage, 0, coal(), 20));
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(3, insertCommitted(storage, 0, iron(), 3));
        assertContents(storage, 0, iron(), 3);
        assertEquals(4, notifications.get());
    }

    // IST-28, IST-32, IST-45
    @Test
    void shouldNotMutateOrNotifyForZeroAmountOrUnsuccessfulTransfers() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        storage.set(0, coal(), 32);
        notifications.set(0);

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, storage.insert(0, coal(), 0, tx));
            assertEquals(0, storage.extract(0, coal(), 0, tx));
            assertEquals(0, storage.insert(0, coal(), 1, tx));
            assertEquals(0, storage.insert(1, coal(), 1, tx));
            assertEquals(0, storage.extract(0, iron(), 1, tx));
            assertEquals(0, storage.extract(2, coal(), 1, tx));
            tx.commit();
        }
        assertContents(storage, 0, coal(), 32);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertContents(storage, 2, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-28
    @Test
    void shouldPropagateFilterExceptionEvenForZeroInsertIntoEmptySlot() {
        IllegalStateException failure = new IllegalStateException("filter failed");
        MachineItemStorage storage = storage(
            new AtomicInteger(), slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    throw failure;
                }
            )
        );
        try (Transaction tx = Transaction.openRoot()) {
            assertSame(
                failure,
                assertThrows(IllegalStateException.class, () -> storage.insert(0, coal(), 0, tx))
            );
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
    }

    // IST-30
    @Test
    void shouldRejectExtractionOfDifferentItemComponentsOrEmptySlot() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        assertEquals(0, extractCommitted(storage, 0, coal(), 1));
        storage.set(0, namedCoal(), 5);
        notifications.set(0);
        assertEquals(0, extractCommitted(storage, 0, coal(), 1));
        assertEquals(0, extractCommitted(storage, 0, iron(), 1));
        assertContents(storage, 0, namedCoal(), 5);
        assertEquals(0, notifications.get());
    }

    // IST-31
    @Test
    void shouldExtractPreviouslyAcceptedResourceWithoutReevaluatingFilter() {
        AtomicBoolean accepted = new AtomicBoolean(true);
        AtomicInteger evaluations = new AtomicInteger();
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications, slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    evaluations.incrementAndGet();
                    return accepted.get();
                }
            )
        );
        assertEquals(10, insertCommitted(storage, 0, coal(), 10));
        accepted.set(false);
        assertEquals(0, storage.getCapacityAsInt(0, coal()));
        assertEquals(0, insertCommitted(storage, 0, coal(), 1));
        evaluations.set(0);
        assertEquals(7, extractCommitted(storage, 0, coal(), 7));
        assertEquals(0, evaluations.get());
        assertContents(storage, 0, coal(), 3);
        assertEquals(2, notifications.get());
    }

    // IST-33
    @Test
    void shouldInsertAcrossSlotsInOrderSkippingFullIncompatibleAndForbiddenSlots() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications,
            slot("full", ItemSlotRole.INPUT, 4, resource -> true),
            slot("incompatible", ItemSlotRole.INPUT, 8, resource -> true),
            slot("forbidden", ItemSlotRole.INPUT, 8, resource -> false),
            slot("first", ItemSlotRole.INPUT, 3, resource -> true),
            slot("second", ItemSlotRole.OUTPUT, 8, resource -> true),
            slot(
                "last",
                ItemSlotRole.OUTPUT,
                8,
                resource -> fail("Request must stop before this slot")
            )
        );
        storage.set(0, coal(), 4);
        storage.set(1, iron(), 1);
        notifications.set(0);

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.insert(coal(), 5, tx));
            assertContents(storage, 3, coal(), 3);
            assertContents(storage, 4, coal(), 2);
            assertEquals(0, notifications.get());
            tx.commit();
        }
        assertContents(storage, 0, coal(), 4);
        assertContents(storage, 1, iron(), 1);
        assertContents(storage, 2, ItemResource.EMPTY, 0);
        assertContents(storage, 5, ItemResource.EMPTY, 0);
        assertEquals(2, notifications.get());
    }

    // IST-34
    @Test
    void shouldExtractAcrossSlotsInOrderAndStopWhenRequestIsSatisfied() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications,
            slot("first", ItemSlotRole.INPUT, 8, resource -> true),
            slot("other", ItemSlotRole.INPUT, 8, resource -> true),
            slot("second", ItemSlotRole.OUTPUT, 8, resource -> true),
            slot("last", ItemSlotRole.OUTPUT, 8, resource -> true)
        );
        storage.set(0, coal(), 2);
        storage.set(1, namedCoal(), 5);
        storage.set(2, coal(), 6);
        storage.set(3, coal(), 4);
        notifications.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.extract(coal(), 5, tx));
            tx.commit();
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertContents(storage, 1, namedCoal(), 5);
        assertContents(storage, 2, coal(), 3);
        assertContents(storage, 3, coal(), 4);
        assertEquals(2, notifications.get());
    }

    // IST-35, IST-39
    @Test
    void shouldReturnPartialAndZeroAggregateResultsAndRollbackAllChanges() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications,
            slot("first", ItemSlotRole.INPUT, 2, resource -> true),
            slot("second", ItemSlotRole.OUTPUT, 3, resource -> true)
        );
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.insert(coal(), 10, tx));
            assertEquals(0, storage.insert(coal(), 1, tx));
            assertEquals(0, storage.extract(iron(), 1, tx));
            assertContents(storage, 0, coal(), 2);
            assertContents(storage, 1, coal(), 3);
            assertEquals(0, notifications.get());
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
        storage.set(0, coal(), 2);
        storage.set(1, coal(), 3);
        notifications.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.extract(coal(), 10, tx));
            assertEquals(0, storage.extract(coal(), 1, tx));
            assertContents(storage, 0, ItemResource.EMPTY, 0);
            assertContents(storage, 1, ItemResource.EMPTY, 0);
        }
        assertContents(storage, 0, coal(), 2);
        assertContents(storage, 1, coal(), 3);
        assertEquals(0, notifications.get());
    }

    // IST-36
    @Test
    void shouldNotApplyExternalPortPermissionsToInternalTransfers() {
        MachineItemStorage storage = storage(
            new AtomicInteger(),
            slot("input", ItemSlotRole.INPUT, 64, resource -> true),
            slot("output", ItemSlotRole.OUTPUT, 64, resource -> true)
        );
        for (int index = 0; index < storage.size(); index++) {
            assertEquals(6, insertCommitted(storage, index, coal(), 6));
            assertEquals(2, extractCommitted(storage, index, coal(), 2));
            assertContents(storage, index, coal(), 4);
        }
    }

    // IST-37
    @Test
    void shouldRejectInvalidTransferArguments() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.insert(0, coal(), -1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.extract(0, coal(), -1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.insert(0, ItemResource.EMPTY, 1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.extract(0, ItemResource.EMPTY, 1, tx)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> storage.insert(0, null, 1, tx)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> storage.extract(0, null, 1, tx)
                ),
                () -> assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> storage.insert(-1, coal(), 1, tx)
                ),
                () -> assertThrows(
                    IndexOutOfBoundsException.class,
                    () -> storage.extract(1, coal(), 1, tx)
                )
            );
            tx.commit();
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-38
    @Test
    void shouldExposePendingExtractionAndNotifyAfterCommit() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        storage.set(0, coal(), 10);
        notifications.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, storage.extract(0, coal(), 4, tx));
            assertContents(storage, 0, coal(), 6);
            assertEquals(0, notifications.get());
            tx.commit();
        }
        assertContents(storage, 0, coal(), 6);
        assertEquals(1, notifications.get());
    }

    // IST-39
    @Test
    void shouldRollbackIndexedInsertAndExtractAcrossSlotsWithoutNotification() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        storage.set(0, coal(), 6);
        notifications.set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, storage.extract(0, coal(), 4, tx));
            assertEquals(5, storage.insert(1, iron(), 5, tx));
            assertContents(storage, 0, coal(), 2);
            assertContents(storage, 1, iron(), 5);
            assertEquals(0, notifications.get());
        }
        assertContents(storage, 0, coal(), 6);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-40
    @Test
    void shouldRollbackCommittedChildWhenRootIsAborted() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(4, storage.insert(0, coal(), 4, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(2, storage.extract(0, coal(), 2, child));
                assertEquals(5, storage.insert(1, iron(), 5, child));
                child.commit();
            }
            assertContents(storage, 0, coal(), 2);
            assertContents(storage, 1, iron(), 5);
            assertEquals(0, notifications.get());
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-41, IST-43
    @Test
    void shouldCommitNestedChangesAndNotifyOncePerChangedIndexAfterRootCommit() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(4, storage.insert(0, coal(), 4, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(3, storage.insert(0, coal(), 3, child));
                assertEquals(5, storage.insert(1, iron(), 5, child));
                child.commit();
            }
            assertEquals(2, storage.extract(0, coal(), 2, root));
            assertEquals(0, notifications.get());
            root.commit();
        }
        assertContents(storage, 0, coal(), 5);
        assertContents(storage, 1, iron(), 5);
        assertEquals(2, notifications.get());
    }

    // IST-42
    @Test
    void shouldRollbackOnlyChildChangesWhenRootCommits() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(4, storage.insert(0, coal(), 4, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(3, storage.insert(0, coal(), 3, child));
                assertEquals(5, storage.insert(1, iron(), 5, child));
            }
            assertContents(storage, 0, coal(), 4);
            assertContents(storage, 1, ItemResource.EMPTY, 0);
            assertEquals(0, notifications.get());
            root.commit();
        }
        assertContents(storage, 0, coal(), 4);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertEquals(1, notifications.get());
    }

    // IST-43
    @Test
    void shouldNotifyOnceForRepeatedChangesToSameSlot() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.insert(0, coal(), 5, tx));
            assertEquals(4, storage.insert(0, coal(), 4, tx));
            assertEquals(2, storage.extract(0, coal(), 2, tx));
            assertEquals(0, notifications.get());
            tx.commit();
        }
        assertContents(storage, 0, coal(), 7);
        assertEquals(1, notifications.get());
    }

    // IST-44
    @Test
    void shouldNotifyForCommittedMutationsEvenWhenFinalContentsEqualOriginal() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, storage.insert(0, coal(), 5, tx));
            assertEquals(5, storage.extract(0, coal(), 5, tx));
            assertEquals(0, notifications.get());
            tx.commit();
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(1, notifications.get());
    }

    // IST-46
    @Test
    void shouldExposeCommittedContentsToCallbackAndContinueAfterCallbackException() {
        AtomicInteger notifications = new AtomicInteger();
        AtomicReference<MachineItemStorage> storageRef = new AtomicReference<>();
        IllegalStateException failure = new IllegalStateException("callback failed");
        MachineItemStorage storage = new MachineItemStorage(
            List.of(
                slot("first", ItemSlotRole.INPUT, 64, resource -> true),
                slot("second", ItemSlotRole.OUTPUT, 64, resource -> true)
            ), () -> {
            assertContents(storageRef.get(), 0, coal(), 4);
            assertContents(storageRef.get(), 1, iron(), 6);
            if (notifications.incrementAndGet() == 1) {
                throw failure;
            }
        }
        );
        storageRef.set(storage);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, storage.insert(0, coal(), 4, tx));
            assertEquals(6, storage.insert(1, iron(), 6, tx));
            assertEquals(0, notifications.get());
            RuntimeException exception = assertThrows(RuntimeException.class, tx::commit);
            assertSame(failure, exception.getCause());
        }
        assertContents(storage, 0, coal(), 4);
        assertContents(storage, 1, iron(), 6);
        assertEquals(2, notifications.get());
    }

    // IST-47, IST-48, IST-49
    @Test
    void shouldOverwriteIncreaseDecreaseReplaceAndClearContentsWithImmediateNotifications() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        storage.set(2, coal(), 3);
        notifications.set(0);
        storage.set(0, coal(), 4);
        assertContents(storage, 0, coal(), 4);
        assertEquals(1, notifications.get());
        storage.set(0, coal(), 8);
        assertContents(storage, 0, coal(), 8);
        storage.set(0, coal(), 2);
        assertContents(storage, 0, coal(), 2);
        storage.set(2, namedCoal(), 3);
        assertContents(storage, 2, namedCoal(), 3);
        storage.set(2, namedCoal(), 3);
        assertEquals(5, notifications.get());
        storage.set(0, ItemResource.EMPTY, 0);
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        storage.set(0, ItemResource.EMPTY, 0);
        storage.set(2, namedCoal(), 0);
        assertContents(storage, 2, ItemResource.EMPTY, 0);
        assertContents(storage, 1, ItemResource.EMPTY, 0);
        assertEquals(3, storage.size());
        assertEquals(OptionalInt.of(0), storage.findSlotIndex(new ItemSlotId("fuel")));
        assertEquals(OptionalInt.of(2), storage.findSlotIndex(new ItemSlotId("product")));
        assertEquals(8, notifications.get());
    }

    // IST-49
    @Test
    void shouldKeepDirectWriteWhenCallbackThrows() {
        IllegalStateException failure = new IllegalStateException("callback failed");
        MachineItemStorage storage = new MachineItemStorage(
            List.of(slot("fuel", ItemSlotRole.INPUT, 64, resource -> true)), () -> {
            throw failure;
        }
        );
        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> storage.set(0, coal(), 5))
        );
        assertContents(storage, 0, coal(), 5);
    }

    // IST-50
    @Test
    void shouldRejectInvalidDirectWriteArguments() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> storage.set(0, coal(), -1)),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> storage.set(0, ItemResource.EMPTY, 1)
            ),
            () -> assertThrows(NullPointerException.class, () -> storage.set(0, null, 1)),
            () -> assertThrows(IndexOutOfBoundsException.class, () -> storage.set(-1, coal(), 1)),
            () -> assertThrows(IndexOutOfBoundsException.class, () -> storage.set(1, coal(), 1))
        );
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertEquals(0, notifications.get());
    }

    // IST-51: deliberately exercise the trusted low-level API boundary, not a supported insertion path.
    @Test
    void shouldPreserveTrustedSetSemanticsWithoutFilteringOrClamping() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications, slot(
                "limited",
                ItemSlotRole.INPUT,
                1,
                resource -> fail("Direct set must not evaluate filter")
            )
        );
        storage.set(0, coal(), 5);
        assertContents(storage, 0, coal(), 5);
        assertEquals(1, notifications.get());
    }

    // IST-52
    @Test
    void shouldCopyContentsWithOrderAmountsComponentsAndEmptySlots() {
        MachineItemStorage storage = mixedStorage(new AtomicInteger());
        storage.set(0, coal(), 3);
        storage.set(2, namedCoal(), 7);
        NonNullList<ItemStack> copy = storage.copyToList();
        assertAll(
            () -> assertEquals(3, copy.size()),
            () -> assertTrue(coal().matches(copy.get(0))),
            () -> assertEquals(3, copy.get(0).getCount()),
            () -> assertTrue(copy.get(1).isEmpty()),
            () -> assertTrue(namedCoal().matches(copy.get(2))),
            () -> assertEquals(7, copy.get(2).getCount()),
            () -> assertEquals(
                Component.literal("Fuel"),
                copy.get(2).get(DataComponents.CUSTOM_NAME)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> copy.add(iron().toStack())
            )
        );
    }

    // IST-53, IST-54
    @Test
    void shouldReturnIndependentSnapshotsAndProtectStoredStacksFromMutation() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = mixedStorage(notifications);
        storage.set(0, coal(), 3);
        storage.set(2, namedCoal(), 7);
        notifications.set(0);
        NonNullList<ItemStack> first = storage.copyToList();
        NonNullList<ItemStack> second = storage.copyToList();
        assertNotSame(first.get(0), second.get(0));
        assertNotSame(first.get(2), second.get(2));
        first.set(0, iron().toStack());
        first.get(2).setCount(1);
        first.get(2).set(DataComponents.CUSTOM_NAME, Component.literal("Changed"));
        assertContents(storage, 0, coal(), 3);
        assertContents(storage, 2, namedCoal(), 7);
        assertEquals(3, second.get(0).getCount());
        assertTrue(coal().matches(second.get(0)));
        assertEquals(7, second.get(2).getCount());
        assertTrue(namedCoal().matches(second.get(2)));
        assertEquals(0, notifications.get());
        storage.set(2, iron(), 4);
        assertTrue(namedCoal().matches(second.get(2)));
        assertEquals(7, second.get(2).getCount());
        assertEquals(1, notifications.get());
    }

    // IST-55
    @Test
    void shouldCopyVisiblePendingContentsWithoutEvaluatingFilterOrNotifying() {
        AtomicInteger evaluations = new AtomicInteger();
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = storage(
            notifications, slot(
                "fuel", ItemSlotRole.INPUT, 64, resource -> {
                    evaluations.incrementAndGet();
                    return true;
                }
            )
        );
        NonNullList<ItemStack> snapshot;
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(6, storage.insert(0, namedCoal(), 6, tx));
            int previousEvaluations = evaluations.get();
            snapshot = storage.copyToList();
            assertEquals(previousEvaluations, evaluations.get());
            assertTrue(namedCoal().matches(snapshot.get(0)));
            assertEquals(6, snapshot.get(0).getCount());
            assertEquals(0, notifications.get());
        }
        assertContents(storage, 0, ItemResource.EMPTY, 0);
        assertTrue(namedCoal().matches(snapshot.get(0)));
        assertEquals(6, snapshot.get(0).getCount());
        assertEquals(0, notifications.get());
    }

    // IST-56
    @Test
    void shouldNotExposeMutableStoredStackThroughItemResourceConversion() {
        AtomicInteger notifications = new AtomicInteger();
        MachineItemStorage storage = anyItemStorage(notifications, 64);
        storage.set(0, namedCoal(), 7);
        notifications.set(0);
        ItemResource resource = storage.getResource(0);
        ItemStack first = resource.toStack();
        ItemStack second = resource.toStack(7);
        first.set(DataComponents.CUSTOM_NAME, Component.literal("First"));
        first.setCount(2);
        second.set(DataComponents.CUSTOM_NAME, Component.literal("Second"));
        second.setCount(3);
        assertContents(storage, 0, namedCoal(), 7);
        assertEquals(namedCoal(), resource);
        assertEquals(0, notifications.get());
    }
}
