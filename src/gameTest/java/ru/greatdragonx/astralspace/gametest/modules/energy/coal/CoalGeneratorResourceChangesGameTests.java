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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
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
import ru.greatdragonx.astralspace.gametest.support.world.GameTestNeighborObserverBlock;
import ru.greatdragonx.astralspace.gametest.support.world.GameTestNeighborObserverBlock.NeighborObserver;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;

import java.lang.ref.Reference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Регрессии публикации ресурсных изменений и выпадения топлива реального Coal.
 * Наблюдает штатные neighborChanged и инвалидации NeoForge на сервере.
 * Сценарий закрытия runtime проверяет callbacks, а не физическую выгрузку чанка.
 */
public final class CoalGeneratorResourceChangesGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos OBSERVER_POS = new BlockPos(1, 1, 2);
    private static final Identifier ENVIRONMENT = id("coal_generator/resource_changes_environment");
    private static final Identifier STRUCTURE = id("gametest/empty_3x3x3");
    private static final Component FUEL_NAME = Component.literal("Regression fuel");

    static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("placement_neighbors", CoalGeneratorResourceChangesGameTests::placementNeighbors);
        add("energy_mode_publication", CoalGeneratorResourceChangesGameTests::energyModePublication);
        add("item_input_service_publication", CoalGeneratorResourceChangesGameTests::itemInputServicePublication);
        add("item_exposure_publication", CoalGeneratorResourceChangesGameTests::itemExposurePublication);
        add("quiet_noop_modes", CoalGeneratorResourceChangesGameTests::quietNoopModes);
        add("quiet_resource_and_front_changes", CoalGeneratorResourceChangesGameTests::quietResourceAndFrontChanges);
        add("drop_named_fuel", CoalGeneratorResourceChangesGameTests::dropNamedFuel);
        add("drop_with_disabled_item_ports", CoalGeneratorResourceChangesGameTests::dropWithDisabledItemPorts);
        add("drop_only_unpaid_fuel", CoalGeneratorResourceChangesGameTests::dropOnlyUnpaidFuel);
        add("repeated_pre_remove_no_duplicate", CoalGeneratorResourceChangesGameTests::repeatedPreRemoveNoDuplicate);
        add("close_reopen_keeps_fuel", CoalGeneratorResourceChangesGameTests::closeReopenKeepsFuel);
    }

    private CoalGeneratorResourceChangesGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/resource_changes/" + name;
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
                    entry.function().getKey(), new TestData<>(
                    environment, STRUCTURE, 100, 0, true, Rotation.NONE, false, 1, 1, false
                ))
            );
        }
    }

    private static void placementNeighbors(GameTestHelper h) {
        NeighborObserver observer = GameTestNeighborObserverBlock.place(h, OBSERVER_POS);
        List<Block> control = new ArrayList<>();
        observer.observe(control::add);
        // Контроль: без UPDATE_NEIGHBORS установка обычного блока не должна
        // сама по себе удовлетворять проверку neighborChanged.
        check(h, h.getLevel().setBlock(at(h), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS),
            "Control placement failed");
        check(h, h.getLevel().setBlock(at(h), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS),
            "Control removal failed");
        observer.disarm();
        check(h, control.isEmpty(), "Control placement sent neighbor notifications: " + control);

        List<Boolean> states = new ArrayList<>();
        observer.observe(source -> {
            if (source != EnergyBlocks.COAL_GENERATOR.get()) return;
            states.add(h.getLevel().getBlockEntity(at(h)) instanceof CoalGeneratorBlockEntity &&
                energy(h) != null && item(h) != null);
        });
        try {
            check(h, h.getLevel().setBlock(
                at(h), EnergyBlocks.COAL_GENERATOR.get().defaultBlockState()
                    .setValue(CoalGeneratorBlock.FACING, Direction.NORTH), Block.UPDATE_CLIENTS
            ), "Coal placement failed");
        } catch (RuntimeException | Error failure) {
            observer.disarm();
            throw failure;
        }
        h.runAfterDelay(2, () -> {
            observer.disarm();
            check(h, states.equals(List.of(true)), "Expected one notification with both resources ready: " + states);
            requireEnergy(h);
            requireItem(h);
            h.succeed();
        });
    }

    private static void energyModePublication(GameTestHelper h) {
        withObserved(h, f -> {
            EnergyHandler held = requireEnergy(h);
            f.observe(() -> check(h, energy(h) == null, "FE still exposed during notification"));
            check(h, f.g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED), "Disable FE");
            f.expect("cap", "neighbor");
            f.observe(() -> check(h, energy(h) == held, "FE binding not restored during notification"));
            check(h, f.g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.OUTPUT), "Enable FE");
            f.expect("cap", "neighbor");
        });
    }

    private static void itemInputServicePublication(GameTestHelper h) {
        withObserved(h, f -> {
            var held = requireItem(h);
            f.observe(() -> {
                check(h, item(h) == held, "Item binding replaced during SERVICE notification");
                check(h, f.g.getItemPortMode(MachineSide.TOP) == ItemPortMode.SERVICE, "SERVICE not visible");
            });
            check(h, f.g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE), "Set SERVICE");
            f.expect("neighbor");
            f.observe(() -> {
                check(h, item(h) == held, "Item binding replaced during INPUT notification");
                check(h, f.g.getItemPortMode(MachineSide.TOP) == ItemPortMode.INPUT, "INPUT not visible");
            });
            check(h, f.g.changeItemPortMode(MachineSide.TOP, ItemPortMode.INPUT), "Set INPUT");
            f.expect("neighbor");
        });
    }

    private static void itemExposurePublication(GameTestHelper h) {
        withObserved(h, f -> {
            var held = requireItem(h);
            for (ItemPortMode active : List.of(ItemPortMode.INPUT, ItemPortMode.SERVICE)) {
                if (f.g.getItemPortMode(MachineSide.TOP) != active) {
                    check(h, f.g.changeItemPortMode(MachineSide.TOP, active), "Set active mode");
                }
                f.observe(() -> check(h, item(h) == null, "Item exposed during disable notification"));
                check(h, f.g.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED), "Disable Item");
                f.expect("cap", "neighbor");
                f.observe(() -> check(h, item(h) == held, "Item binding not restored during notification"));
                check(h, f.g.changeItemPortMode(MachineSide.TOP, active), "Enable Item");
                f.expect("cap", "neighbor");
            }
        });
    }

    private static void quietNoopModes(GameTestHelper h) {
        withObserved(h, f -> {
            f.observe(() -> {});
            check(h, !f.g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.OUTPUT), "Repeated FE mode accepted");
            check(h, !f.g.changeItemPortMode(MachineSide.TOP, ItemPortMode.INPUT), "Repeated Item mode accepted");
            check(h, !f.g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.INPUT), "Forbidden FE mode accepted");
            check(h, !f.g.changeItemPortMode(MachineSide.TOP, ItemPortMode.OUTPUT), "Forbidden Item mode accepted");
            check(h, !f.g.changeItemPortMode(MachineSide.FRONT, ItemPortMode.INPUT), "FRONT Item mode accepted");
            f.expect();
        });
    }

    private static void quietResourceAndFrontChanges(GameTestHelper h) {
        withObserved(h, f -> {
            f.observe(() -> {});
            var handler = requireItem(h);
            try (Transaction tx = Transaction.openRoot()) {
                equal(h, 2, handler.insert(0, fuel(), 2, tx), "Rolled-back fuel insertion");
            }
            equal(h, 0, handler.getAmountAsLong(0), "Fuel rollback");
            insert(h, 3);
            check(h, f.g.getFrontState() == CoalGeneratorFrontState.OFF, "Initial front");
            tick(h, f.g);
            equal(h, 40, f.g.getStoredEnergy(), "Produced FE");
            equal(h, 2, handler.getAmountAsLong(0), "Unused fuel");
            check(h, f.g.getFrontState() == CoalGeneratorFrontState.RUNNING_LOW_FUEL, "Front did not change");
            try (Transaction tx = Transaction.openRoot()) {
                equal(h, 20, requireEnergy(h).extract(20, tx), "Committed FE extraction");
                tx.commit();
            }
            equal(h, 20, f.g.getStoredEnergy(), "Remaining FE");
            f.expect();
        });
    }

    private static void dropNamedFuel(GameTestHelper h) {
        withReady(h, g -> {
            noFuelDrops(h);
            insert(h, 37);
            destroy(h, g);
            assertFuelDrops(h, 37);
            h.succeed();
        });
    }

    private static void dropWithDisabledItemPorts(GameTestHelper h) {
        withReady(h, g -> {
            noFuelDrops(h);
            insert(h, 9);
            check(h, g.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED), "Disable last Item port");
            for (Direction side : Direction.values()) {
                check(h, h.getLevel().getCapability(Capabilities.Item.BLOCK, at(h), side) == null,
                    "Unexpected Item exposure: " + side);
            }
            destroy(h, g);
            assertFuelDrops(h, 9);
            h.succeed();
        });
    }

    private static void dropOnlyUnpaidFuel(GameTestHelper h) {
        withReady(h, g -> {
            noFuelDrops(h);
            insert(h, 5);
            tick(h, g);
            equal(h, 1599, g.getBurnTime(), "Paid cycle remaining");
            equal(h, 4, requireItem(h).getAmountAsLong(0), "Unpaid fuel");
            destroy(h, g);
            assertFuelDrops(h, 4);
            h.succeed();
        });
    }

    private static void repeatedPreRemoveNoDuplicate(GameTestHelper h) {
        withReady(h, g -> {
            noFuelDrops(h);
            insert(h, 7);
            // Явно вызываем штатный callback до удаления, пока серверный
            // контекст существует: повторный вызов не должен создать дубликат.
            g.preRemoveSideEffects(at(h), g.getBlockState());
            assertFuelDrops(h, 7);
            equal(h, 0, requireItem(h).getAmountAsLong(0), "Slot not cleared before drop");
            g.preRemoveSideEffects(at(h), g.getBlockState());
            assertFuelDrops(h, 7);
            destroy(h, g);
            assertFuelDrops(h, 7);
            h.succeed();
        });
    }

    private static void closeReopenKeepsFuel(GameTestHelper h) {
        withReady(h, g -> {
            noFuelDrops(h);
            insert(h, 12);
            var old = requireItem(h);
            g.onChunkUnloaded();
            check(h, item(h) == null && energy(h) == null, "Closed runtime still exposed");
            equal(h, 0, old.size(), "Old binding still valid");
            noFuelDrops(h);
            g.onLoad();
            var fresh = requireItem(h);
            check(h, fresh != old, "Old binding reused");
            equal(h, 12, fresh.getAmountAsLong(0), "Fuel lost on reopen");
            check(h, fresh.getResource(0).equals(fuel()), "Fuel components lost on reopen");
            requireEnergy(h);
            noFuelDrops(h);
            h.succeed();
        });
    }

    private static BlockPos at(GameTestHelper h) {return h.absolutePos(POS);}

    private static void withReady(GameTestHelper h, Consumer<CoalGeneratorBlockEntity> body) {
        h.setBlock(POS, EnergyBlocks.COAL_GENERATOR.get().defaultBlockState()
            .setValue(CoalGeneratorBlock.FACING, Direction.NORTH));
        CoalGeneratorBlockEntity g = h.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
        h.runAfterDelay(2, () -> {
            check(h, h.getLevel().getBlockEntity(at(h)) == g, "Owner replaced");
            requireEnergy(h);
            requireItem(h);
            body.accept(g);
        });
    }

    private static void withObserved(GameTestHelper h, Consumer<Observation> body) {
        NeighborObserver observer = GameTestNeighborObserverBlock.place(h, OBSERVER_POS);
        withReady(h, g -> {
            Observation f = new Observation(h, g, observer);
            try {
                body.accept(f);
            } finally {
                f.close();
            }
            h.succeed();
        });
    }

    private static final class Observation {
        final GameTestHelper h;
        final CoalGeneratorBlockEntity g;
        final NeighborObserver observer;
        final List<String> events = new ArrayList<>();
        final ICapabilityInvalidationListener listener;
        boolean active = true;

        Observation(GameTestHelper h, CoalGeneratorBlockEntity g, NeighborObserver observer) {
            this.h = h;
            this.g = g;
            this.observer = observer;
            listener = () -> {
                if (!active) return false;
                events.add("cap");
                return true;
            };
            h.getLevel().registerCapabilityListener(at(h), listener);
        }

        void observe(Runnable checkState) {
            events.clear();
            observer.observe(source -> {
                if (source != EnergyBlocks.COAL_GENERATOR.get()) return;
                events.add("neighbor");
                checkState.run();
            });
        }

        void expect(String... expected) {
            check(h, events.equals(List.of(expected)), "Publication order: expected=" + List.of(expected) + ", actual=" + events);
            observer.disarm();
        }

        void close() {
            observer.disarm();
            active = false;
            Reference.reachabilityFence(listener);
        }
    }

    private static EnergyHandler energy(GameTestHelper h) {
        return h.getLevel().getCapability(Capabilities.Energy.BLOCK, at(h), Direction.SOUTH);
    }

    private static ResourceHandler<ItemResource> item(GameTestHelper h) {
        return h.getLevel().getCapability(Capabilities.Item.BLOCK, at(h), Direction.UP);
    }

    private static EnergyHandler requireEnergy(GameTestHelper h) {
        EnergyHandler result = energy(h);
        if (result == null) throw new IllegalStateException("Missing BACK FE capability");
        return result;
    }

    private static ResourceHandler<ItemResource> requireItem(GameTestHelper h) {
        var result = item(h);
        if (result == null) throw new IllegalStateException("Missing TOP Item capability");
        return result;
    }

    private static ItemResource fuel() {
        return ItemResource.of(Items.COAL).with(DataComponents.CUSTOM_NAME, FUEL_NAME);
    }

    private static void insert(GameTestHelper h, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            equal(h, amount, requireItem(h).insert(0, fuel(), amount, tx), "Fuel insertion");
            tx.commit();
        }
    }

    private static void tick(GameTestHelper h, CoalGeneratorBlockEntity g) {
        CoalGeneratorBlockEntity.serverTick(h.getLevel(), g.getBlockPos(), g.getBlockState(), g);
    }

    private static void destroy(GameTestHelper h, CoalGeneratorBlockEntity g) {
        check(h, h.getLevel().destroyBlock(at(h), true), "Block destruction failed");
        check(h, g.isRemoved() && h.getLevel().getBlockState(at(h)).isAir(), "Coal not removed");
    }

    private static List<ItemEntity> fuelDrops(GameTestHelper h) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at(h)).inflate(0.5),
            entity -> entity.getItem().is(Items.COAL));
    }

    private static void noFuelDrops(GameTestHelper h) {
        check(h, fuelDrops(h).isEmpty(), "Unexpected coal entities");
    }

    private static void assertFuelDrops(GameTestHelper h, int expectedCount) {
        ItemStack expected = new ItemStack(Items.COAL);
        expected.set(DataComponents.CUSTOM_NAME, FUEL_NAME);
        int count = 0;
        for (ItemEntity entity : fuelDrops(h)) {
            ItemStack stack = entity.getItem();
            check(h, ItemStack.isSameItemSameComponents(expected, stack), "Dropped fuel lost components");
            count += stack.getCount();
        }
        equal(h, expectedCount, count, "Dropped fuel count");
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }
}
