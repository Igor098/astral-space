package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortId;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class PortPolicyContractTest {
    private enum TestMode implements PortMode {
        IDLE,
        OTHER_NEUTRAL,
        IN,
        OUT,
        BOTH;

        @Override
        public boolean allowsInsert() {
            return this == IN || this == BOTH;
        }

        @Override
        public boolean allowsExtract() {
            return this == OUT || this == BOTH;
        }
    }

    private record TestPortId(@NonNull String value) implements PortId<TestMode> {}

    private static final TestPortId PORT = new TestPortId("test.port");
    private static final TestPortId UNKNOWN = new TestPortId("test.unknown");

    private static PortRules<TestPortId, TestMode> configurableRules() {
        return new PortRules<>(
            CONFIGURABLE,
            List.of(new PortRule<>(PORT, TestMode.IN, Set.of(TestMode.IN, TestMode.OUT)))
        );
    }

    private static PortRules<TestPortId, TestMode> fixedRules() {
        return new PortRules<>(
            FIXED,
            List.of(new PortRule<>(PORT, TestMode.IN, Set.of(TestMode.IN)))
        );
    }

    // RPDISABLED-01
    @Test
    void shouldRejectNullDisabledModeInAllConstructorsAndFactory() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new FixedPortPolicy<>(Map.of(PORT, TestMode.IN), null, id -> true)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new ConfigurablePortPolicy<>(
                    Map.of(PORT, Set.of(TestMode.IN)),
                    null,
                    id -> TestMode.IN,
                    id -> true
                )
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<>(
                    Map.of(PORT, TestMode.IN), null, id -> {
                }
                )
            ), () -> assertThrows(
                NullPointerException.class,
                () -> PortPolicyFactory.create(
                    fixedRules(), null, id -> true, id -> {
                    }
                )
            ), () -> assertThrows(
                NullPointerException.class,
                () -> PortPolicyFactory.create(
                    configurableRules(), null, id -> true, id -> {
                    }
                )
            )
        );
    }

    // RPDISABLED-01
    @Test
    void shouldRejectDisabledModeAllowingAnyTransferDirection() {
        for (TestMode mode : List.of(TestMode.IN, TestMode.OUT, TestMode.BOTH)) {
            assertAll(
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> new FixedPortPolicy<>(Map.of(PORT, TestMode.IN), mode, id -> true)
                ), () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> new ConfigurablePortPolicy<>(
                        Map.of(PORT, Set.of(TestMode.IN)),
                        mode,
                        id -> TestMode.IN,
                        id -> true
                    )
                ), () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> new PortConfiguration<>(
                        Map.of(PORT, TestMode.IN), mode, id -> {
                    }
                    )
                ), () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> PortPolicyFactory.create(
                        fixedRules(), mode, id -> true, id -> {
                        }
                    )
                ), () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> PortPolicyFactory.create(
                        configurableRules(), mode, id -> true, id -> {
                        }
                    )
                )
            );
        }
    }

    // RPDISABLED-02
    @Test
    void shouldUseExplicitNeutralModeForUnknownPortsAndEmptyMaps() {
        var fixed = new FixedPortPolicy<>(Map.of(PORT, TestMode.IN), TestMode.IDLE, id -> true);
        var emptyFixed = new FixedPortPolicy<TestPortId, TestMode>(
            Map.of(),
            TestMode.IDLE,
            id -> fail("Availability must not be queried")
        );
        var emptyConfigurable = new ConfigurablePortPolicy<TestPortId, TestMode>(
            Map.of(),
            TestMode.IDLE,
            id -> fail("Mode provider must not be queried"),
            id -> fail("Availability must not be queried")
        );
        var configuration = new PortConfiguration<TestPortId, TestMode>(
            Map.of(),
            TestMode.IDLE,
            id -> fail("Callback must not be invoked")
        );

        assertAll(
            () -> assertSame(TestMode.IN, fixed.getMode(PORT)),
            () -> assertSame(TestMode.IDLE, fixed.getMode(UNKNOWN)),
            () -> assertSame(TestMode.IDLE, emptyFixed.getMode(PORT)),
            () -> assertFalse(emptyFixed.isAvailable(PORT)),
            () -> assertSame(TestMode.IDLE, emptyConfigurable.getMode(PORT)),
            () -> assertFalse(emptyConfigurable.isAvailable(PORT)),
            () -> assertSame(TestMode.IDLE, configuration.getMode(PORT)),
            () -> assertTrue(configuration.snapshot().isEmpty())
        );
    }

    // RPDISABLED-02
    @Test
    void shouldUseExplicitNeutralModeForMissingOrForbiddenCurrentMode() {
        AtomicReference<TestMode> currentMode = new AtomicReference<>();
        var policy = new ConfigurablePortPolicy<>(
            Map.of(PORT, Set.of(TestMode.IN, TestMode.OUT)),
            TestMode.IDLE,
            id -> currentMode.get(),
            id -> true
        );

        assertSame(TestMode.IDLE, policy.getMode(PORT));
        currentMode.set(TestMode.OTHER_NEUTRAL);
        assertSame(TestMode.IDLE, policy.getMode(PORT));
        currentMode.set(TestMode.IN);
        assertSame(TestMode.IN, policy.getMode(PORT));

        assertAll(
            () -> assertSame(TestMode.IDLE, policy.getMode(UNKNOWN)),
            () -> assertFalse(policy.canChangeMode(PORT, TestMode.IDLE)),
            () -> assertTrue(policy.isAvailable(PORT))
        );
    }

    // RPDISABLED-03
    @Test
    void shouldExposeExactDisabledModeWithoutMutatingConfiguration() {
        List<TestPortId> notifications = new ArrayList<>();
        var configuration = new PortConfiguration<>(
            Map.of(PORT, TestMode.IN),
            TestMode.OTHER_NEUTRAL,
            notifications::add
        );
        Map<TestPortId, TestMode> before = configuration.snapshot();

        assertAll(
            () -> assertSame(TestMode.OTHER_NEUTRAL, configuration.getDisabledMode()),
            () -> assertSame(TestMode.class, configuration.getDisabledMode().getDeclaringClass()),
            () -> assertEquals(before, configuration.snapshot()),
            () -> assertTrue(notifications.isEmpty())
        );
    }

    // RPFACTORY-01
    @Test
    void shouldForwardTypedDisabledModeForBothEmptyRuleTypes() {
        for (var type : PortRules.ConfigurationType.values()) {
            PortRules<TestPortId, TestMode> rules = new PortRules<>(type, List.of());
            var result = PortPolicyFactory.create(
                rules,
                TestMode.OTHER_NEUTRAL,
                id -> fail("Availability must not be queried"),
                id -> fail("Callback must not be invoked")
            );

            assertSame(TestMode.OTHER_NEUTRAL, result.policy().getMode(PORT));
            assertFalse(result.policy().isAvailable(PORT));

            if (type == FIXED) {
                assertInstanceOf(FixedPortPolicy.class, result.policy());
                assertNull(result.configuration());
            } else {
                assertInstanceOf(ConfigurablePortPolicy.class, result.policy());
                assertNotNull(result.configuration());
                assertSame(TestMode.OTHER_NEUTRAL, result.configuration().getDisabledMode());
                assertSame(TestMode.OTHER_NEUTRAL, result.configuration().getMode(PORT));
                assertTrue(result.configuration().snapshot().isEmpty());
            }
        }
    }

    // RPFACTORY-01
    @Test
    void shouldForwardTypedDisabledModeEvenWhenNotAllowedByRules() {
        var rules = configurableRules();
        List<TestPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            rules,
            TestMode.OTHER_NEUTRAL,
            id -> true,
            notifications::add
        );
        var configuration = result.configuration();

        assertNotNull(configuration);
        assertAll(
            () -> assertSame(TestMode.OTHER_NEUTRAL, configuration.getDisabledMode()),
            () -> assertSame(TestMode.OTHER_NEUTRAL, configuration.getMode(UNKNOWN)),
            () -> assertSame(TestMode.OTHER_NEUTRAL, result.policy().getMode(UNKNOWN)),
            () -> assertSame(TestMode.IN, result.policy().getMode(PORT)),
            () -> assertFalse(result.policy().canChangeMode(PORT, TestMode.OTHER_NEUTRAL)),
            () -> assertTrue(notifications.isEmpty())
        );

        assertTrue(configuration.changeMode(PORT, TestMode.OUT, result.policy()));
        assertSame(TestMode.OUT, result.policy().getMode(PORT));
        assertEquals(List.of(PORT), notifications);
    }

    // RPFACTORY-02
    @Test
    void shouldKeepPoliciesAndConfigurationsIndependentAcrossResourceTypes() {
        String id = "test.shared";
        EnergyPortId energyPort = new EnergyPortId(id);
        ItemPortId itemPort = new ItemPortId(id);
        FluidPortId fluidPort = new FluidPortId(id);
        PortRules<EnergyPortId, EnergyPortMode> energyRules = new PortRules<>(
            CONFIGURABLE, List.of(new PortRule<>(
            energyPort,
            EnergyPortMode.INPUT,
            Set.of(EnergyPortMode.INPUT, EnergyPortMode.OUTPUT, EnergyPortMode.DISABLED)
        ))
        );
        PortRules<ItemPortId, ItemPortMode> itemRules = new PortRules<>(
            CONFIGURABLE, List.of(new PortRule<>(
            itemPort,
            ItemPortMode.INPUT,
            Set.of(ItemPortMode.INPUT, ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
        ))
        );
        PortRules<FluidPortId, FluidPortMode> fluidRules = new PortRules<>(
            CONFIGURABLE, List.of(new PortRule<>(
            fluidPort,
            FluidPortMode.INPUT,
            Set.of(FluidPortMode.INPUT, FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
        ))
        );
        List<EnergyPortId> energyChanges = new ArrayList<>();
        List<EnergyPortId> otherEnergyChanges = new ArrayList<>();
        List<ItemPortId> itemChanges = new ArrayList<>();
        List<FluidPortId> fluidChanges = new ArrayList<>();

        var energy = PortPolicyFactory.create(
            energyRules,
            EnergyPortMode.DISABLED,
            idToCheck -> true,
            energyChanges::add
        );
        var otherEnergy = PortPolicyFactory.create(
            energyRules,
            EnergyPortMode.DISABLED,
            idToCheck -> false,
            otherEnergyChanges::add
        );
        var item = PortPolicyFactory.create(
            itemRules,
            ItemPortMode.DISABLED,
            idToCheck -> true,
            itemChanges::add
        );
        var fluid = PortPolicyFactory.create(
            fluidRules,
            FluidPortMode.DISABLED,
            idToCheck -> true,
            fluidChanges::add
        );

        assertNotNull(energy.configuration());
        assertNotNull(otherEnergy.configuration());
        assertNotNull(item.configuration());
        assertNotNull(fluid.configuration());
        assertNotSame(energy.policy(), otherEnergy.policy());
        assertNotSame(energy.configuration(), otherEnergy.configuration());
        assertNotSame(energy.policy(), item.policy());
        assertNotSame(item.policy(), fluid.policy());
        assertNotSame(energy.configuration(), item.configuration());
        assertNotSame(item.configuration(), fluid.configuration());

        assertTrue(energy.configuration()
            .changeMode(energyPort, EnergyPortMode.OUTPUT, energy.policy()));
        assertSame(ItemPortMode.INPUT, item.policy().getMode(itemPort));
        assertSame(FluidPortMode.INPUT, fluid.policy().getMode(fluidPort));
        assertSame(EnergyPortMode.INPUT, otherEnergy.policy().getMode(energyPort));

        item.configuration().restoreModes(Map.of(itemPort, ItemPortMode.DISABLED), item.policy());

        assertAll(
            () -> assertSame(EnergyPortMode.OUTPUT, energy.policy().getMode(energyPort)),
            () -> assertSame(EnergyPortMode.INPUT, otherEnergy.policy().getMode(energyPort)),
            () -> assertSame(ItemPortMode.DISABLED, item.policy().getMode(itemPort)),
            () -> assertSame(FluidPortMode.INPUT, fluid.policy().getMode(fluidPort)),
            () -> assertTrue(energy.policy().isAvailable(energyPort)),
            () -> assertFalse(otherEnergy.policy().isAvailable(energyPort)),
            () -> assertEquals(List.of(energyPort), energyChanges),
            () -> assertTrue(otherEnergyChanges.isEmpty()),
            () -> assertTrue(itemChanges.isEmpty()),
            () -> assertTrue(fluidChanges.isEmpty())
        );
    }
}
