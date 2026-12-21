package ru.greatdragonx.astralspace.common.fluid.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicyFactory;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class FluidPortPolicyFactoryTest {
    private static final FluidPortId BACK = new FluidPortId("test.back");
    private static final FluidPortId LEFT = new FluidPortId("test.left");
    private static final FluidPortId RIGHT = new FluidPortId("test.right");
    private static final FluidPortId FRONT = new FluidPortId("test.front");
    private static final FluidPortId UNKNOWN = new FluidPortId("test.unknown");

    private static PortRules<FluidPortId, FluidPortMode> fixedRules() {
        return new PortRules<>(
            FIXED, List.of(
            new PortRule<>(BACK, OUTPUT, Set.of(OUTPUT)),
            new PortRule<>(LEFT, INPUT, Set.of(INPUT)),
            new PortRule<>(RIGHT, DISABLED, Set.of(DISABLED)),
            new PortRule<>(FRONT, SERVICE, Set.of(SERVICE))
        )
        );
    }

    private static PortRules<FluidPortId, FluidPortMode> configurableRules() {
        return new PortRules<>(
            CONFIGURABLE, List.of(
            new PortRule<>(BACK, OUTPUT, Set.of(OUTPUT, DISABLED)),
            new PortRule<>(LEFT, INPUT, Set.of(INPUT, SERVICE, DISABLED)),
            new PortRule<>(RIGHT, DISABLED, Set.of(INPUT, OUTPUT, DISABLED)),
            new PortRule<>(FRONT, SERVICE, Set.of(INPUT, SERVICE, DISABLED))
        )
        );
    }

    private static PortPolicyFactory.Result<FluidPortId, FluidPortMode> create(
        PortRules<FluidPortId, FluidPortMode> rules
    )
    {
        return PortPolicyFactory.create(
            rules, DISABLED, ignored -> true, ignored -> {
            }
        );
    }

    @Test
    void shouldRejectNullRules() {
        assertThrows(
            NullPointerException.class,
            () -> PortPolicyFactory.<FluidPortId, FluidPortMode>create(
                null, DISABLED, ignored -> true, ignored -> {
                }
            )
        );
    }

    @Test
    void shouldRejectNullAvailabilityForBothConfigurationTypes() {
        for (PortRules<FluidPortId, FluidPortMode> rules : List.of(fixedRules(), configurableRules())) {
            assertThrows(
                NullPointerException.class,
                () -> PortPolicyFactory.create(
                    rules, DISABLED, null, ignored -> {
                    }
                )
            );
        }
    }

    @Test
    void shouldRejectNullCallbackEvenForFixedRules() {
        for (PortRules<FluidPortId, FluidPortMode> rules : List.of(fixedRules(), configurableRules())) {
            assertThrows(
                NullPointerException.class,
                () -> PortPolicyFactory.create(rules, DISABLED, ignored -> true, null)
            );
        }
    }

    @Test
    void shouldRejectNullPolicyInResult() {
        PortConfiguration<FluidPortId, FluidPortMode> configuration = new PortConfiguration<>(
            configurableRules().defaultModes(), DISABLED, ignored -> {
        }
        );
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortPolicyFactory.Result<FluidPortId, FluidPortMode>(null, null)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortPolicyFactory.Result<FluidPortId, FluidPortMode>(null, configuration)
            )
        );
    }

    @Test
    void shouldCreateFixedPolicyWithoutMutableConfiguration() {
        var result = create(fixedRules());
        assertAll(
            () -> assertInstanceOf(FixedPortPolicy.class, result.policy()),
            () -> assertNull(result.configuration())
        );
    }

    @Test
    void shouldCreateConfigurablePolicyWithMutableConfiguration() {
        var result = create(configurableRules());
        assertAll(
            () -> assertInstanceOf(ConfigurablePortPolicy.class, result.policy()),
            () -> assertNotNull(result.configuration())
        );
    }

    @Test
    void shouldUseFixedDefaultModes() {
        var policy = create(fixedRules()).policy();
        assertAll(
            () -> assertEquals(OUTPUT, policy.getMode(BACK)),
            () -> assertEquals(INPUT, policy.getMode(LEFT)),
            () -> assertEquals(DISABLED, policy.getMode(RIGHT)),
            () -> assertEquals(SERVICE, policy.getMode(FRONT)),
            () -> assertTrue(policy.allowsExtract(BACK)),
            () -> assertFalse(policy.allowsInsert(BACK)),
            () -> assertTrue(policy.allowsInsert(LEFT)),
            () -> assertFalse(policy.allowsExtract(LEFT)),
            () -> assertFalse(policy.allowsInsert(RIGHT)),
            () -> assertFalse(policy.allowsExtract(RIGHT))
        );
    }

    @Test
    void shouldInitializeConfigurableModesFromRules() {
        var result = create(configurableRules());
        var configuration = result.configuration();
        assertNotNull(configuration);
        assertAll(
            () -> assertEquals(
                Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED, FRONT, SERVICE),
                configuration.snapshot()
            ),
            () -> assertEquals(OUTPUT, result.policy().getMode(BACK)),
            () -> assertEquals(INPUT, result.policy().getMode(LEFT)),
            () -> assertEquals(DISABLED, result.policy().getMode(RIGHT)),
            () -> assertEquals(SERVICE, result.policy().getMode(FRONT)),
            () -> assertTrue(result.policy().allowsExtract(BACK)),
            () -> assertTrue(result.policy().allowsInsert(LEFT)),
            () -> assertFalse(result.policy().allowsExtract(RIGHT)),
            () -> assertFalse(result.policy().allowsInsert(RIGHT))
        );
    }

    @Test
    void shouldRespectAllowedModesForEachConfigurablePort() {
        var policy = create(configurableRules()).policy();
        for (PortRule<FluidPortId, FluidPortMode> rule : configurableRules().rules()) {
            for (FluidPortMode mode : FluidPortMode.values()) {
                assertEquals(
                    rule.allowedModes().contains(mode),
                    policy.canChangeMode(rule.portId(), mode)
                );
            }
        }
    }

    @Test
    void shouldObserveChangesToReturnedConfiguration() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            configurableRules(),
            DISABLED,
            ignored -> true,
            notifications::add
        );
        var configuration = result.configuration();
        assertNotNull(configuration);
        var policy = result.policy();
        assertTrue(configuration.changeMode(BACK, DISABLED, policy));
        assertEquals(DISABLED, policy.getMode(BACK));
        assertFalse(policy.allowsExtract(BACK));
        assertEquals(List.of(BACK), notifications);
        assertTrue(configuration.changeMode(BACK, OUTPUT, policy));
        assertEquals(OUTPUT, policy.getMode(BACK));
        assertTrue(policy.allowsExtract(BACK));
        assertEquals(List.of(BACK, BACK), notifications);
    }

    @Test
    void shouldAllowOnlyExtractionForAvailableServicePort() {
        for (PortRules<FluidPortId, FluidPortMode> rules : List.of(fixedRules(), configurableRules())) {
            var policy = create(rules).policy();
            assertAll(
                () -> assertEquals(SERVICE, policy.getMode(FRONT)),
                () -> assertTrue(policy.isAvailable(FRONT)),
                () -> assertFalse(policy.allowsInsert(FRONT)),
                () -> assertTrue(policy.allowsExtract(FRONT))
            );
        }
    }

    @Test
    void shouldSwitchFromInsertionToServiceExtraction() {
        var result = create(configurableRules());
        var configuration = result.configuration();
        assertNotNull(configuration);
        var policy = result.policy();
        assertTrue(policy.allowsInsert(LEFT));
        assertFalse(policy.allowsExtract(LEFT));
        assertTrue(configuration.changeMode(LEFT, SERVICE, policy));
        assertAll(
            () -> assertEquals(SERVICE, configuration.getMode(LEFT)),
            () -> assertEquals(SERVICE, policy.getMode(LEFT)),
            () -> assertFalse(policy.allowsInsert(LEFT)),
            () -> assertTrue(policy.allowsExtract(LEFT))
        );
    }

    @Test
    void shouldNotifyAfterNewModeBecomesVisibleToPolicy() {
        List<FluidPortId> notifications = new ArrayList<>();
        AtomicReference<PortPolicy<FluidPortId, FluidPortMode>> policyRef = new AtomicReference<>();
        var result = PortPolicyFactory.create(
            configurableRules(), DISABLED, ignored -> true, portId -> {
                assertEquals(LEFT, portId);
                assertEquals(SERVICE, policyRef.get().getMode(portId));
                assertFalse(policyRef.get().allowsInsert(portId));
                assertTrue(policyRef.get().allowsExtract(portId));
                notifications.add(portId);
            }
        );
        policyRef.set(result.policy());
        var configuration = result.configuration();
        assertNotNull(configuration);
        assertTrue(configuration.changeMode(LEFT, SERVICE, result.policy()));
        assertEquals(List.of(LEFT), notifications);
    }

    @Test
    void shouldNotNotifyForRejectedOrUnchangedModes() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            configurableRules(),
            DISABLED,
            ignored -> true,
            notifications::add
        );
        var configuration = result.configuration();
        assertNotNull(configuration);
        var policy = result.policy();
        assertFalse(configuration.changeMode(BACK, SERVICE, policy));
        assertFalse(configuration.changeMode(BACK, OUTPUT, policy));
        assertFalse(configuration.changeMode(UNKNOWN, OUTPUT, policy));
        assertTrue(notifications.isEmpty());
        assertEquals(configurableRules().defaultModes(), configuration.snapshot());
    }

    @Test
    void shouldObserveSilentRestorationThroughReturnedConfiguration() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            configurableRules(),
            DISABLED,
            ignored -> true,
            notifications::add
        );
        var configuration = result.configuration();
        assertNotNull(configuration);
        configuration.restoreModes(
            Map.of(
                BACK,
                DISABLED,
                LEFT,
                SERVICE,
                RIGHT,
                SERVICE,
                UNKNOWN,
                OUTPUT
            ),
            result.policy()
        );
        assertAll(
            () -> assertEquals(
                Map.of(BACK, DISABLED, LEFT, SERVICE, RIGHT, DISABLED, FRONT, SERVICE),
                configuration.snapshot()
            ),
            () -> assertEquals(DISABLED, result.policy().getMode(BACK)),
            () -> assertFalse(result.policy().allowsExtract(BACK)),
            () -> assertEquals(SERVICE, result.policy().getMode(LEFT)),
            () -> assertTrue(result.policy().allowsExtract(LEFT)),
            () -> assertFalse(result.policy().allowsInsert(LEFT)),
            () -> assertEquals(DISABLED, result.policy().getMode(RIGHT)),
            () -> assertTrue(notifications.isEmpty())
        );
    }

    @Test
    void shouldObserveLiveAvailabilityForFixedPolicy() {
        assertLiveAvailability(fixedRules());
    }

    @Test
    void shouldObserveLiveAvailabilityForConfigurablePolicy() {
        assertLiveAvailability(configurableRules());
    }

    private static void assertLiveAvailability(PortRules<FluidPortId, FluidPortMode> rules) {
        AtomicBoolean available = new AtomicBoolean(false);
        var policy = PortPolicyFactory.create(
            rules,
            DISABLED,
            id -> available.get() && id.equals(FRONT),
            ignored -> {
            }
        ).policy();
        assertEquals(SERVICE, policy.getMode(FRONT));
        assertFalse(policy.isAvailable(FRONT));
        assertFalse(policy.allowsExtract(FRONT));
        available.set(true);
        assertTrue(policy.isAvailable(FRONT));
        assertTrue(policy.allowsExtract(FRONT));
        assertFalse(policy.isAvailable(LEFT));
        assertFalse(policy.allowsInsert(LEFT));
        available.set(false);
        assertFalse(policy.allowsExtract(FRONT));
        assertEquals(SERVICE, policy.getMode(FRONT));
    }

    @Test
    void shouldAllowConfiguredModeChangesWhilePortUnavailable() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            configurableRules(),
            DISABLED,
            ignored -> false,
            notifications::add
        );
        var configuration = result.configuration();
        assertNotNull(configuration);
        assertTrue(configuration.changeMode(LEFT, SERVICE, result.policy()));
        assertEquals(SERVICE, result.policy().getMode(LEFT));
        assertFalse(result.policy().isAvailable(LEFT));
        assertFalse(result.policy().allowsExtract(LEFT));
        assertEquals(List.of(LEFT), notifications);
    }

    @Test
    void shouldRejectUnknownPortsWithoutConsultingAvailabilityOrCallback() {
        for (PortRules<FluidPortId, FluidPortMode> rules : List.of(fixedRules(), configurableRules())) {
            var policy = PortPolicyFactory.create(
                rules, DISABLED, id -> {
                    fail("Unknown port must not reach availability predicate");
                    return true;
                }, id -> fail("Unknown port must not trigger callback")
            ).policy();
            assertAll(
                () -> assertEquals(DISABLED, policy.getMode(UNKNOWN)),
                () -> assertFalse(policy.isAvailable(UNKNOWN)),
                () -> assertFalse(policy.allowsExtract(UNKNOWN)),
                () -> assertFalse(policy.allowsInsert(UNKNOWN)),
                () -> assertFalse(policy.canChangeMode(UNKNOWN, SERVICE))
            );
        }
    }

    @Test
    void shouldNotInvokeAvailabilityOrCallbackDuringFixedCreation() {
        assertNoCallbacksDuringCreation(fixedRules());
    }

    @Test
    void shouldNotInvokeAvailabilityOrCallbackDuringConfigurableCreation() {
        assertNoCallbacksDuringCreation(configurableRules());
    }

    private static void assertNoCallbacksDuringCreation(PortRules<FluidPortId, FluidPortMode> rules) {
        AtomicInteger availabilityCalls = new AtomicInteger();
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            rules, DISABLED, id -> {
                availabilityCalls.incrementAndGet();
                return true;
            }, notifications::add
        );
        assertNotNull(result.policy());
        assertEquals(0, availabilityCalls.get());
        assertTrue(notifications.isEmpty());
    }

    @Test
    void shouldSupportEmptyFixedRules() {
        var result = create(new PortRules<FluidPortId, FluidPortMode>(FIXED, List.of()));
        assertInstanceOf(FixedPortPolicy.class, result.policy());
        assertNull(result.configuration());
        assertEquals(DISABLED, result.policy().getMode(BACK));
        assertFalse(result.policy().isAvailable(BACK));
        assertFalse(result.policy().allowsExtract(BACK));
    }

    @Test
    void shouldSupportEmptyConfigurableRules() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            new PortRules<FluidPortId, FluidPortMode>(CONFIGURABLE, List.of()),
            DISABLED,
            ignored -> true,
            notifications::add
        );
        assertInstanceOf(ConfigurablePortPolicy.class, result.policy());
        var configuration = result.configuration();
        assertNotNull(configuration);
        assertTrue(configuration.snapshot().isEmpty());
        assertFalse(configuration.changeMode(BACK, OUTPUT, result.policy()));
        assertEquals(DISABLED, result.policy().getMode(BACK));
        assertFalse(result.policy().isAvailable(BACK));
        assertTrue(configuration.snapshot().isEmpty());
        assertTrue(notifications.isEmpty());
    }

    @Test
    void shouldCreateIndependentConfigurableComponentsForEachCall() {
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();
        List<FluidPortId> firstNotifications = new ArrayList<>();
        List<FluidPortId> secondNotifications = new ArrayList<>();
        AtomicBoolean firstAvailable = new AtomicBoolean(true);
        var first = PortPolicyFactory.create(
            rules,
            DISABLED,
            ignored -> firstAvailable.get(),
            firstNotifications::add
        );
        var second = PortPolicyFactory.create(rules, DISABLED, ignored -> true, secondNotifications::add);
        var firstConfiguration = first.configuration();
        var secondConfiguration = second.configuration();
        assertNotNull(firstConfiguration);
        assertNotNull(secondConfiguration);
        assertNotSame(first.policy(), second.policy());
        assertNotSame(firstConfiguration, secondConfiguration);
        assertTrue(firstConfiguration.changeMode(BACK, DISABLED, first.policy()));
        assertEquals(DISABLED, first.policy().getMode(BACK));
        assertEquals(OUTPUT, second.policy().getMode(BACK));
        assertEquals(List.of(BACK), firstNotifications);
        assertTrue(secondNotifications.isEmpty());
        firstAvailable.set(false);
        assertFalse(first.policy().allowsInsert(LEFT));
        assertTrue(second.policy().allowsInsert(LEFT));
        assertTrue(secondConfiguration.changeMode(LEFT, SERVICE, second.policy()));
        assertEquals(List.of(BACK), firstNotifications);
        assertEquals(List.of(LEFT), secondNotifications);
        assertEquals(INPUT, first.policy().getMode(LEFT));
        assertEquals(SERVICE, second.policy().getMode(LEFT));
    }

    @Test
    void shouldCreateIndependentFixedPoliciesForEachCall() {
        PortRules<FluidPortId, FluidPortMode> rules = fixedRules();
        var first = PortPolicyFactory.create(
            rules, DISABLED, ignored -> false, ignored -> {
            }
        );
        var second = PortPolicyFactory.create(
            rules, DISABLED, ignored -> true, ignored -> {
            }
        );
        assertNotSame(first.policy(), second.policy());
        assertNull(first.configuration());
        assertNull(second.configuration());
        assertFalse(first.policy().allowsExtract(BACK));
        assertTrue(second.policy().allowsExtract(BACK));
    }

    @Test
    void shouldKeepOriginalRulesUnchangedAfterConfigurationChanges() {
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();
        var result = create(rules);
        var configuration = result.configuration();
        assertNotNull(configuration);
        assertTrue(configuration.changeMode(LEFT, SERVICE, result.policy()));
        configuration.restoreModes(Map.of(BACK, DISABLED), result.policy());
        assertAll(
            () -> assertEquals(configurableRules(), rules),
            () -> assertEquals(
                Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED, FRONT, SERVICE),
                rules.defaultModes()
            ),
            () -> assertEquals(
                Map.of(
                    BACK,
                    Set.of(OUTPUT, DISABLED),
                    LEFT,
                    Set.of(INPUT, SERVICE, DISABLED),
                    RIGHT,
                    Set.of(INPUT, OUTPUT, DISABLED),
                    FRONT,
                    Set.of(INPUT, SERVICE, DISABLED)
                ), rules.allowedModes()
            )
        );
    }

    @Test
    void shouldForwardChangedPortIdsInOrderToProvidedConsumer() {
        List<FluidPortId> notifications = new ArrayList<>();
        var result = PortPolicyFactory.create(
            configurableRules(),
            DISABLED,
            ignored -> true,
            notifications::add
        );
        var configuration = result.configuration();
        assertNotNull(configuration);
        var policy = result.policy();
        assertTrue(configuration.changeMode(RIGHT, OUTPUT, policy));
        assertTrue(configuration.changeMode(BACK, DISABLED, policy));
        assertFalse(configuration.changeMode(LEFT, OUTPUT, policy));
        assertFalse(configuration.changeMode(RIGHT, OUTPUT, policy));
        assertTrue(configuration.changeMode(LEFT, SERVICE, policy));
        assertTrue(configuration.changeMode(RIGHT, INPUT, policy));
        assertEquals(List.of(RIGHT, BACK, LEFT, RIGHT), notifications);
        assertEquals(
            Map.of(BACK, DISABLED, LEFT, SERVICE, RIGHT, INPUT, FRONT, SERVICE),
            configuration.snapshot()
        );
    }

    @Test
    void shouldAcceptConfigurableRulesWithoutDisabledMode() {
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(
            CONFIGURABLE,
            List.of(new PortRule<>(LEFT, INPUT, Set.of(INPUT, SERVICE)))
        );
        var result = create(rules);
        var configuration = result.configuration();
        assertNotNull(configuration);
        var policy = result.policy();
        assertAll(
            () -> assertEquals(INPUT, policy.getMode(LEFT)),
            () -> assertTrue(policy.canChangeMode(LEFT, SERVICE)),
            () -> assertFalse(policy.canChangeMode(LEFT, DISABLED))
        );
        assertTrue(configuration.changeMode(LEFT, SERVICE, policy));
        assertFalse(configuration.changeMode(LEFT, DISABLED, policy));
        assertEquals(SERVICE, policy.getMode(LEFT));
    }
}
