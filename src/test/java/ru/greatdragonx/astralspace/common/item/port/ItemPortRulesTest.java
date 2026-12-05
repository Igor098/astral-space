package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortRules.ConfigurationType.FIXED;

class ItemPortRulesTest {
    private static final ItemPortId BACK = new ItemPortId("test.back");
    private static final ItemPortId LEFT = new ItemPortId("test.left");
    private static final ItemPortId RIGHT = new ItemPortId("test.right");
    private static final ItemPortId UNKNOWN = new ItemPortId("test.unknown");

    private static ItemPortRule fixed(ItemPortId id, ItemPortMode mode) {
        return new ItemPortRule(id, mode, Set.of(mode));
    }

    private static ItemPortRule configurable(
        ItemPortId id,
        ItemPortMode defaultMode,
        ItemPortMode... modes
    )
    {
        return new ItemPortRule(id, defaultMode, Set.of(modes));
    }

    private static ItemPortRules configurableRules() {
        return new ItemPortRules(
            CONFIGURABLE, List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        )
        );
    }

    @Test
    void shouldAcceptFixedPortWithOneAllowedMode() {
        ItemPortRule rule = fixed(BACK, OUTPUT);
        ItemPortRules rules = new ItemPortRules(FIXED, List.of(rule));

        assertEquals(FIXED, rules.configurationType());
        assertEquals(List.of(rule), rules.rules());
    }

    @Test
    void shouldAcceptFixedPortsWithDifferentModes() {
        List<ItemPortRule> source = List.of(
            fixed(BACK, OUTPUT),
            fixed(LEFT, INPUT),
            fixed(RIGHT, DISABLED)
        );
        ItemPortRules rules = new ItemPortRules(FIXED, source);

        assertEquals(source, rules.rules());
        assertEquals(Map.of(BACK, OUTPUT, LEFT, INPUT, RIGHT, DISABLED), rules.defaultModes());
    }

    @Test
    void shouldAcceptFixedPortWithServiceMode() {
        ItemPortRule rule = fixed(BACK, SERVICE);
        ItemPortRules rules = new ItemPortRules(FIXED, List.of(rule));

        assertAll(
            () -> assertEquals(List.of(rule), rules.rules()),
            () -> assertEquals(Map.of(BACK, SERVICE), rules.defaultModes()),
            () -> assertEquals(Map.of(BACK, Set.of(SERVICE)), rules.allowedModes())
        );
    }

    @Test
    void shouldAcceptConfigurablePortWithTwoAllowedModes() {
        ItemPortRule rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithThreeAllowedModes() {
        ItemPortRule rule = configurable(BACK, INPUT, INPUT, SERVICE, DISABLED);
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortWithAllFourModes() {
        ItemPortRule rule = configurable(BACK, SERVICE, INPUT, OUTPUT, DISABLED, SERVICE);
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Set.of(INPUT, OUTPUT, DISABLED, SERVICE), rules.allowedModes().get(BACK));
        assertEquals(SERVICE, rules.defaultModes().get(BACK));
    }

    @Test
    void shouldAcceptConfigurablePortsWithDifferentAllowedModes() {
        ItemPortRules rules = configurableRules();

        assertEquals(CONFIGURABLE, rules.configurationType());
        assertEquals(3, rules.rules().size());
        assertEquals(Set.of(INPUT, SERVICE, DISABLED), rules.allowedModes().get(LEFT));
        assertEquals(Set.of(OUTPUT, DISABLED), rules.allowedModes().get(BACK));
    }

    @Test
    void shouldAcceptEmptyFixedConfiguration() {
        ItemPortRules rules = new ItemPortRules(FIXED, List.of());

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
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, List.of());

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
        ItemPortRule rule = configurable(BACK, OUTPUT, OUTPUT, DISABLED);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(FIXED, List.of(rule))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("FIXED")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 2"))
        );
    }

    @Test
    void shouldRejectFixedPortWithThreeOrFourAllowedModes() {
        ItemPortRule three = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED);
        ItemPortRule four = configurable(BACK, OUTPUT, INPUT, OUTPUT, DISABLED, SERVICE);

        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRules(FIXED, List.of(three))
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortRules(FIXED, List.of(four))
            )
        );
    }

    @Test
    void shouldRejectConfigurablePortWithOneAllowedMode() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(CONFIGURABLE, List.of(fixed(BACK, OUTPUT)))
        );

        assertAll(
            () -> assertTrue(error.getMessage().contains("CONFIGURABLE")),
            () -> assertTrue(error.getMessage().contains(BACK.value())),
            () -> assertTrue(error.getMessage().contains("actual: 1"))
        );
    }

    @Test
    void shouldValidateEveryPortInFixedConfiguration() {
        List<ItemPortRule> source = List.of(
            fixed(BACK, OUTPUT),
            configurable(LEFT, DISABLED, OUTPUT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(FIXED, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldValidateEveryPortInConfigurableConfiguration() {
        List<ItemPortRule> source = List.of(
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            fixed(LEFT, DISABLED)
        );

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(CONFIGURABLE, source)
        );

        assertTrue(error.getMessage().contains(LEFT.value()));
    }

    @Test
    void shouldAcceptConfigurablePortsWithoutDisabledMode() {
        ItemPortRule rule = configurable(LEFT, INPUT, INPUT, SERVICE);
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, List.of(rule));

        assertEquals(List.of(rule), rules.rules());
        assertEquals(Map.of(LEFT, Set.of(INPUT, SERVICE)), rules.allowedModes());
    }

    @Test
    void shouldRejectNullConfigurationType() {
        assertThrows(NullPointerException.class, () -> new ItemPortRules(null, List.of()));
    }

    @Test
    void shouldRejectNullRules() {
        assertThrows(NullPointerException.class, () -> new ItemPortRules(FIXED, null));
    }

    @Test
    void shouldRejectNullElementInRules() {
        List<ItemPortRule> source = Arrays.asList(fixed(BACK, OUTPUT), null);

        assertThrows(NullPointerException.class, () -> new ItemPortRules(FIXED, source));
    }

    @Test
    void shouldRejectRepeatedIdenticalRule() {
        ItemPortRule rule = fixed(BACK, OUTPUT);

        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(FIXED, List.of(rule, rule))
        );
    }

    @Test
    void shouldRejectDuplicatePortIdWithDifferentRules() {
        // Разные экземпляры идентификатора с одинаковым значением.
        ItemPortRule first = fixed(BACK, OUTPUT);
        ItemPortRule second = fixed(new ItemPortId(BACK.value()), SERVICE);
        assertNotEquals(first, second);

        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(FIXED, List.of(first, second))
        );

        assertTrue(error.getMessage().contains(BACK.value()));
    }

    @Test
    void shouldRejectDuplicatePortIdInConfigurableConfiguration() {
        ItemPortRule first = configurable(BACK, OUTPUT, OUTPUT, DISABLED);
        ItemPortRule second = configurable(new ItemPortId(BACK.value()), INPUT, INPUT, SERVICE);

        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemPortRules(CONFIGURABLE, List.of(first, second))
        );
    }

    @Test
    void shouldDefensivelyCopySourceList() {
        ItemPortRule back = fixed(BACK, OUTPUT);
        ItemPortRule left = fixed(LEFT, INPUT);
        List<ItemPortRule> source = new ArrayList<>(List.of(back, left));
        ItemPortRules rules = new ItemPortRules(FIXED, source);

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
        ItemPortRules rules = configurableRules();
        List<ItemPortRule> exposed = rules.rules();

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
        List<ItemPortRule> source = List.of(
            configurable(RIGHT, DISABLED, OUTPUT, DISABLED),
            configurable(BACK, OUTPUT, OUTPUT, DISABLED),
            configurable(LEFT, INPUT, INPUT, SERVICE, DISABLED)
        );
        ItemPortRules rules = new ItemPortRules(CONFIGURABLE, source);

        assertEquals(source, rules.rules());
        assertEquals(List.of(RIGHT, BACK, LEFT), rules.portIds());
    }

    @Test
    void shouldReturnUnmodifiablePortIds() {
        List<ItemPortId> ids = configurableRules().portIds();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.add(UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.set(0, UNKNOWN)),
            () -> assertThrows(UnsupportedOperationException.class, ids::clear)
        );
    }

    @Test
    void shouldReturnDefaultModesForEveryPort() {
        ItemPortRules rules = configurableRules();

        assertEquals(Map.of(RIGHT, DISABLED, BACK, OUTPUT, LEFT, INPUT), rules.defaultModes());
    }

    @Test
    void shouldReturnUnmodifiableDefaultModes() {
        Map<ItemPortId, ItemPortMode> modes = configurableRules().defaultModes();

        assertAll(
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.put(BACK, INPUT)),
            () -> assertThrows(UnsupportedOperationException.class, () -> modes.remove(LEFT)),
            () -> assertThrows(UnsupportedOperationException.class, modes::clear)
        );
    }

    @Test
    void shouldReturnAllowedModesForEveryPort() {
        ItemPortRules rules = configurableRules();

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
        ItemPortRules rules = configurableRules();
        Map<ItemPortId, Set<ItemPortMode>> modes = rules.allowedModes();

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
        ItemPortRules first = configurableRules();
        ItemPortRules same = configurableRules();
        List<ItemPortRule> reordered = new ArrayList<>(first.rules());
        Collections.swap(reordered, 0, 1);
        List<ItemPortRule> changed = new ArrayList<>(first.rules());
        changed.set(0, configurable(RIGHT, OUTPUT, OUTPUT, DISABLED));

        assertAll(
            () -> assertEquals(first, same),
            () -> assertEquals(first.hashCode(), same.hashCode()),
            () -> assertNotEquals(first, new ItemPortRules(CONFIGURABLE, reordered)),
            () -> assertNotEquals(first, new ItemPortRules(CONFIGURABLE, changed)),
            () -> assertNotEquals(
                new ItemPortRules(FIXED, List.of()),
                new ItemPortRules(CONFIGURABLE, List.of())
            )
        );
    }
}
