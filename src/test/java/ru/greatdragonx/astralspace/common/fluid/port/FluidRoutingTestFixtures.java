package ru.greatdragonx.astralspace.common.fluid.port;

import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FluidRoutingTestFixtures {
    private FluidRoutingTestFixtures() {}

    // Compatibility fixtures for tests of the existing routing and handler contracts.
    // Tests of rule/route consistency must supply independent, explicit rules.
    private static PortRules<FluidPortId, FluidPortMode> rulesForRoutes(Map<FluidPortId, FluidPortRoute> routes) {
        Map<FluidPortId, EnumSet<FluidPortMode>> modesByPort = new LinkedHashMap<>();
        if (routes != null) {
            routes.forEach((portId, route) -> {
                // Leave malformed maps for the production validator to reject.
                if (portId == null || route == null) {
                    return;
                }

                EnumSet<FluidPortMode> modes = EnumSet.noneOf(FluidPortMode.class);
                if (!route.inputTanks().isEmpty()) {
                    modes.add(FluidPortMode.INPUT);
                }
                if (!route.outputTanks().isEmpty()) {
                    modes.add(FluidPortMode.OUTPUT);
                }
                if (!route.serviceTanks().isEmpty()) {
                    modes.add(FluidPortMode.SERVICE);
                }
                if (modes.isEmpty()) {
                    modes.add(FluidPortMode.DISABLED);
                }
                modesByPort.put(portId, modes);
            });
        }

        boolean configurable = modesByPort.values().stream().anyMatch(modes -> modes.size() > 1);
        List<PortRule<FluidPortId, FluidPortMode>> rules = new ArrayList<>();
        modesByPort.forEach((portId, modes) -> {
            FluidPortMode defaultMode = modes.iterator().next();
            if (configurable) {
                modes.add(FluidPortMode.DISABLED);
                if (modes.size() < 2) {
                    throw new AssertionError("Fixture mixes an empty route and multi-mode rules");
                }
            }
            rules.add(new PortRule<>(portId, defaultMode, Set.copyOf(modes)));
        });

        return new PortRules<>(
            configurable
                ? PortRules.ConfigurationType.CONFIGURABLE
                : PortRules.ConfigurationType.FIXED,
            rules
        );
    }

    static FluidPortRouting routingWithDerivedRules(
        Map<FluidPortId, FluidPortRoute> routes,
        List<FluidTankDefinition> tankDefinitions
    )
    {
        return new FluidPortRouting(routes, tankDefinitions, rulesForRoutes(routes));
    }

    static void validateWithDerivedRules(
        Map<FluidPortId, FluidPortRoute> routes,
        List<FluidTankDefinition> tankDefinitions
    )
    {
        FluidPortRoutingValidator.validate(routes, tankDefinitions, rulesForRoutes(routes));
    }
}
