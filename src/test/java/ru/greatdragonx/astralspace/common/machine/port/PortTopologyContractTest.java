package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;
import ru.greatdragonx.astralspace.common.item.port.ItemPortId;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;

import java.util.List;
import java.util.Optional;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class PortTopologyContractTest {
    // RPTOP-01
    @Test
    void shouldKeepResourceTypesDistinctWithIdenticalIdsAndPhysicalPoints() {
        String value = "test.shared";
        EnergyPortId energyId = new EnergyPortId(value);
        ItemPortId itemId = new ItemPortId(value);
        FluidPortId fluidId = new FluidPortId(value);
        BlockPos offset = new BlockPos(2, 1, 3);
        BlockPos origin = new BlockPos(10, 64, 20);

        PortTopology<EnergyPortId> energy = new PortTopology<>(
            List.of(new PortPoint<>(energyId, offset, SOUTH)));
        PortTopology<ItemPortId> item = new PortTopology<>(
            List.of(new PortPoint<>(itemId, offset, SOUTH)));
        PortTopology<FluidPortId> fluid = new PortTopology<>(
            List.of(new PortPoint<>(fluidId, offset, SOUTH)));

        WorldPortPoint expected = new WorldPortPoint(new BlockPos(7, 65, 22), WEST);
        Optional<EnergyPortId> foundEnergy = energy.findPort(
            expected.worldPos(), WEST, origin, EAST);
        Optional<ItemPortId> foundItem = item.findPort(
            expected.worldPos(), WEST, origin, EAST);
        Optional<FluidPortId> foundFluid = fluid.findPort(
            expected.worldPos(), WEST, origin, EAST);

        assertAll(
            () -> assertEquals(List.of(energyId), energy.portIds()),
            () -> assertEquals(List.of(itemId), item.portIds()),
            () -> assertEquals(List.of(fluidId), fluid.portIds()),
            () -> assertEquals(Optional.of(expected), energy.resolvePort(energyId, origin, EAST)),
            () -> assertEquals(Optional.of(expected), item.resolvePort(itemId, origin, EAST)),
            () -> assertEquals(Optional.of(expected), fluid.resolvePort(fluidId, origin, EAST)),
            () -> assertEquals(Optional.of(energyId), foundEnergy),
            () -> assertEquals(Optional.of(itemId), foundItem),
            () -> assertEquals(Optional.of(fluidId), foundFluid),
            () -> assertNotEquals(energy, item),
            () -> assertNotEquals(item, fluid),
            () -> assertNotEquals(fluid, energy)
        );
    }
}
