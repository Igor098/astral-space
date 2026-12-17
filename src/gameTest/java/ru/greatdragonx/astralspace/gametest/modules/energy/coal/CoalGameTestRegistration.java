package ru.greatdragonx.astralspace.gametest.modules.energy.coal;

import net.neoforged.bus.api.IEventBus;
import org.jspecify.annotations.NonNull;

public final class CoalGameTestRegistration {
    private CoalGameTestRegistration() {}

    public static void register(@NonNull IEventBus modEventBus) {
        CoalGeneratorIntegrationGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorIntegrationGameTests::registerGameTests);

        CoalGeneratorProductionGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorProductionGameTests::registerGameTests);

        CoalGeneratorLifecycleGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorLifecycleGameTests::registerGameTests);

        CoalGeneratorModelDataGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorModelDataGameTests::registerGameTests);

        CoalGeneratorMenuGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorMenuGameTests::registerGameTests);

        CoalGeneratorResourceChangesGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(CoalGeneratorResourceChangesGameTests::registerGameTests);
    }
}
