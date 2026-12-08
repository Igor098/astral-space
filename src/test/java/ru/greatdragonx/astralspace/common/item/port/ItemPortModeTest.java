package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortModeTest {
    @Test
    void shouldAllowOnlyInsertionForInput() {
        ItemPortMode mode = ItemPortMode.INPUT;

        assertAll(() -> assertTrue(mode.allowsInsert()), () -> assertFalse(mode.allowsExtract()));
    }

    @Test
    void shouldAllowOnlyExtractionForOutput() {
        ItemPortMode mode = ItemPortMode.OUTPUT;

        assertAll(() -> assertFalse(mode.allowsInsert()), () -> assertTrue(mode.allowsExtract()));
    }

    @Test
    void shouldAllowOnlyExtractionForService() {
        ItemPortMode mode = ItemPortMode.SERVICE;

        assertAll(() -> assertFalse(mode.allowsInsert()), () -> assertTrue(mode.allowsExtract()));
    }

    @Test
    void shouldDenyBothOperationsWhenDisabled() {
        ItemPortMode mode = ItemPortMode.DISABLED;

        assertAll(() -> assertFalse(mode.allowsInsert()), () -> assertFalse(mode.allowsExtract()));
    }

    @Test
    void shouldHaveExactlyFourSupportedModes() {
        assertEquals(
            Set.of(
                ItemPortMode.INPUT,
                ItemPortMode.OUTPUT,
                ItemPortMode.DISABLED,
                ItemPortMode.SERVICE
            ), Set.of(ItemPortMode.values())
        );
    }

    @Test
    void shouldNeverAllowInsertionAndExtractionTogether() {
        for (ItemPortMode mode : ItemPortMode.values()) {
            assertFalse(
                mode.allowsInsert() && mode.allowsExtract(),
                "Port mode must not allow both operations: " + mode
            );
        }
    }

    @Test
    void shouldDistinguishOutputAndServiceModes() {
        assertAll(
            () -> assertNotEquals(ItemPortMode.OUTPUT, ItemPortMode.SERVICE),
            () -> assertEquals(
                ItemPortMode.OUTPUT.allowsInsert(),
                ItemPortMode.SERVICE.allowsInsert()
            ),
            () -> assertEquals(
                ItemPortMode.OUTPUT.allowsExtract(),
                ItemPortMode.SERVICE.allowsExtract()
            )
        );
    }
}
