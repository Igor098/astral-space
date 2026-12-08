package ru.greatdragonx.astralspace.common.item.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ItemPortIdTest {
    @Test
    void shouldCreatePortId() {
        ItemPortId id = new ItemPortId("coal_generator.back");

        assertEquals("coal_generator.back", id.value());
    }

    @Test
    void shouldComparePortIdsByValue() {
        ItemPortId first = new ItemPortId("coal_generator.back");
        ItemPortId second = new ItemPortId("coal_generator.back");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldDistinguishDifferentPorts() {
        ItemPortId first = new ItemPortId("connector_1");
        ItemPortId second = new ItemPortId("connector_2");

        assertNotEquals(first, second);
        assertEquals(2, Set.of(first, second).size());
    }

    @Test
    void shouldPreserveCaseAndDistinguishPortsByCase() {
        ItemPortId first = new ItemPortId("Coal_Generator.Back");
        ItemPortId second = new ItemPortId("coal_generator.back");

        assertEquals("Coal_Generator.Back", first.value());
        assertNotEquals(first, second);
    }

    @Test
    void shouldPreserveInternalWhitespace() {
        ItemPortId id = new ItemPortId("coal  generator.\tback\u2003port");

        assertEquals("coal  generator.\tback\u2003port", id.value());
    }

    @Test
    void shouldRejectNullValue() {
        assertThrows(NullPointerException.class, () -> new ItemPortId(null));
    }

    @Test
    void shouldRejectBlankValues() {
        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemPortId("")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemPortId("   ")),
            () -> assertThrows(IllegalArgumentException.class, () -> new ItemPortId("\t\n\u2003"))
        );
    }

    @Test
    void shouldRejectLeadingAndTrailingWhitespace() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortId(" coal_generator.back")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortId("coal_generator.back ")
            )
        );
    }

    @Test
    void shouldRejectUnicodeWhitespaceAtEdges() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortId("\u2003coal_generator.back")
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortId("coal_generator.back\u2003")
            )
        );
    }

    @Test
    void shouldDistinguishResourcePortIdTypes() {
        ItemPortId itemPortId = new ItemPortId("coal_generator.back");
        EnergyPortId energyPortId = new EnergyPortId("coal_generator.back");
        FluidPortId fluidPortId = new FluidPortId("coal_generator.back");

        assertAll(
            () -> assertNotEquals(itemPortId, energyPortId),
            () -> assertNotEquals(energyPortId, itemPortId),
            () -> assertNotEquals(itemPortId, fluidPortId),
            () -> assertNotEquals(fluidPortId, itemPortId),
            () -> assertNotEquals(energyPortId, fluidPortId),
            () -> assertNotEquals(fluidPortId, energyPortId)
        );
    }
}
