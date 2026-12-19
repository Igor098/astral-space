package ru.greatdragonx.astralspace.common.fluid.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankRole;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.*;

class FluidPortRoutingRulesTest {
    private static final FluidPortId LEFT = new FluidPortId("left");
    private static final FluidPortId RIGHT = new FluidPortId("right");
    private static final FluidTankId IN = new FluidTankId("input");
    private static final FluidTankId OUT = new FluidTankId("output");
    private static final FluidTankId BOTH = new FluidTankId("bidirectional");
    private static final FluidPortRoute EMPTY = new FluidPortRoute(List.of(), List.of(), List.of());
    private static final List<FluidTankDefinition> DEFINITIONS = List.of(
        new FluidTankDefinition(IN, FluidTankRole.INPUT, 8_000, resource -> true),
        new FluidTankDefinition(OUT, FluidTankRole.OUTPUT, 8_000, resource -> true),
        new FluidTankDefinition(BOTH, FluidTankRole.BIDIRECTIONAL, 8_000, resource -> true)
    );

    private static PortRules<FluidPortId, FluidPortMode> fixed(FluidPortId portId, FluidPortMode mode) {
        return new PortRules<>(FIXED, List.of(new PortRule<>(portId, mode, Set.of(mode))));
    }

    private static PortRules<FluidPortId, FluidPortMode> configurable(FluidPortMode defaultMode, FluidPortMode... modes) {
        return new PortRules<>(
            CONFIGURABLE,
            List.of(new PortRule<>(LEFT, defaultMode, Set.of(modes)))
        );
    }

    private static FluidPortRoute route(FluidPortMode mode, FluidTankId... tankIds) {
        return switch (mode) {
            case INPUT -> new FluidPortRoute(List.of(tankIds), List.of(), List.of());
            case OUTPUT -> new FluidPortRoute(List.of(), List.of(tankIds), List.of());
            case SERVICE -> new FluidPortRoute(List.of(), List.of(), List.of(tankIds));
            case DISABLED -> EMPTY;
        };
    }

    @Test
    void shouldRejectNullRulesInValidatorAndRouting() {
        assertAll(
            () -> assertThrows(NullPointerException.class,
                () -> FluidPortRoutingValidator.validate(Map.of(), DEFINITIONS, null)),
            () -> assertThrows(NullPointerException.class,
                () -> new FluidPortRouting(Map.of(), DEFINITIONS, null))
        );
    }

    @Test
    void shouldRejectNullMapKeysAndValuesInValidator() {
        Map<FluidPortId, FluidPortRoute> nullKey = new HashMap<>();
        nullKey.put(null, EMPTY);
        Map<FluidPortId, FluidPortRoute> nullValue = new HashMap<>();
        nullValue.put(LEFT, null);
        PortRules<FluidPortId, FluidPortMode> rules = fixed(LEFT, DISABLED);

        assertAll(
            () -> assertThrows(NullPointerException.class,
                () -> FluidPortRoutingValidator.validate(nullKey, DEFINITIONS, rules)),
            () -> assertThrows(NullPointerException.class,
                () -> FluidPortRoutingValidator.validate(nullValue, DEFINITIONS, rules))
        );
    }

    @Test
    void shouldRejectMissingRouteForKnownPort() {
        assertThrows(IllegalArgumentException.class, () -> FluidPortRoutingValidator.validate(
            Map.of(), DEFINITIONS, fixed(LEFT, DISABLED)
        ));
    }

    @Test
    void shouldRejectRouteForUnknownPortEvenWhenCountsMatch() {
        assertThrows(IllegalArgumentException.class, () -> FluidPortRoutingValidator.validate(
            Map.of(RIGHT, EMPTY), DEFINITIONS, fixed(LEFT, DISABLED)
        ));
    }

    @Test
    void shouldRequireNonEmptyRouteForEveryAllowedActiveMode() {
        for (FluidPortMode mode : List.of(INPUT, OUTPUT, SERVICE)) {
            IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> FluidPortRoutingValidator.validate(
                    Map.of(LEFT, EMPTY), DEFINITIONS, fixed(LEFT, mode)
                )
            );

            assertTrue(error.getMessage().contains(mode.name()));
            assertTrue(error.getMessage().contains(LEFT.value()));
        }
    }

    @Test
    void shouldRejectNonEmptyRouteForEveryDisallowedActiveMode() {
        for (FluidPortMode mode : List.of(INPUT, OUTPUT, SERVICE)) {
            FluidTankId tankId = mode == OUTPUT ? OUT : IN;
            IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> FluidPortRoutingValidator.validate(
                    Map.of(LEFT, route(mode, tankId)), DEFINITIONS, fixed(LEFT, DISABLED)
                )
            );

            assertTrue(error.getMessage().contains(mode.name()));
            assertTrue(error.getMessage().contains(LEFT.value()));
        }
    }

    @Test
    void shouldRejectDuplicateTankIdsInsideEveryList() {
        for (FluidPortMode mode : List.of(INPUT, OUTPUT, SERVICE)) {
            FluidTankId tankId = mode == OUTPUT ? OUT : IN;
            FluidPortRoute duplicate = route(mode, tankId, new FluidTankId(tankId.value()));

            IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> FluidPortRoutingValidator.validate(
                    Map.of(LEFT, duplicate), DEFINITIONS, fixed(LEFT, mode)
                )
            );

            assertTrue(error.getMessage().contains("Duplicate"));
            assertTrue(error.getMessage().contains(tankId.value()));
            assertTrue(error.getMessage().contains(LEFT.value()));
        }
    }

    @Test
    void shouldAllowSameBidirectionalTankInInputAndOutputRoutes() {
        FluidPortRoute route = new FluidPortRoute(List.of(BOTH), List.of(BOTH), List.of());
        PortRules<FluidPortId, FluidPortMode> rules = configurable(INPUT, INPUT, OUTPUT, DISABLED);

        assertDoesNotThrow(() -> FluidPortRoutingValidator.validate(
            Map.of(LEFT, route), DEFINITIONS, rules
        ));
    }

    @Test
    void shouldRequireAllAllowedRoutesEvenWhenDefaultModeIsDisabled() {
        PortRules<FluidPortId, FluidPortMode> rules = configurable(DISABLED, INPUT, SERVICE, DISABLED);
        FluidPortRoute inputOnly = route(INPUT, IN);
        FluidPortRoute inputAndService = new FluidPortRoute(List.of(IN), List.of(), List.of(IN));

        assertAll(
            () -> assertThrows(IllegalArgumentException.class,
                () -> FluidPortRoutingValidator.validate(
                    Map.of(LEFT, inputOnly), DEFINITIONS, rules)),
            () -> assertDoesNotThrow(() -> FluidPortRoutingValidator.validate(
                Map.of(LEFT, inputAndService), DEFINITIONS, rules))
        );
    }

    @Test
    void shouldAcceptConfigurableRulesWithoutDisabledMode() {
        PortRules<FluidPortId, FluidPortMode> rules = configurable(INPUT, INPUT, SERVICE);
        FluidPortRoute route = new FluidPortRoute(List.of(IN), List.of(), List.of(IN));

        assertDoesNotThrow(() -> FluidPortRoutingValidator.validate(
            Map.of(LEFT, route), DEFINITIONS, rules
        ));
    }

    @Test
    void shouldAcceptFixedDisabledRouteWithNoTankDefinitions() {
        FluidPortRouting routing = new FluidPortRouting(
            Map.of(LEFT, EMPTY), List.of(), fixed(LEFT, DISABLED)
        );

        assertAll(
            () -> assertTrue(routing.hasRoute(LEFT)),
            () -> assertEquals(EMPTY, routing.findRoute(LEFT).orElseThrow())
        );
    }

    @Test
    void shouldAcceptEmptyRoutesWithEmptyRulesOfBothTypes() {
        for (PortRules.ConfigurationType type : PortRules.ConfigurationType.values()) {
            PortRules<FluidPortId, FluidPortMode> rules = new PortRules<FluidPortId, FluidPortMode>(type, List.of());

            assertDoesNotThrow(() -> new FluidPortRouting(Map.of(), DEFINITIONS, rules));
        }
    }

    @Test
    void shouldPropagateRuleMismatchDuringRoutingConstruction() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class,
                () -> new FluidPortRouting(Map.of(RIGHT, EMPTY), DEFINITIONS, fixed(LEFT, DISABLED))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> new FluidPortRouting(Map.of(LEFT, EMPTY), DEFINITIONS, fixed(LEFT, INPUT))),
            () -> assertThrows(IllegalArgumentException.class,
                () -> new FluidPortRouting(Map.of(LEFT, route(INPUT, IN)), DEFINITIONS, fixed(LEFT, DISABLED)))
        );
    }

    @Test
    void shouldNotEvaluateFluidPredicatesDuringValidation() {
        AtomicInteger evaluations = new AtomicInteger();
        List<FluidTankDefinition> definitions = List.of(
            new FluidTankDefinition(IN, FluidTankRole.INPUT, 8_000, resource -> {
                evaluations.incrementAndGet();
                return true;
            })
        );
        FluidPortRoute route = new FluidPortRoute(List.of(IN), List.of(), List.of(IN));

        FluidPortRoutingValidator.validate(
            Map.of(LEFT, route), definitions, configurable(INPUT, INPUT, SERVICE, DISABLED)
        );

        assertEquals(0, evaluations.get());
    }

    @Test
    void shouldAcceptLavaGeneratorRoutingConfiguration() {
        List<FluidPortId> portIds = List.of("back", "left", "right", "top", "bottom").stream()
            .map(side -> new FluidPortId("lava_generator." + side))
            .toList();
        FluidPortId right = new FluidPortId("lava_generator.right");
        FluidPortRoute route = new FluidPortRoute(List.of(IN), List.of(), List.of(IN));
        Map<FluidPortId, FluidPortRoute> routes = new HashMap<>();
        List<PortRule<FluidPortId, FluidPortMode>> rules = portIds.stream()
            .map(id -> new PortRule<>(
                id, id.equals(right) ? INPUT : DISABLED, Set.of(INPUT, SERVICE, DISABLED)
            ))
            .toList();
        portIds.forEach(id -> routes.put(id, route));

        FluidPortRouting routing = new FluidPortRouting(
            routes, DEFINITIONS, new PortRules<>(CONFIGURABLE, rules)
        );

        for (FluidPortId portId : portIds) {
            assertEquals(route, routing.findRoute(portId).orElseThrow());
        }
    }
}
