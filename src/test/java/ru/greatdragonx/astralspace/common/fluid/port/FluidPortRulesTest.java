package ru.greatdragonx.astralspace.common.fluid.port;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortRules.ConfigurationType.FIXED;

class FluidPortRulesTest {
    private static final FluidPortId BACK = new FluidPortId("test.back");
    private static final FluidPortId LEFT = new FluidPortId("test.left");
    private static final FluidPortId RIGHT = new FluidPortId("test.right");
    private static final FluidPortId UNKNOWN = new FluidPortId("test.unknown");

    private static FluidPortRule fixed(FluidPortId id, FluidPortMode mode) {
        return new FluidPortRule(id, mode, Set.of(mode));
    }

    private static FluidPortRule configurable(
        FluidPortId id,
        FluidPortMode defaultMode,
        FluidPortMode... modes
    )
    {
        return new FluidPortRule(id, defaultMode, Set.of(modes));
    }

    private static FluidPortRules configurableRules() {
        return new FluidPortRules(
            CONFIGURABLE, List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        )
        );
    }

    @Test
    void shouldAcceptFixedPortWithOneAllowedMode() {
        FluidPortRule rule = fixed(BACK, OUTPUT);
        FluidPortRules rules = new FluidPortRules(FIXED, List.of(rule));

        assertEquals(FIXED, rules.configurationType());
        assertEquals(List.of(rule), rules.rules());
    }

    @Test
    void shouldAcceptFixedPortsWithDifferentModes() {
        List<FluidPortRule> source = List.of(
            fixed(BACK, OUTPUT),
            fixed(LEFT, INPUT),
            fixed(RIGHT, DISABLED)
        );
        FluidPortRules rules = new FluidPortRules(FIXED, source);

        assertEquals(source, rules.rules());
        assertEquals(Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED), rules.defaultModes());
    }

    @Test
    void shouldAcceptFixedPortWithServiceMode() {
        FluidPortRule rule = fixed(BACK, SERVICE);
        FluidPortRules rules = new FluidPortRules(FIXED, List.of(rule));

        assertAll(
            () -> assertEquals(List.of(rule), rules.rules()),
            () -> assertEquals(Map.of(BACK, SERVICE), rules.defaultModes()),
            () -> assertEquals(Map.of(BACK, Set.of(SERVICE)), rules.allowedModes())
        );
    }

    @Test
    void shouldAcceptConfigurablePortWithTwoAllowedModes() {
        FluidPortRule rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithThreeAllowedModes() {
        FluidPortRule rule = configurable(BACK, INPUT, INPUT, SERVICE, DISABLED);
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithAllFourModes() {
        FluidPortRule rule = configurable(BACK, SERVICE, INPUT, OUTPUT, DISABLED, SERVICE);
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, OUTPUT, DISABLED, SERVICE), rules.allowedModes().get(BACK));
        assertEquals(SERVICE, rules.defaultModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortsWithDifferentAllowedModes() {
        FluidPortRules rules = configurableRules();

        assertEquals(CONFIGURABLE, rules.configurationType());
        assertEquals(3, rules.rules().size());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(LEFT));
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptEmptyFixedConfiguration() {
        FluidPortRules rules = new FluidPortRules(FIXED, List.of());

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
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, List.of());

        assertAll(
            () -> assertEquals(CONFIGURABLE, rules.configurationType()),
            () -> assertTrue(rules.rules().isEmpty()),
            () -> assertTrue(rules.portIds().isEmpty()),
            () -> assertTrue(rules.defaultModes().isEmpty()),
            () -> assertTrue(rules.allowedModes().isEmpty())
        );
    }

    @Test
    void shouldRejectFixedPortWithTwoAllowedModes() {
        FluidPortRule rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(FIXED, List.of(rule))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("FIXED")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 2"))
        );
    }

    @Test
    void shouldRejectFixedPortWithThreeOrFourAllowedModes() {
        FluidPortRule three = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED);
        FluidPortRule four = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED, SERVICE);

        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new FluidPortRules(FIXED, List.of(three))
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new FluidPortRules(FIXED, List.of(four))
            )
        );
    }

    @Test
    void shouldRejectConfigurablePortWithOneAllowedMode() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(CONFIGURABLE, List.of(fixed(BACK, OUTPUT)))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("CONFIGURABLE")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 1"))
        );
    }

    @Test
    void shouldValidateEveryPortInFixedConfiguration() {
        List<FluidPortRule> source = List.of(
            fixed(BACK, OUTPUT),
            configurable(LEFT, DISABLED, OUTPUT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(FIXED, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldValidateEveryPortInConfigurableConfiguration() {
        List<FluidPortRule> source = List.of(
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            fixed(LEFT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(CONFIGURABLE, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldAcceptConfigurablePortsWithoutDisabledMode() {
        FluidPortRule rule = configurable(LEFT, INPUT, INPUT, SERVICE);
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Map.of(LEFT, Set.of(INPUT, SERVICE)), rules.allowedModes());
    }

    @Test
    void shouldRejectNullConfigurationType() {
        assertThrows(NullPointerException.class, () -> new FluidPortRules(null, List.of()));
    }

    @Test
    void shouldRejectNullRules() {
        assertThrows(NullPointerException.class, () -> new FluidPortRules(FIXED, null));
    }

    @Test
    void shouldRejectNullElementInRules() {
        List<FluidPortRule> source = Arrays.asList(fixed(BACK, OUTPUT), null);

        assertThrows(NullPointerException.class, () -> new FluidPortRules(FIXED, source));
    }

    @Test
    void shouldRejectRepeatedIdenticalRule() {
        FluidPortRule rule = fixed(BACK, OUTPUT);

        assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(FIXED, List.of(rule, rule))
        );
    }

    @Test
    void shouldRejectDuplicatePortIdWithDifferentRules() {
        // Разные экземпляры идентификатора с одинаковым значением.
        FluidPortRule first = fixed(BACK, OUTPUT);
        FluidPortRule second = fixed(new FluidPortId(BACK.value()), SERVICE);
        assertNotEquals(first, second);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(FIXED, List.of(first, second))
        );

        assertTrue(error.getMessage().contains(BACK.value()));
    }

    @Test
    void shouldRejectDuplicatePortIdInConfigurableConfiguration() {
        FluidPortRule first = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        FluidPortRule second = configurable(new FluidPortId(BACK.value()), INPUT, INPUT, SERVICE);

        assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRules(CONFIGURABLE, List.of(first, second))
        );
    }

    @Test
    void shouldDefensivelyCopySourceList() {
        FluidPortRule back = fixed(BACK, OUTPUT);
        FluidPortRule left = fixed(LEFT, INPUT);
        List<FluidPortRule> source = new ArrayList<>(List.of(back, left));
        FluidPortRules rules = new FluidPortRules(FIXED, source);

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
        FluidPortRules rules = configurableRules();
        List<FluidPortRule> exposed = rules.rules();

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
        List<FluidPortRule> source = List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        );
        FluidPortRules rules = new FluidPortRules(CONFIGURABLE, source);

        assertEquals(source, rules.rules());
        assertEquals(List.of(RIGHT, BACK, LEFT), rules.portIds());
    }

    @Test
    void shouldReturnUnmodifiablePortIds() {
        List<FluidPortId> ids = configurableRules().portIds();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.add(UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.set(0, UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, ids::clear)
        );
    }

    @Test
    void shouldReturnDefaultModesForEveryPort() {
        FluidPortRules rules = configurableRules();

        assertEquals(Map.of(RIGHT, DISABLED, BACK, OUTPUT, LEFT, INPUT), rules.defaultModes());
    }

    @Test
    void shouldReturnUnmodifiableDefaultModes() {
        Map<FluidPortId, FluidPortMode> modes = configurableRules().defaultModes();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.put(BACK, INPUT)),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.remove(LEFT)),
            () -> assertThrows(UnsupportedOperationException.class, modes::clear)
        );
    }

    @Test
    void shouldReturnAllowedModesForEveryPort() {
        FluidPortRules rules = configurableRules();

        assertEquals(
            Map.of(
                RIGHT,
                Set.of(OUTPUT, DISABLED),
                BACK,
                Set.of(OUTPUT, DISABLED),
                LEFT,
                Set.of(INPUT, SERVICE, DISABLED)
            ), rules.allowedModes()
        );
    }

    @Test
    void shouldReturnDeeplyUnmodifiableAllowedModes() {
        FluidPortRules rules = configurableRules();
        Map<FluidPortId, Set<FluidPortMode>> modes = rules.allowedModes();

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> modes.put(BACK, Set.of(INPUT))
            ),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.remove(LEFT)),
            () -> assertThrows(UnsupportedOperationException.class, modes::clear),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> modes.get(BACK).add(SERVICE)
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
    void shouldCompareRulesByConfigurationTypeAndOrderedValues() {
        FluidPortRules first = configurableRules();
        FluidPortRules same = configurableRules();
        List<FluidPortRule> reordered = new ArrayList<>(first.rules());
        Collections.swap(reordered, 0, 1);
        List<FluidPortRule> changed = new ArrayList<>(first.rules());
        changed.set(0, configurable(RIGHT, OUTPUT, OUTPUT, DISABLED));

        assertAll(
            () -> assertEquals(first, same),
            () -> assertEquals(first.hashCode(), same.hashCode()),
            () -> assertNotEquals(first, new FluidPortRules(CONFIGURABLE, reordered)),
            () -> assertNotEquals(first, new FluidPortRules(CONFIGURABLE, changed)),
            () -> assertNotEquals(
                new FluidPortRules(FIXED, List.of()),
                new FluidPortRules(CONFIGURABLE, List.of())
            )
        );
    }
}
