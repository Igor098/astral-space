package ru.greatdragonx.astralspace.gametest.modules.energy.coal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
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
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Интеграционные проверки ориентации, замены владельца и NBT реального Coal.
 * Round-trip с установкой новой BE не является физической выгрузкой чанка.
 */
public final class CoalGeneratorLifecycleGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Identifier ENVIRONMENT = id("coal_generator/lifecycle_environment");
    private static final Identifier STRUCTURE = id("gametest/empty_3x3x3");

    static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("four_facings", CoalGeneratorLifecycleGameTests::fourFacings);
        add("disabled_rotation", CoalGeneratorLifecycleGameTests::disabledRotation);
        add("replace_owner", CoalGeneratorLifecycleGameTests::replaceOwner);
        add("nbt_round_trip_and_resume", CoalGeneratorLifecycleGameTests::roundTrip);
        add("invalid_cycle_nbt", CoalGeneratorLifecycleGameTests::invalidCycle);
        add("invalid_front_nbt", CoalGeneratorLifecycleGameTests::invalidFront);
    }

    private CoalGeneratorLifecycleGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/lifecycle/" + name;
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

    private static ItemResource fuel() {
        return ItemResource.of(Items.COAL).with(
            DataComponents.CUSTOM_NAME,
            Component.literal("Saved Coal")
        );
    }

    private static void rotate(GameTestHelper h, CoalGeneratorBlockEntity g, Direction facing) {
        h.setBlock(POS, g.getBlockState().setValue(CoalGeneratorBlock.FACING, facing));
        check(h, h.getLevel().getBlockEntity(h.absolutePos(POS)) == g, "Rotation replaced owner");
        check(h, g.getBlockState().getValue(CoalGeneratorBlock.FACING) == facing, "Wrong FACING");
    }

    private static void revoked(
        GameTestHelper h,
        EnergyHandler fe,
        ResourceHandler<ItemResource> items
    )
    {
        equal(h, 0, fe.getAmountAsLong(), "Revoked FE amount");
        equal(h, 0, fe.getCapacityAsLong(), "Revoked FE capacity");
        equal(h, 0, items.size(), "Revoked Item size");
        equal(h, 0, items.getAmountAsLong(0), "Revoked Item amount");
        check(h, ItemResource.EMPTY.equals(items.getResource(0)), "Revoked Item resource");
        try (Transaction tx = Transaction.openRoot()) {
            equal(h, 0, fe.extract(1, tx), "Revoked FE extraction");
            equal(h, 0, fe.insert(1, tx), "Revoked FE insertion");
            equal(h, 0, items.extract(0, fuel(), 1, tx), "Revoked Item extraction");
            equal(h, 0, items.insert(0, fuel(), 1, tx), "Revoked Item insertion");
            tx.commit();
        }
    }

    private static void fourFacings(GameTestHelper h) {
        withReady(
            h, g -> {
                insert(h, fuel(), 3);
                tick(h, g);
                check(
                    h,
                    g.changeItemPortMode(MachineSide.BACK, ItemPortMode.SERVICE),
                    "BACK SERVICE"
                );
                var vertical = requireItem(h, Direction.UP);
                Direction oldSide = Direction.SOUTH;
                EnergyHandler oldFe = requireEnergy(h, oldSide);
                var oldItem = requireItem(h, oldSide);
                for (Direction facing : List.of(
                    Direction.EAST,
                    Direction.SOUTH,
                    Direction.WEST,
                    Direction.NORTH
                )) {
                    rotate(h, g, facing);
                    Direction back = facing.getOpposite();
                    revoked(h, oldFe, oldItem);
                    check(
                        h,
                        energy(h, oldSide) == null && item(h, oldSide) == null,
                        "Old side exposed"
                    );
                    check(h, energy(h, facing) == null && item(h, facing) == null, "FRONT exposed");
                    var freshFe = requireEnergy(h, back);
                    var freshItem = requireItem(h, back);
                    check(h, freshFe != oldFe && freshItem != oldItem, "Old binding reused");
                    check(
                        h,
                        requireItem(h, Direction.UP) == vertical,
                        "TOP binding replaced on rotation"
                    );
                    equal(h, 40, freshFe.getAmountAsLong(), "Rotation lost FE");
                    equal(h, 2, freshItem.getAmountAsLong(0), "Rotation lost fuel");
                    check(h, fuel().equals(freshItem.getResource(0)), "Rotation lost components");
                    check(
                        h,
                        g.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.OUTPUT &&
                            g.getItemPortMode(MachineSide.BACK) == ItemPortMode.SERVICE,
                        "Logical modes changed"
                    );
                    oldSide = back;
                    oldFe = freshFe;
                    oldItem = freshItem;
                }
                equal(h, 1599, g.getBurnTime(), "Rotation changed paid cycle");
                h.succeed();
            }
        );
    }

    private static void disabledRotation(GameTestHelper h) {
        withReady(
            h, g -> {
                insert(h, fuel(), 2);
                tick(h, g);
                check(h, g.changeItemPortMode(MachineSide.BACK, ItemPortMode.INPUT), "BACK INPUT");
                var fe = requireEnergy(h, Direction.SOUTH);
                var items = requireItem(h, Direction.SOUTH);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable FE"
                );
                check(
                    h,
                    g.changeItemPortMode(MachineSide.BACK, ItemPortMode.DISABLED),
                    "Disable Item"
                );
                rotate(h, g, Direction.EAST);
                revoked(h, fe, items);
                rotate(h, g, Direction.NORTH);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.OUTPUT),
                    "Enable FE"
                );
                check(
                    h,
                    g.changeItemPortMode(MachineSide.BACK, ItemPortMode.SERVICE),
                    "Enable Item"
                );
                check(
                    h,
                    requireEnergy(h, Direction.SOUTH) != fe &&
                        requireItem(h, Direction.SOUTH) != items,
                    "Disabled binding resurrected"
                );
                revoked(h, fe, items);
                equal(h, 40, g.getStoredEnergy(), "FE lost");
                equal(h, 1, requireItem(h, Direction.SOUTH).getAmountAsLong(0), "Fuel lost");
                h.succeed();
            }
        );
    }

    private static void replaceOwner(GameTestHelper h) {
        withReady(
            h, old -> {
                insert(h, fuel(), 3);
                tick(h, old);
                var fe = requireEnergy(h, Direction.SOUTH);
                var items = requireItem(h, Direction.UP);
                h.setBlock(POS, Blocks.AIR);
                check(h, old.isRemoved(), "Old owner not removed");
                revoked(h, fe, items);
                check(
                    h,
                    energy(h, Direction.SOUTH) == null && item(h, Direction.UP) == null,
                    "Removed owner exposed"
                );
                var fresh = place(h);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            fresh != old &&
                                h.getLevel().getBlockEntity(h.absolutePos(POS)) == fresh,
                            "Replacement owner missing"
                        );
                        check(
                            h,
                            requireEnergy(h, Direction.SOUTH) != fe &&
                                requireItem(h, Direction.UP) != items,
                            "Replacement reused endpoints"
                        );
                        equal(h, 0, fresh.getStoredEnergy(), "Replacement inherited FE");
                        equal(h, 0, fresh.getBurnTime(), "Replacement inherited cycle");
                        equal(
                            h,
                            0,
                            requireItem(h, Direction.UP).getAmountAsLong(0),
                            "Replacement inherited fuel"
                        );
                        revoked(h, fe, items);
                        equal(h, 40, old.getStoredEnergy(), "Stale FE changed");
                        equal(h, 1599, old.getBurnTime(), "Stale cycle changed");
                        h.succeed();
                    }
                );
            }
        );
    }

    private static void roundTrip(GameTestHelper h) {
        withReady(
            h, old -> {
                insert(h, fuel(), 6);
                tick(h, old);
                check(
                    h,
                    old.getFrontState() == CoalGeneratorFrontState.RUNNING_NORMAL,
                    "Initial front"
                );
                var staleFe = requireEnergy(h, Direction.SOUTH);
                var staleItem = requireItem(h, Direction.UP);
                check(
                    h,
                    old.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable BACK"
                );
                check(
                    h,
                    old.changeEnergyPortMode(MachineSide.LEFT, EnergyPortMode.OUTPUT),
                    "Enable LEFT"
                );
                check(
                    h,
                    old.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED),
                    "Disable TOP"
                );
                check(
                    h,
                    old.changeItemPortMode(MachineSide.LEFT, ItemPortMode.SERVICE),
                    "Enable LEFT SERVICE"
                );
                check(
                    h,
                    old.changeItemPortMode(MachineSide.BOTTOM, ItemPortMode.INPUT),
                    "Enable BOTTOM INPUT"
                );
                // Pause automatic production while the restored owner is installed and opens its runtime.
                check(
                    h,
                    old.changeRedstoneControlMode(RedstoneControlMode.WHEN_POWERED),
                    "Redstone mode"
                );
                CompoundTag tag = snapshot(h, old);
                check(
                    h,
                    tag.get("energy") instanceof CompoundTag &&
                        tag.get("energy_ports") instanceof CompoundTag &&
                        tag.get("item_storage") instanceof CompoundTag &&
                        tag.get("item_ports") instanceof CompoundTag,
                    "Missing resource sections"
                );
                for (String key : List.of("energy_ports", "item_ports")) {
                    CompoundTag ports = tag.getCompoundOrEmpty(key);
                    check(
                        h,
                        IntTag.valueOf(1).equals(ports.get("version")) &&
                            ports.get("modes") instanceof CompoundTag,
                        "Invalid port configuration section: " + key
                    );
                }
                CompoundTag cycle = tag.getCompoundOrEmpty("generation_process").getCompoundOrEmpty(
                    "fuel_cycle");
                equal(h, 1599, cycle.getIntOr("remaining_ticks", -1), "Saved remaining ticks");
                equal(h, 1600, cycle.getIntOr("total_ticks", -1), "Saved total ticks");
                check(
                    h,
                    "RUNNING_NORMAL".equals(tag.getStringOr("front_state", "")),
                    "Saved front name"
                );
                check(
                    h,
                    "WHEN_POWERED".equals(tag.getStringOr("redstone_control_mode", "")),
                    "Saved redstone"
                );
                for (String legacy : List.of(
                    "energyStored",
                    "burnTime",
                    "burnDuration",
                    "fuelInventory",
                    "redstoneControlMode",
                    "outputMask",
                    "output_mask"
                )) {
                    check(h, !tag.contains(legacy), "Legacy field saved: " + legacy);
                }
                var restored = restore(h, old, tag);
                equal(h, 40, restored.getStoredEnergy(), "Detached restored FE");
                equal(h, 1599, restored.getBurnTime(), "Detached restored cycle");
                equal(h, 1600, restored.getBurnDuration(), "Detached restored duration");
                check(
                    h,
                    restored.getFrontState() == CoalGeneratorFrontState.RUNNING_NORMAL,
                    "Detached front"
                );
                check(
                    h,
                    restored.getRedstoneControlMode() == RedstoneControlMode.WHEN_POWERED,
                    "Restored redstone"
                );
                for (MachineSide side : MachineSide.values()) {
                    check(
                        h,
                        restored.getEnergyPortMode(side) == old.getEnergyPortMode(side),
                        "Restored FE mode " + side
                    );
                    check(
                        h,
                        restored.getItemPortMode(side) == old.getItemPortMode(side),
                        "Restored Item mode " + side
                    );
                }
                h.setBlock(POS, Blocks.AIR);
                revoked(h, staleFe, staleItem);
                h.setBlock(POS, restored.getBlockState());
                h.getLevel().setBlockEntity(restored);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            h.getLevel().getBlockEntity(h.absolutePos(POS)) == restored,
                            "Restored owner not installed"
                        );
                        var fe = requireEnergy(h, Direction.EAST);
                        var items = requireItem(h, Direction.EAST);
                        requireItem(h, Direction.DOWN);
                        check(
                            h,
                            energy(h, Direction.SOUTH) == null && item(h, Direction.UP) == null,
                            "Disabled ports restored active"
                        );
                        equal(h, 40, fe.getAmountAsLong(), "Installed FE");
                        equal(h, 5, items.getAmountAsLong(0), "Installed fuel");
                        check(
                            h,
                            fuel().equals(items.getResource(0)),
                            "Restored fuel lost components"
                        );
                        equal(h, 1599, restored.getBurnTime(), "Blocked cycle advanced");
                        check(
                            h,
                            restored.isRedstoneBlockingOperation(),
                            "Restored redstone did not block"
                        );
                        revoked(h, staleFe, staleItem);
                        check(
                            h,
                            restored.changeRedstoneControlMode(RedstoneControlMode.IGNORE),
                            "Resume mode"
                        );
                        tick(h, restored);
                        equal(h, 80, restored.getStoredEnergy(), "Resume FE");
                        equal(h, 1598, restored.getBurnTime(), "Paid cycle did not resume");
                        equal(h, 1600, restored.getBurnDuration(), "Duration changed");
                        equal(h, 5, items.getAmountAsLong(0), "Resume charged another fuel");
                        check(
                            h,
                            restored.getFrontState() == CoalGeneratorFrontState.RUNNING_NORMAL,
                            "Resumed front"
                        );
                        h.succeed();
                    }
                );
            }
        );
    }

    private static void invalidCycle(GameTestHelper h) {
        withReady(
            h, g -> {
                insert(h, fuel(), 1);
                tick(h, g);
                for (int[] values : List.of(
                    new int[]{-1, 1600},
                    new int[]{1601, 1600},
                    new int[]{0, -1}
                )) {
                    var tag = snapshot(h, g);
                    var process = tag.getCompoundOrEmpty("generation_process");
                    var cycle = process.getCompoundOrEmpty("fuel_cycle");
                    cycle.putInt("remaining_ticks", values[0]);
                    cycle.putInt("total_ticks", values[1]);
                    process.put("fuel_cycle", cycle);
                    tag.put("generation_process", process);
                    var loaded = restore(h, g, tag);
                    equal(h, 0, loaded.getBurnTime(), "Invalid remaining ticks");
                    equal(h, 0, loaded.getBurnDuration(), "Invalid duration");
                    equal(h, 40, loaded.getStoredEnergy(), "Invalid cycle corrupted FE");
                }
                h.succeed();
            }
        );
    }

    private static void invalidFront(GameTestHelper h) {
        withReady(
            h, g -> {
                insert(h, fuel(), 1);
                tick(h, g);
                check(
                    h,
                    g.getFrontState() == CoalGeneratorFrontState.RUNNING_LOW_FUEL,
                    "Initial front"
                );
                List<Consumer<CompoundTag>> edits = List.of(
                    tag -> tag.remove("front_state"),
                    tag -> tag.putInt("front_state", 1),
                    tag -> tag.putString("front_state", "UNKNOWN")
                );
                for (var edit : edits) {
                    var tag = snapshot(h, g);
                    edit.accept(tag);
                    var loaded = restore(h, g, tag);
                    check(
                        h,
                        loaded.getFrontState() == CoalGeneratorFrontState.OFF,
                        "Invalid front did not fall back"
                    );
                    equal(h, 1599, loaded.getBurnTime(), "Invalid front corrupted cycle");
                    equal(h, 40, loaded.getStoredEnergy(), "Invalid front corrupted FE");
                }
                h.succeed();
            }
        );
    }
}
