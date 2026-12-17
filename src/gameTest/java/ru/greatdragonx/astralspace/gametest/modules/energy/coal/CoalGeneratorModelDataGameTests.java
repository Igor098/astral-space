package ru.greatdragonx.astralspace.gametest.modules.energy.coal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.visual.*;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;

import java.util.*;
import java.util.function.Consumer;

/**
 * Проверки серверной проекции ModelData Coal, включая закрытый runtime.
 * Не проверяет клиентское запекание и сетевую доставку ModelData.
 */
public final class CoalGeneratorModelDataGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Identifier ENVIRONMENT = id("coal_generator/model_data_environment");
    private static final Identifier STRUCTURE = id("gametest/empty_3x3x3");

    static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("front_projection", CoalGeneratorModelDataGameTests::frontProjection);
        add("all_port_projections", CoalGeneratorModelDataGameTests::allPortProjections);
        add("immutable_snapshots", CoalGeneratorModelDataGameTests::immutableSnapshots);
        add("independent_snapshots", CoalGeneratorModelDataGameTests::independentSnapshots);
        add("detached_projection", CoalGeneratorModelDataGameTests::detachedProjection);
    }

    private CoalGeneratorModelDataGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/model_data/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            ENVIRONMENT,
            new TestEnvironmentDefinition.AllOf(List.of())
        );
        for (Entry entry : TESTS) {
            event.registerTest(
                entry.id(), new FunctionGameTestInstance(
                    entry.function().getKey(),
                    new TestData<>(
                        environment,
                        STRUCTURE,
                        100,
                        0,
                        true,
                        Rotation.NONE,
                        false,
                        1,
                        1,
                        false
                    )
                )
            );
        }
    }

    private static CoalGeneratorBlockEntity place(GameTestHelper h) {
        h.setBlock(
            POS,
            EnergyBlocks.COAL_GENERATOR.get()
                .defaultBlockState()
                .setValue(CoalGeneratorBlock.FACING, Direction.NORTH)
        );
        return h.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
    }

    private static void withReady(GameTestHelper h, Consumer<CoalGeneratorBlockEntity> body) {
        CoalGeneratorBlockEntity g = place(h);
        h.runAfterDelay(
            2, () -> {
                check(h, h.getLevel().getBlockEntity(h.absolutePos(POS)) == g, "Owner replaced");
                requireEnergy(h, Direction.SOUTH);
                requireItem(h, Direction.UP);
                body.accept(g);
            }
        );
    }

    private static EnergyHandler energy(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.Energy.BLOCK, h.absolutePos(POS), side);
    }

    private static ResourceHandler<ItemResource> item(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.Item.BLOCK, h.absolutePos(POS), side);
    }

    private static EnergyHandler requireEnergy(GameTestHelper h, Direction side) {
        EnergyHandler result = energy(h, side);
        if (result == null) throw new IllegalStateException("Missing Coal FE capability: " + side);
        return result;
    }

    private static ResourceHandler<ItemResource> requireItem(GameTestHelper h, Direction side) {
        ResourceHandler<ItemResource> result = item(h, side);
        if (result == null) throw new IllegalStateException("Missing Coal Item capability: " +
            side);
        return result;
    }

    private static void insert(GameTestHelper h, ItemResource fuel, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            equal(
                h,
                amount,
                requireItem(h, Direction.UP).insert(0, fuel, amount, tx),
                "Fuel insert"
            );
            tx.commit();
        }
    }

    private static void tick(GameTestHelper h, CoalGeneratorBlockEntity g) {
        CoalGeneratorBlockEntity.serverTick(h.getLevel(), g.getBlockPos(), g.getBlockState(), g);
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static CompoundTag snapshot(GameTestHelper h, CoalGeneratorBlockEntity g) {
        return g.saveWithFullMetadata(h.getLevel().registryAccess());
    }

    private static CoalGeneratorBlockEntity restore(
        GameTestHelper h,
        CoalGeneratorBlockEntity g,
        CompoundTag tag
    )
    {
        BlockEntity loaded = BlockEntity.loadStatic(
            g.getBlockPos(),
            g.getBlockState(),
            tag,
            h.getLevel().registryAccess()
        );
        check(
            h,
            loaded instanceof CoalGeneratorBlockEntity && loaded != g,
            "NBT did not create Coal"
        );
        return (CoalGeneratorBlockEntity) loaded;
    }

    private static VisualPort port(VisualPortType type, MachineSide side, String name) {
        String prefix = type == VisualPortType.ENERGY ? "energy." : "item.";
        return new VisualPort(new VisualPortId(prefix + "coal_generator." + name), type, side);
    }

    private static VisualPort fe(MachineSide side, String name) {
        return port(VisualPortType.ENERGY, side, name);
    }

    private static VisualPort items(MachineSide side, String name) {
        return port(VisualPortType.ITEM, side, name);
    }

    private static Set<VisualPort> defaults() {
        return Set.of(fe(MachineSide.BACK, "back"), items(MachineSide.TOP, "top"));
    }

    private static Map<VisualSlotId, VisualVariantId> variant(String name) {
        return Map.of(new VisualSlotId("front"), new VisualVariantId(name));
    }

    private static void assertPorts(
        GameTestHelper h,
        List<VisualPort> actual,
        Set<VisualPort> expected
    )
    {
        check(
            h,
            actual != null &&
                actual.size() == expected.size() &&
                new HashSet<>(actual).equals(expected),
            "Visual ports: expected=" + expected + ", actual=" + actual
        );
    }

    private static void assertData(
        GameTestHelper h,
        CoalGeneratorBlockEntity g,
        String front,
        Set<VisualPort> ports
    )
    {
        var data = g.getModelData();
        check(
            h,
            variant(front).equals(data.get(MachineModelProperties.VISUAL_VARIANTS)),
            "Variant " + front
        );
        assertPorts(h, data.get(MachineModelProperties.VISUAL_PORTS), ports);
    }

    private static void frontProjection(GameTestHelper h) {
        withReady(
            h, g -> {
                assertData(h, g, "off", defaults());
                insert(h, ItemResource.of(Items.COAL), 6);
                tick(h, g);
                assertData(h, g, "running", defaults());
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE),
                    "TOP SERVICE"
                );
                var handler = requireItem(h, Direction.UP);
                try (Transaction tx = Transaction.openRoot()) {
                    equal(
                        h,
                        5,
                        handler.extract(0, ItemResource.of(Items.COAL), 5, tx),
                        "Extract unused fuel"
                    );
                    tx.commit();
                }
                tick(h, g);
                assertData(h, g, "low_fuel", defaults());
                check(
                    h,
                    g.changeRedstoneControlMode(RedstoneControlMode.WHEN_POWERED),
                    "Block production"
                );
                tick(h, g);
                equal(h, 1598, g.getBurnTime(), "Paused paid cycle");
                assertData(h, g, "off", defaults());
                h.succeed();
            }
        );
    }

    private static void allPortProjections(GameTestHelper h) {
        withReady(
            h, g -> {
                assertData(h, g, "off", defaults());
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable BACK"
                );
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED),
                    "Disable TOP"
                );
                assertData(h, g, "off", Set.of());
                for (MachineSide side : List.of(
                    MachineSide.BACK,
                    MachineSide.LEFT,
                    MachineSide.RIGHT,
                    MachineSide.TOP,
                    MachineSide.BOTTOM
                )) {
                    String name = side.name().toLowerCase(java.util.Locale.ROOT);
                    check(
                        h,
                        g.changeEnergyPortMode(side, EnergyPortMode.OUTPUT),
                        "Enable FE " + side
                    );
                    assertData(h, g, "off", Set.of(fe(side, name)));
                    check(h, g.changeItemPortMode(side, ItemPortMode.INPUT), "Enable Item " + side);
                    assertData(h, g, "off", Set.of(fe(side, name), items(side, name)));
                    check(h, g.changeItemPortMode(side, ItemPortMode.SERVICE), "SERVICE " + side);
                    assertData(h, g, "off", Set.of(fe(side, name), items(side, name)));
                    check(
                        h,
                        g.changeEnergyPortMode(side, EnergyPortMode.DISABLED),
                        "Disable FE " + side
                    );
                    assertData(h, g, "off", Set.of(items(side, name)));
                    check(
                        h,
                        g.changeItemPortMode(side, ItemPortMode.DISABLED),
                        "Disable Item " + side
                    );
                    assertData(h, g, "off", Set.of());
                }
                check(
                    h,
                    !g.changeEnergyPortMode(MachineSide.FRONT, EnergyPortMode.OUTPUT),
                    "FRONT FE accepted"
                );
                check(
                    h,
                    !g.changeItemPortMode(MachineSide.FRONT, ItemPortMode.INPUT),
                    "FRONT Item accepted"
                );
                assertData(h, g, "off", Set.of());
                h.succeed();
            }
        );
    }

    private static void immutableSnapshots(GameTestHelper h) {
        withReady(
            h, g -> {
                var data = g.getModelData();
                var variants =
                    Objects.requireNonNull(data.get(MachineModelProperties.VISUAL_VARIANTS));
                var ports = Objects.requireNonNull(data.get(MachineModelProperties.VISUAL_PORTS));
                unmodifiable(h, variants::clear, "Variants");
                unmodifiable(h, ports::clear, "Ports");
                assertData(h, g, "off", defaults());
                h.succeed();
            }
        );
    }

    private static void unmodifiable(GameTestHelper h, Runnable mutation, String name) {
        try {
            mutation.run();
        } catch (UnsupportedOperationException expected) {
            return;
        }
        h.fail(name + " snapshot is mutable");
    }

    private static void independentSnapshots(GameTestHelper h) {
        withReady(
            h, g -> {
                var before = g.getModelData();
                var oldVariants = before.get(MachineModelProperties.VISUAL_VARIANTS);
                var oldPorts = before.get(MachineModelProperties.VISUAL_PORTS);
                check(h, variant("off").equals(oldVariants), "Initial snapshot variant");
                assertPorts(h, oldPorts, defaults());
                insert(h, ItemResource.of(Items.COAL), 1);
                tick(h, g);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable BACK"
                );
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.TOP, EnergyPortMode.OUTPUT),
                    "Enable TOP FE"
                );
                assertData(
                    h,
                    g,
                    "low_fuel",
                    Set.of(fe(MachineSide.TOP, "top"), items(MachineSide.TOP, "top"))
                );
                check(h, variant("off").equals(oldVariants), "Old variant changed");
                assertPorts(h, oldPorts, defaults());
                h.succeed();
            }
        );
    }

    private static void detachedProjection(GameTestHelper h) {
        withReady(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 6);
                tick(h, g);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable BACK"
                );
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.LEFT, EnergyPortMode.OUTPUT),
                    "LEFT FE"
                );
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED),
                    "Disable TOP"
                );
                check(h, g.changeItemPortMode(MachineSide.LEFT, ItemPortMode.SERVICE), "LEFT Item");
                var restored = restore(h, g, snapshot(h, g));
                // Never install or open the clone: ModelData must not depend on runtime readiness.
                check(
                    h,
                    restored.getEnergyHandlerForSide(Direction.EAST) == null,
                    "Detached FE provided"
                );
                check(
                    h,
                    restored.getItemHandlerForSide(Direction.EAST) == null,
                    "Detached Item provided"
                );
                assertData(
                    h,
                    restored,
                    "running",
                    Set.of(fe(MachineSide.LEFT, "left"), items(MachineSide.LEFT, "left"))
                );
                h.succeed();
            }
        );
    }
}
