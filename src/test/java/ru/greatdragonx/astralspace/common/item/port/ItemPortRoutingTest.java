package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortRoutingTest {
    private static final ItemPortId LEFT = new ItemPortId("left");
    private static final ItemPortId RIGHT = new ItemPortId("right");
    private static final ItemPortId MISSING = new ItemPortId("missing");
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId CATALYST = new ItemSlotId("catalyst");
    private static final ItemSlotId PRODUCT = new ItemSlotId("product");
    private static final List<ItemSlotDefinition> SLOT_DEFINITIONS = List.of(
        new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 64, resource -> true),
        new ItemSlotDefinition(CATALYST, ItemSlotRole.INPUT, 64, resource -> true),
        new ItemSlotDefinition(PRODUCT, ItemSlotRole.OUTPUT, 64, resource -> true)
    );

    private static PortRules<ItemPortId, ItemPortMode> fixed(
        ItemPortId portId,
        ItemPortMode mode
    )
    {
        return new PortRules<>(
            PortRules.ConfigurationType.FIXED,
            List.of(new PortRule<>(portId, mode, Set.of(mode)))
        );
    }

    private static ItemPortRoute input(ItemSlotId slotId) {
        return new ItemPortRoute(List.of(slotId), List.of(), List.of());
    }

    @Test
    void shouldFindExistingRouteByEqualPortId() {
        ItemPortRoute route = input(FUEL);
        ItemPortRouting routing = new ItemPortRouting(
            Map.of(LEFT, route),
            SLOT_DEFINITIONS,
            fixed(LEFT, ItemPortMode.INPUT)
        );
        ItemPortId otherInstance = new ItemPortId("left");

        assertAll(
            () -> assertNotSame(LEFT, otherInstance),
            () -> assertEquals(Optional.of(route), routing.findRoute(LEFT)),
            () -> assertEquals(Optional.of(route), routing.findRoute(otherInstance)),
            () -> assertTrue(routing.hasRoute(otherInstance))
        );
    }

    @Test
    void shouldReturnEmptyAndFalseForMissingRoute() {
        ItemPortRouting routing = new ItemPortRouting(
            Map.of(LEFT, input(FUEL)),
            SLOT_DEFINITIONS,
            fixed(LEFT, ItemPortMode.INPUT)
        );

        assertAll(
            () -> assertEquals(Optional.empty(), routing.findRoute(MISSING)),
            () -> assertFalse(routing.hasRoute(MISSING))
        );
    }

    @Test
    void shouldRejectNullLookupId() {
        ItemPortRouting routing = new ItemPortRouting(
            Map.of(),
            List.of(),
            new PortRules<ItemPortId, ItemPortMode>(PortRules.ConfigurationType.FIXED, List.of())
        );

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> routing.findRoute(null)),
            () -> assertThrows(NullPointerException.class, () -> routing.hasRoute(null))
        );
    }

    @Test
    void shouldDefensivelyCopyMapAndPreserveSlotOrder() {
        ItemPortRoute original = new ItemPortRoute(
            List.of(CATALYST, FUEL),
            List.of(),
            List.of(FUEL, CATALYST)
        );
        Map<ItemPortId, ItemPortRoute> routes = new HashMap<>(Map.of(LEFT, original));
        PortRules<ItemPortId, ItemPortMode> rules = new PortRules<>(
            PortRules.ConfigurationType.CONFIGURABLE,
            List.of(new PortRule<>(
                LEFT,
                ItemPortMode.INPUT,
                Set.of(ItemPortMode.INPUT, ItemPortMode.SERVICE)
            ))
        );
        ItemPortRouting routing = new ItemPortRouting(routes, SLOT_DEFINITIONS, rules);

        routes.put(LEFT, input(FUEL));
        routes.put(RIGHT, input(CATALYST));
        routes.remove(LEFT);

        ItemPortRoute stored = routing.findRoute(LEFT).orElseThrow();
        assertAll(
            () -> assertEquals(original, stored),
            () -> assertEquals(List.of(CATALYST, FUEL), stored.inputSlots()),
            () -> assertEquals(List.of(FUEL, CATALYST), stored.serviceSlots()),
            () -> assertTrue(routing.hasRoute(LEFT)),
            () -> assertFalse(routing.hasRoute(RIGHT)),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> stored.inputSlots().clear()
            )
        );
    }

    @Test
    void shouldKeepRoutesOfDifferentPortsIndependent() {
        ItemPortRoute leftRoute = input(FUEL);
        ItemPortRoute rightRoute = input(CATALYST);
        PortRules<ItemPortId, ItemPortMode> rules = new PortRules<>(
            PortRules.ConfigurationType.FIXED,
            List.of(
                new PortRule<>(LEFT, ItemPortMode.INPUT, Set.of(ItemPortMode.INPUT)),
                new PortRule<>(RIGHT, ItemPortMode.INPUT, Set.of(ItemPortMode.INPUT))
            )
        );
        ItemPortRouting routing = new ItemPortRouting(
            Map.of(LEFT, leftRoute, RIGHT, rightRoute),
            SLOT_DEFINITIONS,
            rules
        );

        assertAll(
            () -> assertEquals(Optional.of(leftRoute), routing.findRoute(LEFT)),
            () -> assertEquals(Optional.of(rightRoute), routing.findRoute(RIGHT)),
            () -> assertNotEquals(routing.findRoute(LEFT), routing.findRoute(RIGHT))
        );
    }

    @Test
    void shouldDistinguishEmptyDisabledRouteFromMissingRoute() {
        ItemPortRoute empty = new ItemPortRoute(List.of(), List.of(), List.of());
        ItemPortRouting routing = new ItemPortRouting(
            Map.of(LEFT, empty),
            List.of(),
            fixed(LEFT, ItemPortMode.DISABLED)
        );

        assertAll(
            () -> assertEquals(Optional.of(empty), routing.findRoute(LEFT)),
            () -> assertTrue(routing.hasRoute(LEFT)),
            () -> assertEquals(Optional.empty(), routing.findRoute(MISSING)),
            () -> assertFalse(routing.hasRoute(MISSING))
        );
    }

    @Test
    void shouldAcceptEmptyRoutesWithEmptyRulesOfBothTypes() {
        for (PortRules.ConfigurationType type : PortRules.ConfigurationType.values()) {
            PortRules<ItemPortId, ItemPortMode> rules = new PortRules<ItemPortId, ItemPortMode>(type, List.of());
            ItemPortRouting routing = new ItemPortRouting(Map.of(), SLOT_DEFINITIONS, rules);

            assertAll(
                () -> assertEquals(Optional.empty(), routing.findRoute(LEFT)),
                () -> assertFalse(routing.hasRoute(LEFT))
            );
            assertDoesNotThrow(() -> new ItemPortRouting(Map.of(), List.of(), rules));
        }
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        PortRules<ItemPortId, ItemPortMode> rules = fixed(LEFT, ItemPortMode.INPUT);
        Map<ItemPortId, ItemPortRoute> routes = Map.of(LEFT, input(FUEL));

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRouting(null, SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRouting(routes, null, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRouting(routes, SLOT_DEFINITIONS, null)
            )
        );
    }

    @Test
    void shouldRejectNullMapKeysAndValues() {
        Map<ItemPortId, ItemPortRoute> nullKey = new HashMap<>();
        nullKey.put(null, input(FUEL));
        Map<ItemPortId, ItemPortRoute> nullValue = new HashMap<>();
        nullValue.put(LEFT, null);
        PortRules<ItemPortId, ItemPortMode> rules = fixed(LEFT, ItemPortMode.INPUT);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRouting(nullKey, SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortRouting(nullValue, SLOT_DEFINITIONS, rules)
            )
        );
    }

    @Test
    void shouldRejectNullSlotDefinition() {
        List<ItemSlotDefinition> definitions = new ArrayList<>(SLOT_DEFINITIONS);
        definitions.add(null);

        assertThrows(
            NullPointerException.class,
            () -> new ItemPortRouting(
                Map.of(LEFT, input(FUEL)),
                definitions,
                fixed(LEFT, ItemPortMode.INPUT)
            )
        );
    }

    @Test
    void shouldRejectSemanticErrorsDuringConstruction() {
        PortRules<ItemPortId, ItemPortMode> rules = fixed(LEFT, ItemPortMode.INPUT);
        ItemPortRoute duplicate = new ItemPortRoute(List.of(FUEL, FUEL), List.of(), List.of());
        ItemPortRoute empty = new ItemPortRoute(List.of(), List.of(), List.of());
        List<ItemSlotDefinition> definitions = new ArrayList<>(SLOT_DEFINITIONS);
        definitions.add(new ItemSlotDefinition(
            new ItemSlotId("catalyst"),
            ItemSlotRole.OUTPUT,
            1,
            resource -> true
        ));

        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(Map.of(), SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(
                    Map.of(LEFT, input(new ItemSlotId("unknown"))),
                    SLOT_DEFINITIONS,
                    rules
                )
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(Map.of(LEFT, input(PRODUCT)), SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(Map.of(LEFT, duplicate), SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(Map.of(LEFT, empty), SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRouting(Map.of(LEFT, input(FUEL)), definitions, rules)
            )
        );
    }
}
