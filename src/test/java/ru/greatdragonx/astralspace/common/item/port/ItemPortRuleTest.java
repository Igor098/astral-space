package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortRuleTest {
    private static final ItemPortId PORT = new ItemPortId("test.port");

    @Test
    void shouldCreateRuleWithMultipleAllowedModes() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
        );

        assertAll(
            () -> assertEquals(PORT, rule.portId()),
            () -> assertEquals(ItemPortMode.OUTPUT, rule.defaultMode()),
            () -> assertEquals(
                Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED),
                rule.allowedModes()
            )
        );
    }

    @Test
    void shouldAcceptSingleAllowedMode() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT)
        );

        assertEquals(Set.of(ItemPortMode.OUTPUT), rule.allowedModes());
        assertTrue(rule.allowsMode(ItemPortMode.OUTPUT));
    }

    @Test
    void shouldAcceptEveryModeAsDefaultMode() {
        for (ItemPortMode mode : ItemPortMode.values()) {
            PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(PORT, mode, Set.of(mode));

            assertEquals(mode, rule.defaultMode());
            assertTrue(rule.allowsMode(mode));
        }
    }

    @Test
    void shouldAcceptAllItemPortModes() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.INPUT,
            Set.of(
                ItemPortMode.INPUT,
                ItemPortMode.OUTPUT,
                ItemPortMode.DISABLED,
                ItemPortMode.SERVICE
            )
        );

        assertAll(
            () -> assertTrue(rule.allowsMode(ItemPortMode.INPUT)),
            () -> assertTrue(rule.allowsMode(ItemPortMode.OUTPUT)),
            () -> assertTrue(rule.allowsMode(ItemPortMode.DISABLED)),
            () -> assertTrue(rule.allowsMode(ItemPortMode.SERVICE))
        );
        assertEquals(EnumSet.allOf(ItemPortMode.class), rule.allowedModes());
    }

    @Test
    void shouldRejectNullPortId() {
        assertThrows(
            NullPointerException.class,
            () -> new PortRule<ItemPortId, ItemPortMode>(null, ItemPortMode.OUTPUT, Set.of(ItemPortMode.OUTPUT))
        );
    }

    @Test
    void shouldRejectNullDefaultMode() {
        assertThrows(
            NullPointerException.class,
            () -> new PortRule<>(PORT, null, Set.of(ItemPortMode.OUTPUT))
        );
    }

    @Test
    void shouldRejectNullAllowedModes() {
        assertThrows(
            NullPointerException.class,
            () -> new PortRule<>(PORT, ItemPortMode.OUTPUT, null)
        );
    }

    @Test
    void shouldRejectNullElementInAllowedModes() {
        Set<ItemPortMode> modes = new HashSet<>();
        modes.add(ItemPortMode.OUTPUT);
        modes.add(null);

        assertThrows(
            NullPointerException.class,
            () -> new PortRule<>(PORT, ItemPortMode.OUTPUT, modes)
        );
    }

    @Test
    void shouldRejectEmptyAllowedModes() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRule<>(PORT, ItemPortMode.OUTPUT, Set.of())
        );
    }

    @Test
    void shouldRejectDefaultModeOutsideAllowedModes() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new PortRule<>(
                PORT,
                ItemPortMode.SERVICE,
                Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
            )
        );
    }

    @Test
    void shouldDefensivelyCopyAllowedModes() {
        Set<ItemPortMode> modes = EnumSet.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED);
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(PORT, ItemPortMode.OUTPUT, modes);

        modes.remove(ItemPortMode.OUTPUT);
        modes.add(ItemPortMode.SERVICE);

        assertAll(
            () -> assertEquals(
                Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED),
                rule.allowedModes()
            ),
            () -> assertTrue(rule.allowsMode(rule.defaultMode())),
            () -> assertFalse(rule.allowsMode(ItemPortMode.SERVICE))
        );
    }

    @Test
    void shouldExposeUnmodifiableAllowedModes() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
        );

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().add(ItemPortMode.SERVICE)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().remove(ItemPortMode.OUTPUT)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> rule.allowedModes().clear()
            )
        );
        assertEquals(Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED), rule.allowedModes());
    }

    @Test
    void shouldAllowOnlyModesPresentInAllowedModes() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
        );

        assertAll(
            () -> assertTrue(rule.allowsMode(ItemPortMode.OUTPUT)),
            () -> assertTrue(rule.allowsMode(ItemPortMode.DISABLED)),
            () -> assertFalse(rule.allowsMode(ItemPortMode.INPUT)),
            () -> assertFalse(rule.allowsMode(ItemPortMode.SERVICE))
        );
    }

    @Test
    void shouldRejectNullModeInAllowsMode() {
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT)
        );

        assertThrows(NullPointerException.class, () -> rule.allowsMode(null));
    }

    @Test
    void shouldCompareRulesByValue() {
        PortRule<ItemPortId, ItemPortMode> first = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT, ItemPortMode.SERVICE)
        );
        PortRule<ItemPortId, ItemPortMode> equivalent = new PortRule<>(
            new ItemPortId("test.port"),
            ItemPortMode.OUTPUT,
            EnumSet.of(ItemPortMode.SERVICE, ItemPortMode.OUTPUT)
        );
        PortRule<ItemPortId, ItemPortMode> differentPort = new PortRule<>(
            new ItemPortId("test.other"),
            ItemPortMode.OUTPUT,
            first.allowedModes()
        );
        PortRule<ItemPortId, ItemPortMode> differentDefault = new PortRule<>(
            PORT,
            ItemPortMode.SERVICE,
            first.allowedModes()
        );
        PortRule<ItemPortId, ItemPortMode> differentModes = new PortRule<>(
            PORT,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT)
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
        PortRule<ItemPortId, ItemPortMode> rule = new PortRule<>(
            PORT,
            ItemPortMode.INPUT,
            Set.of(ItemPortMode.INPUT, ItemPortMode.SERVICE)
        );

        assertAll(
            () -> assertEquals(
                Set.of(ItemPortMode.INPUT, ItemPortMode.SERVICE),
                rule.allowedModes()
            ),
            () -> assertTrue(rule.allowsMode(ItemPortMode.INPUT)),
            () -> assertTrue(rule.allowsMode(ItemPortMode.SERVICE)),
            () -> assertFalse(rule.allowsMode(ItemPortMode.DISABLED)),
            () -> assertFalse(rule.allowsMode(ItemPortMode.OUTPUT))
        );
    }
}
