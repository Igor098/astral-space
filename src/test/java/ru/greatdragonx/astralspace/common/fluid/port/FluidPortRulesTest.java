package ru.greatdragonx.astralspace.common.fluid.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class FluidPortRulesTest {
    private static final FluidPortId BACK = new FluidPortId("test.back");
    private static final FluidPortId LEFT = new FluidPortId("test.left");
    private static final FluidPortId RIGHT = new FluidPortId("test.right");
    private static final FluidPortId UNKNOWN = new FluidPortId("test.unknown");

    private static PortRule<FluidPortId, FluidPortMode> fixed(FluidPortId id, FluidPortMode mode) {
        return new PortRule<>(id, mode, Set.of(mode));
    }

    private static PortRule<FluidPortId, FluidPortMode> configurable(
        FluidPortId id,
        FluidPortMode defaultMode,
        FluidPortMode... modes
    )
    {
        return new PortRule<>(id, defaultMode, Set.of(modes));
    }

    private static PortRules<FluidPortId, FluidPortMode> configurableRules() {
        return new PortRules<>(
            CONFIGURABLE, List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        )
        );
    }

    @Test
    void shouldAcceptFixedPortWithOneAllowedMode() {
        PortRule<FluidPortId, FluidPortMode> rule = fixed(BACK, OUTPUT);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(FIXED, List.of(rule));

        assertEquals(FIXED, rules.configurationType());
        assertEquals(List.of(rule), rules.rules());
    }

    @Test
    void shouldAcceptFixedPortsWithDifferentModes() {
        List<PortRule<FluidPortId, FluidPortMode>> source = List.of(
            fixed(BACK, OUTPUT),
            fixed(LEFT, INPUT),
            fixed(RIGHT, DISABLED)
        );
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(FIXED, source);

        assertEquals(source, rules.rules());
        assertEquals(Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED), rules.defaultModes());
    }

    @Test
    void shouldAcceptFixedPortWithServiceMode() {
        PortRule<FluidPortId, FluidPortMode> rule = fixed(BACK, SERVICE);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(FIXED, List.of(rule));

        assertAll(
            () -> assertEquals(List.of(rule), rules.rules()),
            () -> assertEquals(Map.of(BACK, SERVICE), rules.defaultModes()),
            () -> assertEquals(Map.of(BACK, Set.of(SERVICE)), rules.allowedModes())
        );
    }

    @Test
    void shouldAcceptConfigurablePortWithTwoAllowedModes() {
        PortRule<FluidPortId, FluidPortMode> rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithThreeAllowedModes() {
        PortRule<FluidPortId, FluidPortMode> rule = configurable(BACK, INPUT, INPUT, SERVICE, DISABLED);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithAllFourModes() {
        PortRule<FluidPortId, FluidPortMode> rule = configurable(BACK, SERVICE, INPUT, OUTPUT, DISABLED, SERVICE);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, OUTPUT, DISABLED, SERVICE), rules.allowedModes().get(BACK));
        assertEquals(SERVICE, rules.defaultModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortsWithDifferentAllowedModes() {
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();

        assertEquals(CONFIGURABLE, rules.configurationType());
        assertEquals(3, rules.rules().size());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(LEFT));
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptEmptyFixedConfiguration() {
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<FluidPortId, FluidPortMode>(FIXED, List.of());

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
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<FluidPortId, FluidPortMode>(CONFIGURABLE, List.of());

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
        PortRule<FluidPortId, FluidPortMode> rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);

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
    void shouldRejectFixedPortWithThreeOrFourAllowedModes() {
        PortRule<FluidPortId, FluidPortMode> three = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED);
        PortRule<FluidPortId, FluidPortMode> four = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED, SERVICE);

        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new PortRules<>(FIXED, List.of(three))
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new PortRules<>(FIXED, List.of(four))
            )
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
        List<PortRule<FluidPortId, FluidPortMode>> source = List.of(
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
        List<PortRule<FluidPortId, FluidPortMode>> source = List.of(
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
    void shouldAcceptConfigurablePortsWithoutDisabledMode() {
        PortRule<FluidPortId, FluidPortMode> rule = configurable(LEFT, INPUT, INPUT, SERVICE);
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Map.of(LEFT, Set.of(INPUT, SERVICE)), rules.allowedModes());
    }

    @Test
    void shouldRejectNullConfigurationType() {
        assertThrows(NullPointerException.class, () -> new PortRules<FluidPortId, FluidPortMode>(null, List.of()));
    }

    @Test
    void shouldRejectNullRules() {
        assertThrows(NullPointerException.class, () -> new PortRules<FluidPortId, FluidPortMode>(FIXED, null));
    }

    @Test
    void shouldRejectNullElementInRules() {
        List<PortRule<FluidPortId, FluidPortMode>> source = Arrays.asList(fixed(BACK, OUTPUT), null);

        assertThrows(NullPointerException.class, () -> new PortRules<>(FIXED, source));
    }

    @Test
    void shouldRejectRepeatedIdenticalRule() {
        PortRule<FluidPortId, FluidPortMode> rule = fixed(BACK, OUTPUT);

        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(rule, rule))
        );
    }

    @Test
    void shouldRejectDuplicatePortIdWithDifferentRules() {
        // Разные экземпляры идентификатора с одинаковым значением.
        PortRule<FluidPortId, FluidPortMode> first = fixed(BACK, OUTPUT);
        PortRule<FluidPortId, FluidPortMode> second = fixed(new FluidPortId(BACK.value()), SERVICE);
        assertNotEquals(first, second);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(FIXED, List.of(first, second))
        );

        assertTrue(error.getMessage().contains(BACK.value()));
    }

    @Test
    void shouldRejectDuplicatePortIdInConfigurableConfiguration() {
        PortRule<FluidPortId, FluidPortMode> first = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        PortRule<FluidPortId, FluidPortMode> second = configurable(new FluidPortId(BACK.value()), INPUT, INPUT, SERVICE);

        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRules<>(CONFIGURABLE, List.of(first, second))
        );
    }

    @Test
    void shouldDefensivelyCopySourceList() {
        PortRule<FluidPortId, FluidPortMode> back = fixed(BACK, OUTPUT);
        PortRule<FluidPortId, FluidPortMode> left = fixed(LEFT, INPUT);
        List<PortRule<FluidPortId, FluidPortMode>> source = new ArrayList<>(List.of(back, left));
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(FIXED, source);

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
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();
        List<PortRule<FluidPortId, FluidPortMode>> exposed = rules.rules();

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
        List<PortRule<FluidPortId, FluidPortMode>> source = List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        );
        PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(CONFIGURABLE, source);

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
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();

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
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();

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
        PortRules<FluidPortId, FluidPortMode> rules = configurableRules();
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
        PortRules<FluidPortId, FluidPortMode> first = configurableRules();
        PortRules<FluidPortId, FluidPortMode> same = configurableRules();
        List<PortRule<FluidPortId, FluidPortMode>> reordered = new ArrayList<>(first.rules());
        Collections.swap(reordered, 0, 1);
        List<PortRule<FluidPortId, FluidPortMode>> changed = new ArrayList<>(first.rules());
        changed.set(0, configurable(RIGHT, OUTPUT, OUTPUT, DISABLED));

        assertAll(
            () -> assertEquals(first, same),
            () -> assertEquals(first.hashCode(), same.hashCode()),
            () -> assertNotEquals(first, new PortRules<>(CONFIGURABLE, reordered)),
            () -> assertNotEquals(first, new PortRules<>(CONFIGURABLE, changed)),
            () -> assertNotEquals(
                new PortRules<FluidPortId, FluidPortMode>(FIXED, List.of()),
                new PortRules<FluidPortId, FluidPortMode>(CONFIGURABLE, List.of())
            )
        );
    }
}
