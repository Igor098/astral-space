package ru.greatdragonx.astralspace.common.energy.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class EnergyPortRulesTest {
    private static final EnergyPortId BACK = new EnergyPortId("test.back");
    private static final EnergyPortId LEFT = new EnergyPortId("test.left");
    private static final EnergyPortId RIGHT = new EnergyPortId("test.right");
    private static final EnergyPortId UNKNOWN = new EnergyPortId("test.unknown");

    private static PortRule<EnergyPortId, EnergyPortMode> fixed(EnergyPortId id, EnergyPortMode mode) {
        return new PortRule<>(id, mode, Set.of(mode));
    }

    private static PortRule<EnergyPortId, EnergyPortMode> configurable(
        EnergyPortId id,
        EnergyPortMode defaultMode,
        EnergyPortMode... modes
    )
    {
        return new PortRule<>(id, defaultMode, Set.of(modes));
    }

    private static PortRules<EnergyPortId, EnergyPortMode> configurableRules() {
        return new PortRules<>(
            CONFIGURABLE, List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, DISABLED)
        )
        );
    }

    @Test
    void shouldAcceptFixedPortWithOneAllowedMode() {
        PortRule<EnergyPortId, EnergyPortMode> rule = fixed(BACK, OUTPUT);
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, List.of(rule));

        assertEquals(FIXED, rules.configurationType());
        assertEquals(List.of(rule), rules.rules());
    }

    @Test
    void shouldAcceptFixedPortsWithDifferentModes() {
        List<PortRule<EnergyPortId, EnergyPortMode>> source = List.of(
            fixed(BACK, OUTPUT),
            fixed(LEFT, INPUT),
            fixed(RIGHT, DISABLED)
        );
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, source);

        assertEquals(source, rules.rules());
        assertEquals(Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED), rules.defaultModes());
    }

    @Test
    void shouldAcceptConfigurablePortsWithDifferentAllowedModes() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();

        assertEquals(CONFIGURABLE, rules.configurationType());
        assertEquals(3, rules.rules().size());
        assertEquals(Set.of(INPUT, DISABLED), rules.allowedModes().get(LEFT));
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithAllThreeModes() {
        PortRule<EnergyPortId, EnergyPortMode> rule = configurable(BACK, INPUT, INPUT, OUTPUT, DISABLED);
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptEmptyFixedConfiguration() {
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<EnergyPortId, EnergyPortMode>(FIXED, List.of());

        assertAll(
            () -> assertEquals(FIXED, rules.configurationType()),
            () -> assertTrue(rules.rules().isEmpty()),
            () -> assertTrue(rules.portIds().isEmpty()),
            () -> assertTrue(rules.defaultModes().isEmpty()),
            () -> assertTrue(rules.allowedModes().isEmpty())
        );
    }

    @Test
    void shouldAcceptEmptyConfigurableConfiguration() {
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<EnergyPortId, EnergyPortMode>(CONFIGURABLE, List.of());

        assertAll(
            () -> assertEquals(CONFIGURABLE, rules.configurationType()),
            () -> assertTrue(rules.rules().isEmpty()),
            () -> assertTrue(rules.portIds().isEmpty()),
            () -> assertTrue(rules.defaultModes().isEmpty()),
            () -> assertTrue(rules.allowedModes().isEmpty())
        );
    }

    @Test
    void shouldRejectNullConfigurationType() {
        assertThrows(NullPointerException.class, () -> new PortRules<EnergyPortId, EnergyPortMode>(null, List.of()));
    }

    @Test
    void shouldRejectNullRules() {
        assertThrows(NullPointerException.class, () -> new PortRules<EnergyPortId, EnergyPortMode>(FIXED, null));
    }

    @Test
    void shouldRejectNullElementInRules() {
        List<PortRule<EnergyPortId, EnergyPortMode>> source = Arrays.asList(fixed(BACK, OUTPUT), null);

        assertThrows(NullPointerException.class, () -> new PortRules<>(FIXED, source));
    }

    @Test
    void shouldRejectRepeatedIdenticalRule() {
        PortRule<EnergyPortId, EnergyPortMode> rule = fixed(BACK, OUTPUT);

        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(rule, rule))
        );
    }

    @Test
    void shouldRejectDuplicatePortIdWithDifferentRules() {
        // Разные экземпляры идентификатора с одинаковым значением.
        PortRule<EnergyPortId, EnergyPortMode> first = fixed(BACK, OUTPUT);
        PortRule<EnergyPortId, EnergyPortMode> second = fixed(new EnergyPortId(BACK.value()), DISABLED);
        assertNotEquals(first, second);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(first, second))
        );

        assertTrue(error.getMessage().contains(BACK.value()));
    }

    @Test
    void shouldRejectDuplicatePortIdInConfigurableConfiguration() {
        PortRule<EnergyPortId, EnergyPortMode> first = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        PortRule<EnergyPortId, EnergyPortMode> second = configurable(BACK, INPUT, INPUT, DISABLED);

        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(CONFIGURABLE, List.of(first, second))
        );
    }

    @Test
    void shouldRejectFixedPortWithTwoAllowedModes() {
        PortRule<EnergyPortId, EnergyPortMode> rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(rule))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("FIXED")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 2"))
        );
    }

    @Test
    void shouldRejectFixedPortWithThreeAllowedModes() {
        PortRule<EnergyPortId, EnergyPortMode> rule = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED);

        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(rule))
        );
    }

    @Test
    void shouldRejectConfigurablePortWithOneAllowedMode() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(CONFIGURABLE, List.of(fixed(BACK, OUTPUT)))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("CONFIGURABLE")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 1"))
        );
    }

    @Test
    void shouldValidateEveryPortInFixedConfiguration() {
        List<PortRule<EnergyPortId, EnergyPortMode>> source = List.of(
            fixed(BACK, OUTPUT),
            configurable(LEFT, DISABLED, OUTPUT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldValidateEveryPortInConfigurableConfiguration() {
        List<PortRule<EnergyPortId, EnergyPortMode>> source = List.of(
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            fixed(LEFT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(CONFIGURABLE, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldDefensivelyCopySourceList() {
        PortRule<EnergyPortId, EnergyPortMode> back = fixed(BACK, OUTPUT);
        PortRule<EnergyPortId, EnergyPortMode> left = fixed(LEFT, INPUT);
        List<PortRule<EnergyPortId, EnergyPortMode>> source = new ArrayList<>(List.of(back, left));
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(FIXED, source);

        source.clear();
        source.add(fixed(RIGHT, DISABLED));

        assertAll(
            () -> assertEquals(List.of(back, left), rules.rules()),
            () -> assertEquals(List.of(BACK, LEFT), rules.portIds()),
            () -> assertEquals(Map.of(BACK, OUTPUT, LEFT, INPUT), rules.defaultModes()),
            () -> assertEquals(
                Map.of(BACK, Set.of(OUTPUT), LEFT, Set.of(INPUT)),
                rules.allowedModes()
            )
        );
    }

    @Test
    void shouldExposeUnmodifiableRulesList() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();
        List<PortRule<EnergyPortId, EnergyPortMode>> exposed = rules.rules();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, exposed::clear),
            () -> assertThrows(UnsupportedOperationException.class, () -> exposed.remove(0)),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> exposed.set(0, fixed(RIGHT, DISABLED))
            )
        );
        assertEquals(3, rules.rules().size());
    }

    @Test
    void shouldPreservePortOrderAndIncludeDisabledPorts() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();

        assertEquals(List.of(RIGHT, BACK, LEFT), rules.portIds());
    }

    @Test
    void shouldReturnUnmodifiablePortIds() {
        List<EnergyPortId> ids = configurableRules().portIds();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.add(UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.set(0, UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, ids::clear)
        );
    }

    @Test
    void shouldReturnDefaultModesForEveryPort() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();

        assertEquals(Map.of(RIGHT, DISABLED, BACK, OUTPUT, LEFT, INPUT), rules.defaultModes());
    }

    @Test
    void shouldReturnUnmodifiableDefaultModes() {
        Map<EnergyPortId, EnergyPortMode> modes = configurableRules().defaultModes();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.put(BACK, INPUT)),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.remove(LEFT)),
            () -> assertThrows(UnsupportedOperationException.class, modes::clear)
        );
    }

    @Test
    void shouldReturnAllowedModesForEveryPort() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();

        assertEquals(
            Map.of(
                RIGHT,
                Set.of(OUTPUT, DISABLED),
                BACK,
                Set.of(OUTPUT, DISABLED),
                LEFT,
                Set.of(INPUT, DISABLED)
            ), rules.allowedModes()
        );
    }

    @Test
    void shouldReturnDeeplyUnmodifiableAllowedModes() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();
        Map<EnergyPortId, Set<EnergyPortMode>> modes = rules.allowedModes();

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> modes.put(BACK, Set.of(INPUT))
            ),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.remove(LEFT)),
            () -> assertThrows(UnsupportedOperationException.class, modes::clear),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> modes.get(BACK).add(INPUT)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> modes.get(BACK).remove(OUTPUT)
            ),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.get(BACK).clear())
        );
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldProvideDefaultsForFixedPolicy() {
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(
            FIXED,
            List.of(fixed(BACK, OUTPUT), fixed(LEFT, INPUT), fixed(RIGHT, DISABLED))
        );
        AtomicBoolean available = new AtomicBoolean(true);
        PortPolicy<EnergyPortId, EnergyPortMode> policy = new FixedPortPolicy<>(
            rules.defaultModes(),
            DISABLED,
            ignored -> available.get()
        );

        assertAll(
            () -> assertTrue(policy.allowsExtract(BACK)),
            () -> assertTrue(policy.allowsInsert(LEFT)),
            () -> assertFalse(policy.allowsInsert(RIGHT)),
            () -> assertFalse(policy.allowsExtract(RIGHT)),
            () -> assertFalse(policy.allowsExtract(UNKNOWN)),
            () -> assertFalse(policy.canChangeMode(BACK, DISABLED))
        );
        available.set(false);
        assertFalse(policy.allowsExtract(BACK));
        assertEquals(OUTPUT, policy.getMode(BACK));
        assertEquals(OUTPUT, rules.defaultModes().get(BACK));
    }

    @Test
    void shouldProvideDefaultsAndAllowedModesForConfigurablePolicy() {
        PortRules<EnergyPortId, EnergyPortMode> rules = configurableRules();
        AtomicInteger changes = new AtomicInteger();
        PortConfiguration<EnergyPortId, EnergyPortMode> configuration = new PortConfiguration<>(
            rules.defaultModes(),
            DISABLED,
            ignored -> changes.incrementAndGet()
        );
        AtomicBoolean available = new AtomicBoolean(true);
        PortPolicy<EnergyPortId, EnergyPortMode> policy = new ConfigurablePortPolicy<>(
            rules.allowedModes(),
            DISABLED,
            configuration::getMode,
            ignored -> available.get()
        );

        assertAll(
            () -> assertEquals(0, changes.get()),
            () -> assertTrue(policy.allowsExtract(BACK)),
            () -> assertTrue(policy.allowsInsert(LEFT)),
            () -> assertFalse(policy.allowsExtract(RIGHT)),
            () -> assertFalse(policy.canChangeMode(BACK, INPUT)),
            () -> assertFalse(policy.canChangeMode(UNKNOWN, OUTPUT))
        );
        assertFalse(configuration.changeMode(BACK, INPUT, policy));
        assertEquals(0, changes.get());
        assertTrue(configuration.changeMode(RIGHT, OUTPUT, policy));
        assertTrue(configuration.changeMode(BACK, DISABLED, policy));
        assertEquals(2, changes.get());
        assertTrue(policy.allowsExtract(RIGHT));
        assertFalse(policy.allowsExtract(BACK));
        available.set(false);
        assertFalse(policy.allowsExtract(RIGHT));
        assertEquals(OUTPUT, policy.getMode(RIGHT));
        // Изменяемая конфигурация не меняет исходные декларативные правила.
        assertEquals(Map.of(RIGHT, DISABLED, BACK, OUTPUT, LEFT, INPUT), rules.defaultModes());
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(RIGHT));
    }

    @Test
    void shouldCompareRulesByConfigurationTypeAndOrderedValues() {
        PortRules<EnergyPortId, EnergyPortMode> first = configurableRules();
        PortRules<EnergyPortId, EnergyPortMode> same = configurableRules();
        List<PortRule<EnergyPortId, EnergyPortMode>> reordered = new ArrayList<>(first.rules());
        java.util.Collections.swap(reordered, 0, 1);

        assertAll(
            () -> assertEquals(first, same),
            () -> assertEquals(first.hashCode(), same.hashCode()),
            () -> assertNotEquals(first, new PortRules<>(CONFIGURABLE, reordered)),
            () -> assertNotEquals(
                new PortRules<EnergyPortId, EnergyPortMode>(FIXED, List.of()),
                new PortRules<EnergyPortId, EnergyPortMode>(CONFIGURABLE, List.of())
            )
        );
    }
}
