package ru.greatdragonx.astralspace.gametest;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import ru.greatdragonx.astralspace.gametest.common.energy.AbstractEnergyMachineIntegrationGameTests;
import ru.greatdragonx.astralspace.gametest.common.energy.generator.GeneratorGameTestRegistration;
import ru.greatdragonx.astralspace.gametest.common.integration.EnergyItemIntegrationGameTests;
import ru.greatdragonx.astralspace.gametest.common.integration.EnergyItemFluidIntegrationGameTests;
import ru.greatdragonx.astralspace.gametest.common.machine.AbstractMachineRuntimeGameTests;
import ru.greatdragonx.astralspace.gametest.modules.energy.coal.CoalGameTestRegistration;
import ru.greatdragonx.astralspace.gametest.modules.energy.lava.LavaGameTestRegistration;
import ru.greatdragonx.astralspace.gametest.support.energy.GameTestEnergySink;
import ru.greatdragonx.astralspace.gametest.support.world.GameTestNeighborObserverBlock;

/**
 * Registers GameTest-only content and test functions.
 */
@Mod(AstralSpaceGameTestMod.MOD_ID)
public final class AstralSpaceGameTestMod {
    public static final String MOD_ID = "astralspace_gametest";

    public AstralSpaceGameTestMod(IEventBus modEventBus) {
        modEventBus.addListener(GameTestEnergySink::registerCapabilities);

        GameTestNeighborObserverBlock.register(modEventBus);
        AbstractMachineRuntimeGameTests.register(modEventBus);
        AbstractEnergyMachineIntegrationGameTests.register(modEventBus);
        EnergyItemIntegrationGameTests.register(modEventBus);
        EnergyItemFluidIntegrationGameTests.register(modEventBus);
        GeneratorGameTestRegistration.register(modEventBus);
        LavaGameTestRegistration.register(modEventBus);
        CoalGameTestRegistration.register(modEventBus);
    }
}
