package ru.greatdragonx.astralspace.gametest.modules.energy.lava;

import net.neoforged.bus.api.IEventBus;
import org.jspecify.annotations.NonNull;

public final class LavaGameTestRegistration {
    private LavaGameTestRegistration() {}

    public static void register(@NonNull IEventBus modEventBus) {
        LavaGeneratorGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(LavaGeneratorGameTests::registerGameTests);
        
        LavaGeneratorMechanicsGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(LavaGeneratorMechanicsGameTests::registerGameTests);
    }
}
