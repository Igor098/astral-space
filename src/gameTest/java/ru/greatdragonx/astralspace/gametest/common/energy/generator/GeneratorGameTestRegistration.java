package ru.greatdragonx.astralspace.gametest.common.energy.generator;

import net.neoforged.bus.api.IEventBus;
import org.jspecify.annotations.NonNull;

public final class GeneratorGameTestRegistration {
    private GeneratorGameTestRegistration() {}

    public static void register(@NonNull IEventBus modEventBus) {
        // Test generator and first lifecycle suite.
        GameTestGeneratorRegistry.register(modEventBus);
        AbstractGeneratorLifecycleGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorLifecycleGameTests::registerGameTests);

        // Energy ports and real BlockCapabilityCache integration.
        AbstractGeneratorPortsGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorPortsGameTests::registerGameTests);

        // Production order and observable transactional acceptance probes.
        modEventBus.addListener(GameTestRecordingEnergySink::registerCapabilities);
        AbstractGeneratorProductionGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorProductionGameTests::registerGameTests);

        // Transfer integration, scoped receivers and unloaded-neighbor fixture.
        GameTestRemotePortGenerator.register(modEventBus);
        modEventBus.addListener(GameTestTransferReceiver::registerCapabilities);
        AbstractGeneratorTransferGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorTransferGameTests::registerGameTests);

        // Redstone gate, real signal and persistence.
        AbstractGeneratorRedstoneGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorRedstoneGameTests::registerGameTests);

        // Real rotations and selective endpoint revocation.
        AbstractGeneratorOrientationGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorOrientationGameTests::registerGameTests);

        // Structure readiness and physical port availability.
        AbstractGeneratorStructureGameTests.TEST_FUNCTIONS.register(modEventBus);
        modEventBus.addListener(AbstractGeneratorStructureGameTests::registerGameTests);
    }
}
