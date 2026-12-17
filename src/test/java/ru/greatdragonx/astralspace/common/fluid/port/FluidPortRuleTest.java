package ru.greatdragonx.astralspace.common.fluid.port;

import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FluidPortRuleTest {
    private static final FluidPortId PORT = new FluidPortId("test.port");

    @Test
    void shouldCreateRuleWithMultipleAllowedModes() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
        );

        assertAll(
            () -> assertEquals(PORT, rule.portId()),
            () -> assertEquals(FluidPortMode.OUTPUT, rule.defaultMode()),
            () -> assertEquals(
                Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED),
                rule.allowedModes()
            )
        );
    }

    @Test
    void shouldAcceptSingleAllowedMode() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT)
        );

        assertEquals(Set.of(FluidPortMode.OUTPUT), rule.allowedModes());
        assertTrue(rule.allowsMode(FluidPortMode.OUTPUT));
    }

    @Test
    void shouldAcceptEveryModeAsDefaultMode() {
        for (FluidPortMode mode : FluidPortMode.values()) {
            FluidPortRule rule = new FluidPortRule(PORT, mode, Set.of(mode));

            assertEquals(mode, rule.defaultMode());
            assertTrue(rule.allowsMode(mode));
        }
    }

    @Test
    void shouldAcceptAllFluidPortModes() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.INPUT,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT,
                FluidPortMode.DISABLED,
                FluidPortMode.SERVICE
            )
        );

        assertAll(
            () -> assertTrue(rule.allowsMode(FluidPortMode.INPUT)),
            () -> assertTrue(rule.allowsMode(FluidPortMode.OUTPUT)),
            () -> assertTrue(rule.allowsMode(FluidPortMode.DISABLED)),
            () -> assertTrue(rule.allowsMode(FluidPortMode.SERVICE))
        );
        assertEquals(EnumSet.allOf(FluidPortMode.class), rule.allowedModes());
    }

    @Test
    void shouldRejectNullPortId() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortRule(null, FluidPortMode.OUTPUT, Set.of(FluidPortMode.OUTPUT))
        );
    }

    @Test
    void shouldRejectNullDefaultMode() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortRule(PORT, null, Set.of(FluidPortMode.OUTPUT))
        );
    }

    @Test
    void shouldRejectNullAllowedModes() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortRule(PORT, FluidPortMode.OUTPUT, null)
        );
    }

    @Test
    void shouldRejectNullElementInAllowedModes() {
        Set<FluidPortMode> modes = new HashSet<>();
        modes.add(FluidPortMode.OUTPUT);
        modes.add(null);

        assertThrows(
            NullPointerException.class,
            () -> new FluidPortRule(PORT, FluidPortMode.OUTPUT, modes)
        );
    }

    @Test
    void shouldRejectEmptyAllowedModes() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRule(PORT, FluidPortMode.OUTPUT, Set.of())
        );
    }

    @Test
    void shouldRejectDefaultModeOutsideAllowedModes() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new FluidPortRule(
                PORT,
                FluidPortMode.SERVICE,
                Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
            )
        );
    }

    @Test
    void shouldDefensivelyCopyAllowedModes() {
        Set<FluidPortMode> modes = EnumSet.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED);
        FluidPortRule rule = new FluidPortRule(PORT, FluidPortMode.OUTPUT, modes);

        modes.remove(FluidPortMode.OUTPUT);
        modes.add(FluidPortMode.SERVICE);

        assertAll(
            () -> assertEquals(
                Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED),
                rule.allowedModes()
            ),
            () -> assertTrue(rule.allowsMode(rule.defaultMode())),
            () -> assertFalse(rule.allowsMode(FluidPortMode.SERVICE))
        );
    }

    @Test
    void shouldExposeUnmodifiableAllowedModes() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
        );

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().add(FluidPortMode.SERVICE)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().remove(FluidPortMode.OUTPUT)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().clear()
            )
        );
        assertEquals(Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED), rule.allowedModes());
    }

    @Test
    void shouldAllowOnlyModesPresentInAllowedModes() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
        );

        assertAll(
            () -> assertTrue(rule.allowsMode(FluidPortMode.OUTPUT)),
            () -> assertTrue(rule.allowsMode(FluidPortMode.DISABLED)),
            () -> assertFalse(rule.allowsMode(FluidPortMode.INPUT)),
            () -> assertFalse(rule.allowsMode(FluidPortMode.SERVICE))
        );
    }

    @Test
    void shouldRejectNullModeInAllowsMode() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT)
        );

        assertThrows(NullPointerException.class, () -> rule.allowsMode(null));
    }

    @Test
    void shouldCompareRulesByValue() {
        FluidPortRule first = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT, FluidPortMode.SERVICE)
        );
        FluidPortRule equivalent = new FluidPortRule(
            new FluidPortId("test.port"),
            FluidPortMode.OUTPUT,
            EnumSet.of(FluidPortMode.SERVICE, FluidPortMode.OUTPUT)
        );
        FluidPortRule differentPort = new FluidPortRule(
            new FluidPortId("test.other"),
            FluidPortMode.OUTPUT,
            first.allowedModes()
        );
        FluidPortRule differentDefault = new FluidPortRule(
            PORT,
            FluidPortMode.SERVICE,
            first.allowedModes()
        );
        FluidPortRule differentModes = new FluidPortRule(
            PORT,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT)
        );

        assertAll(
            () -> assertEquals(first, equivalent),
            () -> assertEquals(first.hashCode(), equivalent.hashCode()),
            () -> assertNotEquals(first, differentPort),
            () -> assertNotEquals(first, differentDefault),
            () -> assertNotEquals(first, differentModes)
        );
    }

    @Test
    void shouldAcceptAllowedModesWithoutDisabled() {
        FluidPortRule rule = new FluidPortRule(
            PORT,
            FluidPortMode.INPUT,
            Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE)
        );

        assertAll(
            () -> assertEquals(
                Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE),
                rule.allowedModes()
            ),
            () -> assertTrue(rule.allowsMode(FluidPortMode.INPUT)),
            () -> assertTrue(rule.allowsMode(FluidPortMode.SERVICE)),
            () -> assertFalse(rule.allowsMode(FluidPortMode.DISABLED)),
            () -> assertFalse(rule.allowsMode(FluidPortMode.OUTPUT))
        );
    }
}
