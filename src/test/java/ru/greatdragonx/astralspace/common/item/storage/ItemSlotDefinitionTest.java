package ru.greatdragonx.astralspace.common.item.storage;

import net.neoforged.neoforge.transfer.item.ItemResource;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ItemSlotDefinitionTest {
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");

    @Test
    void shouldStoreAllDefinitionProperties() {
        Predicate<ItemResource> filter = resource -> true;

        ItemSlotDefinition definition = new ItemSlotDefinition(
            FUEL,
            ItemSlotRole.INPUT,
            64,
            filter
        );

        assertAll(
            () -> assertSame(FUEL, definition.id()),
            () -> assertEquals(ItemSlotRole.INPUT, definition.role()),
            () -> assertEquals(64, definition.capacity()),
            () -> assertSame(filter, definition.acceptedItem())
        );
    }

    @Test
    void shouldSupportAllSlotRoles() {
        for (ItemSlotRole role : ItemSlotRole.values()) {
            ItemSlotDefinition definition = new ItemSlotDefinition(
                FUEL,
                role,
                64,
                resource -> true
            );

            assertEquals(role, definition.role());
        }
    }

    @Test
    void shouldRejectNullIdentifier() {
        assertThrows(
            NullPointerException.class,
            () -> new ItemSlotDefinition(null, ItemSlotRole.INPUT, 64, resource -> true)
        );
    }

    @Test
    void shouldRejectNullRole() {
        assertThrows(
            NullPointerException.class,
            () -> new ItemSlotDefinition(FUEL, null, 64, resource -> true)
        );
    }

    @Test
    void shouldRejectNullAcceptedItemPredicate() {
        assertThrows(
            NullPointerException.class,
            () -> new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 64, null)
        );
    }

    @Test
    void shouldRejectZeroCapacity() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 0, resource -> true)
        );
    }

    @Test
    void shouldRejectNegativeCapacity() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, -1, resource -> true)
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemSlotDefinition(
                    FUEL,
                    ItemSlotRole.INPUT,
                    Integer.MIN_VALUE,
                    resource -> true
                )
            )
        );
    }

    @Test
    void shouldAcceptSmallestAndLargestPositiveCapacities() {
        ItemSlotDefinition smallest = new ItemSlotDefinition(
            FUEL,
            ItemSlotRole.INPUT,
            1,
            resource -> true
        );
        ItemSlotDefinition largest = new ItemSlotDefinition(
            FUEL,
            ItemSlotRole.INPUT,
            Integer.MAX_VALUE,
            resource -> true
        );

        assertAll(
            () -> assertEquals(1, smallest.capacity()),
            () -> assertEquals(Integer.MAX_VALUE, largest.capacity())
        );
    }

    @Test
    void shouldNotEvaluatePredicateDuringConstruction() {
        AtomicInteger evaluations = new AtomicInteger();
        Predicate<ItemResource> filter = resource -> {
            evaluations.incrementAndGet();
            return false;
        };

        ItemSlotDefinition definition = new ItemSlotDefinition(
            FUEL,
            ItemSlotRole.INPUT,
            64,
            filter
        );

        assertAll(
            () -> assertSame(filter, definition.acceptedItem()),
            () -> assertEquals(0, evaluations.get())
        );
    }

    @Test
    void shouldCompareDefinitionsByRecordComponents() {
        Predicate<ItemResource> sharedFilter = resource -> true;
        Predicate<ItemResource> otherFilter = resource -> false;
        ItemSlotDefinition first = new ItemSlotDefinition(
            new ItemSlotId("fuel"),
            ItemSlotRole.INPUT,
            64,
            sharedFilter
        );
        ItemSlotDefinition second = new ItemSlotDefinition(
            new ItemSlotId("fuel"),
            ItemSlotRole.INPUT,
            64,
            sharedFilter
        );

        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode()),
            () -> assertNotEquals(
                first,
                new ItemSlotDefinition(
                    new ItemSlotId("input_0"),
                    ItemSlotRole.INPUT,
                    64,
                    sharedFilter
                )
            ),
            () -> assertNotEquals(
                first,
                new ItemSlotDefinition(FUEL, ItemSlotRole.OUTPUT, 64, sharedFilter)
            ),
            () -> assertNotEquals(
                first,
                new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 32, sharedFilter)
            ),
            () -> assertNotEquals(
                first,
                new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 64, otherFilter)
            )
        );
    }
}
