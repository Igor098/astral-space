package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortRoutingValidatorTest {
    private static final ItemPortId LEFT = new ItemPortId("left");
    private static final ItemPortId RIGHT = new ItemPortId("right");
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId CATALYST = new ItemSlotId("catalyst");
    private static final ItemSlotId PRODUCT = new ItemSlotId("product");
    private static final ItemSlotId MISSING = new ItemSlotId("missing");
    private static final ItemPortRoute EMPTY = new ItemPortRoute(List.of(), List.of(), List.of());
    private static final List<ItemSlotDefinition> SLOT_DEFINITIONS = List.of(
        slot(
            FUEL,
            ItemSlotRole.INPUT
        ),
        slot(CATALYST, ItemSlotRole.INPUT),
        slot(PRODUCT, ItemSlotRole.OUTPUT)
    );

    private static ItemSlotDefinition slot(
        ItemSlotId id,
        ItemSlotRole role
    )
    {
        return new ItemSlotDefinition(id, role, 64, resource -> true);
    }

    private static PortRule<ItemPortId, ItemPortMode> rule(
        ItemPortId portId,
        ItemPortMode mode
    )
    {
        return new PortRule<>(portId, mode, Set.of(mode));
    }

    @SafeVarargs
    private static PortRules<ItemPortId, ItemPortMode> fixed(PortRule<ItemPortId, ItemPortMode>... rules) {
        return new PortRules<>(PortRules.ConfigurationType.FIXED, List.of(rules));
    }

    private static PortRules<ItemPortId, ItemPortMode> configurable(
        ItemPortMode defaultMode,
        ItemPortMode... allowedModes
    )
    {
        return new PortRules<>(
            PortRules.ConfigurationType.CONFIGURABLE,
            List.of(new PortRule<>(LEFT, defaultMode, Set.of(allowedModes)))
        );
    }

    private static ItemPortRoute input(ItemSlotId... slotIds) {
        return new ItemPortRoute(List.of(slotIds), List.of(), List.of());
    }

    private static ItemPortRoute output(ItemSlotId... slotIds) {
        return new ItemPortRoute(List.of(), List.of(slotIds), List.of());
    }

    private static ItemPortRoute service(ItemSlotId... slotIds) {
        return new ItemPortRoute(List.of(), List.of(), List.of(slotIds));
    }

    private static void validate(
        ItemPortRoute route,
        ItemPortMode mode
    )
    {
        ItemPortRoutingValidator.validate(
            Map.of(LEFT, route),
            SLOT_DEFINITIONS,
            fixed(rule(LEFT, mode))
        );
    }

    @Test
    void shouldAcceptEmptyRoutesWithEmptyRulesOfBothTypes() {
        for (PortRules.ConfigurationType type : PortRules.ConfigurationType.values()) {
            PortRules<ItemPortId, ItemPortMode> rules = new PortRules<ItemPortId, ItemPortMode>(type, List.of());

            assertAll(
                () -> assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
                    Map.of(),
                    List.of(),
                    rules
                )),
                () -> assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
                    Map.of(),
                    SLOT_DEFINITIONS,
                    rules
                ))
            );
        }
    }

    @Test
    void shouldAcceptAllValidFixedModes() {
        assertAll(
            () -> assertDoesNotThrow(() -> validate(input(FUEL), ItemPortMode.INPUT)),
            () -> assertDoesNotThrow(() -> validate(output(PRODUCT), ItemPortMode.OUTPUT)),
            () -> assertDoesNotThrow(() -> validate(service(FUEL), ItemPortMode.SERVICE)),
            () -> assertDoesNotThrow(() -> validate(EMPTY, ItemPortMode.DISABLED))
        );
    }

    @Test
    void shouldAcceptFixedDisabledWithNoSlotDefinitions() {
        assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
            Map.of(LEFT, EMPTY),
            List.of(),
            fixed(rule(LEFT, ItemPortMode.DISABLED))
        ));
    }

    @Test
    void shouldAcceptSameInputSlotForInputAndServiceModes() {
        ItemPortRoute route = new ItemPortRoute(
            List.of(FUEL),
            List.of(),
            List.of(new ItemSlotId("fuel"))
        );
        PortRules<ItemPortId, ItemPortMode> rules = configurable(
            ItemPortMode.DISABLED,
            ItemPortMode.INPUT,
            ItemPortMode.SERVICE,
            ItemPortMode.DISABLED
        );

        assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
            Map.of(LEFT, route),
            SLOT_DEFINITIONS,
            rules
        ));
    }

    @Test
    void shouldAcceptSeveralSlotsInOneListAndCompareIdsByValue() {
        assertDoesNotThrow(() -> validate(
            input(new ItemSlotId("catalyst"), new ItemSlotId("fuel")),
            ItemPortMode.INPUT
        ));
    }

    @Test
    void shouldAllowMultiplePortsToReferenceSameSlot() {
        assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
            Map.of(
                LEFT,
                input(FUEL),
                RIGHT,
                input(new ItemSlotId("fuel"))
            ),
            SLOT_DEFINITIONS,
            fixed(rule(LEFT, ItemPortMode.INPUT), rule(RIGHT, ItemPortMode.INPUT))
        ));
    }

    @Test
    void shouldAcceptUnusedSlotDefinitions() {
        assertDoesNotThrow(() -> validate(input(FUEL), ItemPortMode.INPUT));
    }

    @Test
    void shouldRejectNullArguments() {
        PortRules<ItemPortId, ItemPortMode> rules = fixed();

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> ItemPortRoutingValidator.validate(null, SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> ItemPortRoutingValidator.validate(Map.of(), null, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> ItemPortRoutingValidator.validate(Map.of(), SLOT_DEFINITIONS, null)
            )
        );
    }

    @Test
    void shouldRejectNullMapKeysAndValues() {
        Map<ItemPortId, ItemPortRoute> nullKey = new HashMap<>();
        nullKey.put(null, input(FUEL));
        Map<ItemPortId, ItemPortRoute> nullValue = new HashMap<>();
        nullValue.put(LEFT, null);
        PortRules<ItemPortId, ItemPortMode> rules = fixed(rule(LEFT, ItemPortMode.INPUT));

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> ItemPortRoutingValidator.validate(nullKey, SLOT_DEFINITIONS, rules)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> ItemPortRoutingValidator.validate(nullValue, SLOT_DEFINITIONS, rules)
            )
        );
    }

    @Test
    void shouldRejectNullSlotDefinitionEvenWithoutRoutes() {
        List<ItemSlotDefinition> definitions = new ArrayList<>(SLOT_DEFINITIONS);
        definitions.add(null);

        assertThrows(
            NullPointerException.class,
            () -> ItemPortRoutingValidator.validate(Map.of(), definitions, fixed())
        );
    }

    @Test
    void shouldRejectDuplicateReferencedSlotDefinitions() {
        List<ItemSlotDefinition> definitions = List.of(
            slot(FUEL, ItemSlotRole.INPUT),
            slot(new ItemSlotId("fuel"), ItemSlotRole.OUTPUT)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> ItemPortRoutingValidator.validate(
                Map.of(LEFT, input(FUEL)),
                definitions,
                fixed(rule(LEFT, ItemPortMode.INPUT))
            )
        );
    }

    @Test
    void shouldRejectDuplicateUnusedSlotDefinitionsEvenWithoutRoutes() {
        List<ItemSlotDefinition> definitions = List.of(
            slot(FUEL, ItemSlotRole.INPUT),
            slot(new ItemSlotId("fuel"), ItemSlotRole.INPUT)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> ItemPortRoutingValidator.validate(Map.of(), definitions, fixed())
        );
    }

    @Test
    void shouldRejectUnknownSlotInEveryDirection() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(MISSING), ItemPortMode.INPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(output(MISSING), ItemPortMode.OUTPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(service(MISSING), ItemPortMode.SERVICE)
            )
        );
    }

    @Test
    void shouldRejectUnknownSlotWhenNoDefinitionsExist() {
        assertThrows(
            IllegalArgumentException.class,
            () -> ItemPortRoutingValidator.validate(
                Map.of(LEFT, input(FUEL)),
                List.of(),
                fixed(rule(LEFT, ItemPortMode.INPUT))
            )
        );
    }

    @Test
    void shouldRejectDuplicateSlotIdsInsideEveryList() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(FUEL, CATALYST, new ItemSlotId("fuel")), ItemPortMode.INPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(output(PRODUCT, new ItemSlotId("product")), ItemPortMode.OUTPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(service(FUEL, new ItemSlotId("fuel")), ItemPortMode.SERVICE)
            )
        );
    }

    @Test
    void shouldRejectIncompatibleSlotRoleInEveryDirection() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(PRODUCT), ItemPortMode.INPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(output(FUEL), ItemPortMode.OUTPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(service(PRODUCT), ItemPortMode.SERVICE)
            )
        );
    }

    @Test
    void shouldCheckEverySlotInTheList() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(FUEL, MISSING), ItemPortMode.INPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(FUEL, PRODUCT), ItemPortMode.INPUT)
            )
        );
    }

    @Test
    void shouldCheckAllPorts() {
        assertThrows(
            IllegalArgumentException.class,
            () -> ItemPortRoutingValidator.validate(
                Map.of(LEFT, input(FUEL), RIGHT, output(MISSING)),
                SLOT_DEFINITIONS,
                fixed(rule(LEFT, ItemPortMode.INPUT), rule(RIGHT, ItemPortMode.OUTPUT))
            )
        );
    }

    @Test
    void shouldRejectMissingRouteForKnownPort() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(),
                    SLOT_DEFINITIONS,
                    fixed(rule(LEFT, ItemPortMode.DISABLED))
                )
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(LEFT, input(FUEL)),
                    SLOT_DEFINITIONS,
                    fixed(rule(LEFT, ItemPortMode.INPUT), rule(RIGHT, ItemPortMode.DISABLED))
                )
            )
        );
    }

    @Test
    void shouldRejectRouteForUnknownPort() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(LEFT, EMPTY),
                    SLOT_DEFINITIONS,
                    fixed()
                )
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(LEFT, EMPTY, RIGHT, EMPTY),
                    SLOT_DEFINITIONS,
                    fixed(rule(LEFT, ItemPortMode.DISABLED))
                )
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(RIGHT, EMPTY),
                    SLOT_DEFINITIONS,
                    fixed(rule(LEFT, ItemPortMode.DISABLED))
                )
            )
        );
    }

    @Test
    void shouldRequireNonEmptyRouteForEveryAllowedActiveMode() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(EMPTY, ItemPortMode.INPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(EMPTY, ItemPortMode.OUTPUT)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(EMPTY, ItemPortMode.SERVICE)
            )
        );
    }

    @Test
    void shouldRejectNonEmptyRouteForEveryDisallowedActiveMode() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(input(FUEL), ItemPortMode.DISABLED)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(output(PRODUCT), ItemPortMode.DISABLED)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> validate(service(FUEL), ItemPortMode.DISABLED)
            )
        );
    }

    @Test
    void shouldRequireAllAllowedRoutesEvenWhenDefaultModeIsDisabled() {
        PortRules<ItemPortId, ItemPortMode> rules = configurable(
            ItemPortMode.DISABLED,
            ItemPortMode.DISABLED,
            ItemPortMode.INPUT,
            ItemPortMode.OUTPUT,
            ItemPortMode.SERVICE
        );
        ItemPortRoute valid = new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of(FUEL));

        assertAll(
            () -> assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
                Map.of(LEFT, valid),
                SLOT_DEFINITIONS,
                rules
            )), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(
                        LEFT,
                        new ItemPortRoute(List.of(), valid.outputSlots(), valid.serviceSlots())
                    ), SLOT_DEFINITIONS, rules
                )
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(
                        LEFT,
                        new ItemPortRoute(valid.inputSlots(), List.of(), valid.serviceSlots())
                    ), SLOT_DEFINITIONS, rules
                )
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> ItemPortRoutingValidator.validate(
                    Map.of(
                        LEFT,
                        new ItemPortRoute(valid.inputSlots(), valid.outputSlots(), List.of())
                    ), SLOT_DEFINITIONS, rules
                )
            )
        );
    }

    @Test
    void shouldRejectDisallowedOutputRouteForConfigurablePort() {
        PortRules<ItemPortId, ItemPortMode> rules = configurable(
            ItemPortMode.DISABLED,
            ItemPortMode.DISABLED,
            ItemPortMode.INPUT,
            ItemPortMode.SERVICE
        );
        ItemPortRoute invalid = new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of(FUEL));

        assertThrows(
            IllegalArgumentException.class,
            () -> ItemPortRoutingValidator.validate(Map.of(LEFT, invalid), SLOT_DEFINITIONS, rules)
        );
    }

    @Test
    void shouldAcceptConfigurableRulesWithoutDisabledMode() {
        PortRules<ItemPortId, ItemPortMode> rules = configurable(
            ItemPortMode.INPUT,
            ItemPortMode.INPUT,
            ItemPortMode.OUTPUT
        );
        ItemPortRoute route = new ItemPortRoute(List.of(FUEL), List.of(PRODUCT), List.of());

        assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(
            Map.of(LEFT, route),
            SLOT_DEFINITIONS,
            rules
        ));
        assertDoesNotThrow(() -> new ItemPortRouting(Map.of(LEFT, route), SLOT_DEFINITIONS, rules));
    }

    @Test
    void shouldAcceptCoalGeneratorRoutingConfiguration() {
        // Будущая конфигурация Coal согласно спецификации, без создания BlockEntity.
        List<ItemPortId> portIds = List.of(
            new ItemPortId("coal_generator.back"),
            new ItemPortId("coal_generator.left"),
            new ItemPortId("coal_generator.right"),
            new ItemPortId("coal_generator.top"),
            new ItemPortId("coal_generator.bottom")
        );
        ItemPortId top = new ItemPortId("coal_generator.top");
        ItemPortId front = new ItemPortId("coal_generator.front");
        Set<ItemPortMode> modes = Set.of(
            ItemPortMode.INPUT,
            ItemPortMode.SERVICE,
            ItemPortMode.DISABLED
        );
        ItemPortRoute route = new ItemPortRoute(List.of(FUEL), List.of(), List.of(FUEL));
        Map<ItemPortId, ItemPortRoute> routes = new HashMap<>();
        List<PortRule<ItemPortId, ItemPortMode>> portRules = new ArrayList<>();
        for (ItemPortId portId : portIds) {
            routes.put(portId, route);
            portRules.add(new PortRule<>(
                portId,
                portId.equals(top) ? ItemPortMode.INPUT : ItemPortMode.DISABLED,
                modes
            ));
        }
        PortRules<ItemPortId, ItemPortMode> rules = new PortRules<>(
            PortRules.ConfigurationType.CONFIGURABLE,
            portRules
        );
        ItemPortRouting routing = new ItemPortRouting(
            routes,
            List.of(slot(FUEL, ItemSlotRole.INPUT)),
            rules
        );

        assertAll(
            () -> assertEquals(5, rules.portIds().size()),
            () -> assertEquals(ItemPortMode.INPUT, rules.defaultModes().get(top)),
            () -> assertEquals(
                4L,
                rules.defaultModes()
                    .values()
                    .stream()
                    .filter(mode -> mode == ItemPortMode.DISABLED)
                    .count()
            ),
            () -> assertFalse(rules.portIds().contains(front)),
            () -> assertFalse(routing.hasRoute(front)),
            () -> assertEquals(Optional.empty(), routing.findRoute(front))
        );
        for (ItemPortId portId : portIds) {
            ItemPortRoute registered = routing.findRoute(portId).orElseThrow();
            assertAll(
                () -> assertEquals(List.of(FUEL), registered.inputSlots()),
                () -> assertTrue(registered.outputSlots().isEmpty()),
                () -> assertEquals(List.of(FUEL), registered.serviceSlots()),
                () -> assertEquals(modes, rules.allowedModes().get(portId))
            );
        }
    }

    @Test
    void shouldNotEvaluateItemPredicatesOrModifyInputCollections() {
        ItemSlotDefinition fuel = new ItemSlotDefinition(
            FUEL, ItemSlotRole.INPUT, 64, resource -> {
            throw new AssertionError(
                "Item predicate must not be evaluated during routing validation");
        }
        );
        ItemSlotDefinition catalyst = new ItemSlotDefinition(
            CATALYST, ItemSlotRole.INPUT, 32, resource -> {
            throw new AssertionError("Unused item predicate must not be evaluated");
        }
        );
        List<ItemSlotDefinition> definitions = new ArrayList<>(List.of(fuel, catalyst));
        ItemPortRoute route = input(FUEL);
        Map<ItemPortId, ItemPortRoute> routes = new LinkedHashMap<>(Map.of(LEFT, route));
        PortRules<ItemPortId, ItemPortMode> rules = fixed(rule(LEFT, ItemPortMode.INPUT));
        List<ItemSlotDefinition> expectedDefinitions = List.copyOf(definitions);
        Map<ItemPortId, ItemPortRoute> expectedRoutes = Map.copyOf(routes);
        List<PortRule<ItemPortId, ItemPortMode>> expectedRules = List.copyOf(rules.rules());

        assertDoesNotThrow(() -> ItemPortRoutingValidator.validate(routes, definitions, rules));
        assertDoesNotThrow(() -> new ItemPortRouting(routes, definitions, rules));
        assertAll(
            () -> assertEquals(expectedDefinitions, definitions),
            () -> assertEquals(expectedRoutes, routes),
            () -> assertEquals(expectedRules, rules.rules()),
            () -> assertEquals(List.of(FUEL), route.inputSlots())
        );
    }
}
