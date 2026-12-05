package ru.greatdragonx.astralspace.common.item.storage;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.item.port.ItemPortId;

import static org.junit.jupiter.api.Assertions.*;

class ItemSlotIdTest {
    @Test
    void shouldStoreIdentifierValue() {
        ItemSlotId id = new ItemSlotId("fuel");

        assertEquals("fuel", id.value());
    }

    @Test
    void shouldCompareIdsByValue() {
        ItemSlotId first = new ItemSlotId("fuel");
        ItemSlotId second = new ItemSlotId("fuel");

        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode())
        );
    }

    @Test
    void shouldDistinguishDifferentIdentifiers() {
        assertNotEquals(new ItemSlotId("fuel"), new ItemSlotId("output_0"));
    }

    @Test
    void shouldPreserveCase() {
        assertNotEquals(new ItemSlotId("fuel_input"), new ItemSlotId("Fuel_Input"));

        assertEquals("Fuel_Input", new ItemSlotId("Fuel_Input").value());
    }

    @Test
    void shouldRejectNullValue() {
        assertThrows(NullPointerException.class, () -> new ItemSlotId(null));
    }

    @Test
    void shouldRejectEmptyAndBlankValues() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("   ")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("\t\n"))
        );
    }

    @Test
    void shouldRejectLeadingAndTrailingWhitespace() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId(" fuel")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("fuel ")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("\tfuel\n"))
        );
    }

    @Test
    void shouldRejectUnicodeWhitespaceAtEdges() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("\u2003fuel")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("fuel\u2003")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemSlotId("\u2003\u2003"))
        );
    }

    @Test
    void shouldNotRejectWhitespaceInsideIdentifier() {
        assertEquals(
            "Fuel  input\tmain\u2003slot",
            new ItemSlotId("Fuel  input\tmain\u2003slot").value()
        );
    }

    @Test
    void shouldDistinguishIdentifierTypes() {
        ItemSlotId slotId = new ItemSlotId("fuel");
        ItemPortId portId = new ItemPortId("fuel");
        FluidTankId tankId = new FluidTankId("fuel");

        assertAll(
            () -> assertNotEquals(slotId, portId),
            () -> assertNotEquals(portId, slotId),
            () -> assertNotEquals(slotId, tankId),
            () -> assertNotEquals(tankId, slotId)
        );
    }
}
