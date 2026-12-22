package ru.greatdragonx.astralspace.common.machine.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortId;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PortIdContractTest {
    @Test
    void shouldPreserveValueAndSupportMatchingResourceModeTypes() {
        String value = "Machine  Name.\tback\u2003port";

        PortId<EnergyPortMode> energy = new EnergyPortId(value);
        PortId<ItemPortMode> item = new ItemPortId(value);
        PortId<FluidPortMode> fluid = new FluidPortId(value);

        assertAll(
            () -> assertInputMode(energy, EnergyPortMode.INPUT, value),
            () -> assertInputMode(item, ItemPortMode.INPUT, value),
            () -> assertInputMode(fluid, FluidPortMode.INPUT, value)
        );
    }

    @Test
    void shouldKeepResourceIdTypesDistinctThroughCommonInterface() {
        PortId<?> energy = new EnergyPortId("north");
        PortId<?> item = new ItemPortId("north");
        PortId<?> fluid = new FluidPortId("north");

        assertAll(
            () -> assertEquals(energy.value(), item.value()),
            () -> assertEquals(item.value(), fluid.value()),
            () -> assertNotEquals(energy, item),
            () -> assertNotEquals(item, fluid),
            () -> assertNotEquals(fluid, energy),
            () -> assertEquals(3, new HashSet<>(List.of(energy, item, fluid)).size())
        );

        PortId<?> sameEnergy = new EnergyPortId("north");
        assertEquals(energy, sameEnergy);
        assertEquals(energy.hashCode(), sameEnergy.hashCode());
    }

    private static <M extends Enum<M> & PortMode> void assertInputMode(
        PortId<M> portId,
        M mode,
        String expectedValue
    )
    {
        assertEquals(expectedValue, portId.value());
        assertTrue(mode.allowsInsert());
        assertFalse(mode.allowsExtract());
    }
}
