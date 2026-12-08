package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortRouteTest {
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId CATALYST = new ItemSlotId("catalyst");
    private static final ItemSlotId PRODUCT = new ItemSlotId("product");
    private static final ItemSlotId BYPRODUCT = new ItemSlotId("byproduct");

    @Test
    void shouldStoreAllThreeSlotListsAndPreserveOrder() {
        ItemPortRoute route = new ItemPortRoute(
            List.of(FUEL, CATALYST),
            List.of(BYPRODUCT, PRODUCT),
            List.of(CATALYST, FUEL)
        );

        assertAll(
            () -> assertEquals(List.of(FUEL, CATALYST), route.inputSlots()),
            () -> assertEquals(List.of(BYPRODUCT, PRODUCT), route.outputSlots()),
            () -> assertEquals(List.of(CATALYST, FUEL), route.serviceSlots())
        );
    }

    @Test
    void shouldAllowOneSlotInInputAndServiceListsWithEmptyOutput() {
        ItemPortRoute route = new ItemPortRoute(
            List.of(FUEL),
            List.of(),
            List.of(new ItemSlotId("fuel"))
        );

        assertAll(
            () -> assertEquals(List.of(FUEL), route.inputSlots()),
            () -> assertTrue(route.outputSlots().isEmpty()),
            () -> assertEquals(route.inputSlots(), route.serviceSlots())
        );
    }

    @Test
    void shouldAcceptThreeEmptyLists() {
        ItemPortRoute route = new ItemPortRoute(List.of(), List.of(), List.of());

        assertAll(
            () -> assertTrue(route.inputSlots().isEmpty()),
            () -> assertTrue(route.outputSlots().isEmpty()),
            () -> assertTrue(route.serviceSlots().isEmpty())
        );
    }

    @Test
    void shouldAcceptEmptyListsIndependently() {
        assertAll(
            () -> assertTrue(new ItemPortRoute(
                List.of(),
                List.of(PRODUCT),
                List.of(FUEL)
            ).inputSlots().isEmpty()),
            () -> assertTrue(new ItemPortRoute(
                List.of(FUEL),
                List.of(),
                List.of(CATALYST)
            ).outputSlots().isEmpty()),
            () -> assertTrue(new ItemPortRoute(
                List.of(FUEL),
                List.of(PRODUCT),
                List.of()
            ).serviceSlots().isEmpty())
        );
    }

    @Test
    void shouldRejectNullLists() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(null, List.of(), List.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(List.of(), null, List.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(List.of(), List.of(), null)
            )
        );
    }

    @Test
    void shouldRejectNullElementsInEveryList() {
        List<ItemSlotId> invalid = Arrays.asList(FUEL, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(invalid, List.of(), List.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(List.of(), invalid, List.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRoute(List.of(), List.of(), invalid)
            )
        );
    }

    @Test
    void shouldDefensivelyCopyAllLists() {
        List<ItemSlotId> inputs = new ArrayList<>(List.of(FUEL, CATALYST));
        List<ItemSlotId> outputs = new ArrayList<>(List.of(PRODUCT));
        List<ItemSlotId> services = new ArrayList<>(List.of(CATALYST));
        ItemPortRoute route = new ItemPortRoute(inputs, outputs, services);

        inputs.removeFirst();
        outputs.clear();
        services.set(0, FUEL);

        assertAll(
            () -> assertEquals(List.of(FUEL, CATALYST), route.inputSlots()),
            () -> assertEquals(List.of(PRODUCT), route.outputSlots()),
            () -> assertEquals(List.of(CATALYST), route.serviceSlots())
        );
    }

    @Test
    void shouldExposeUnmodifiableLists() {
        ItemPortRoute route = new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of(CATALYST));

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> route.inputSlots().add(CATALYST)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> route.outputSlots().clear()
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> route.serviceSlots().set(0, FUEL)
            )
        );
    }

    @Test
    void shouldPreserveDuplicateAndUnknownSlotIdsWithoutSemanticValidation() {
        ItemSlotId unknown = new ItemSlotId("unknown");
        ItemSlotId equalId = new ItemSlotId("unknown");
        ItemPortRoute route = new ItemPortRoute(
            List.of(unknown, equalId),
            List.of(equalId, unknown),
            List.of(unknown, equalId)
        );

        assertAll(
            () -> assertEquals(List.of(unknown, unknown), route.inputSlots()),
            () -> assertEquals(List.of(unknown, unknown), route.outputSlots()),
            () -> assertEquals(List.of(unknown, unknown), route.serviceSlots())
        );
    }

    @Test
    void shouldCompareRoutesByValuesOfAllThreeLists() {
        ItemPortRoute first = new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of(CATALYST));
        ItemPortRoute second = new ItemPortRoute(
            List.of(new ItemSlotId("fuel")),
            List.of(new ItemSlotId("product")),
            List.of(new ItemSlotId("catalyst"))
        );

        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode()),
            () -> assertNotEquals(
                first,
                new ItemPortRoute(List.of(CATALYST), List.of(PRODUCT), List.of(CATALYST))
            ),
            () -> assertNotEquals(
                first,
                new ItemPortRoute(List.of(FUEL), List.of(BYPRODUCT), List.of(CATALYST))
            ),
            () -> assertNotEquals(
                first,
                new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of(FUEL))
            )
        );
    }

    @Test
    void shouldDistinguishRoutesWithDifferentSlotOrderInEveryList() {
        List<ItemSlotId> inputs = List.of(FUEL, CATALYST);
        List<ItemSlotId> outputs = List.of(PRODUCT, BYPRODUCT);
        List<ItemSlotId> services = List.of(CATALYST, FUEL);
        ItemPortRoute route = new ItemPortRoute(inputs, outputs, services);

        assertAll(
            () -> assertNotEquals(route, new ItemPortRoute(inputs.reversed(), outputs, services)),
            () -> assertNotEquals(route, new ItemPortRoute(inputs, outputs.reversed(), services)),
            () -> assertNotEquals(route, new ItemPortRoute(inputs, outputs, services.reversed()))
        );
    }
}
