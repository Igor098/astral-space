package ru.greatdragonx.astralspace.gametest.modules.energy.coal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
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
import ru.greatdragonx.astralspace.gametest.support.energy.GameTestEnergySink;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Проверяет интеграцию реального Coal Generator Mk I с топливным циклом,
 * серверным производством, редстоуном и энергетическим выходом.
 *
 * <p>Точные границы цикла и буфера проверяются явным вызовом серверного
 * тикера без ожидания игровых тиков. Такие вызовы не продвигают gameTime
 * и не сбрасывают общий бюджет выдачи FE. Отдельный сценарий проверяет
 * автоматический тик установленного блока.</p>
 */
public final class CoalGeneratorProductionGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos BACK_SINK = new BlockPos(1, 1, 2);
    private static final BlockPos LEFT_SINK = new BlockPos(2, 1, 1);
    private static final BlockPos SIGNAL = new BlockPos(0, 1, 1);
    private static final Identifier ENVIRONMENT = id("coal_generator/production_environment");
    private static final Identifier STRUCTURE = id("gametest/empty_3x3x3");

    // Значения спецификации, а не значения констант проверяемого класса.
    private static final int CAPACITY = 40_000;
    private static final int GENERATION = 40;
    private static final int OUTPUT_LIMIT = 80;
    private static final int COAL_TICKS = 1_600;
    private static final int STICK_TICKS = 100;
    private static final int FILL_TICKS = CAPACITY / GENERATION;

    static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("empty_fuel", CoalGeneratorProductionGameTests::emptyFuel);
        add("exact_cycle_and_restart", CoalGeneratorProductionGameTests::exactCycleAndRestart);
        add("full_buffer_no_new_fuel", CoalGeneratorProductionGameTests::fullBufferNoNewFuel);
        add("free_space_39_and_40", CoalGeneratorProductionGameTests::freeSpace39And40);
        add("front_threshold_8000_and_7999", CoalGeneratorProductionGameTests::frontThreshold);
        add("service_keeps_paid_cycle", CoalGeneratorProductionGameTests::serviceKeepsPaidCycle);
        add("redstone_pause_and_resume", CoalGeneratorProductionGameTests::redstonePauseAndResume);
        add("redstone_push_pull_shared_budget", CoalGeneratorProductionGameTests::redstonePushPull);
        add("second_push_delivers_new_energy", CoalGeneratorProductionGameTests::secondPush);
        add("first_push_resumes_full_buffer", CoalGeneratorProductionGameTests::firstPushResumes);
        add("two_outputs_share_limit", CoalGeneratorProductionGameTests::twoOutputsShareLimit);
        add("all_outputs_disabled", CoalGeneratorProductionGameTests::allOutputsDisabled);
        add("automatic_block_ticker", CoalGeneratorProductionGameTests::automaticBlockTicker);
    }

    private CoalGeneratorProductionGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/production/" + name;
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

    private static void withReadyGenerator(
        GameTestHelper h,
        Consumer<CoalGeneratorBlockEntity> body
    )
    {
        h.setBlock(
            POS,
            EnergyBlocks.COAL_GENERATOR.get()
                .defaultBlockState()
                .setValue(CoalGeneratorBlock.FACING, Direction.NORTH)
        );
        CoalGeneratorBlockEntity g = h.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
        // Runtime открывается штатным lifecycle, без ручного onLoad().
        h.runAfterDelay(
            2, () -> {
                check(
                    h,
                    h.getLevel().getBlockEntity(h.absolutePos(POS)) == g,
                    "Generator was replaced unexpectedly"
                );
                item(h);
                energy(h);
                equal(h, 0, g.getStoredEnergy(), "Initial stored FE");
                equal(h, 0, g.getBurnTime(), "Initial burn time");
                equal(h, 0, item(h).getAmountAsLong(0), "Initial fuel slot");
                body.accept(g);
            }
        );
    }

    private static ResourceHandler<ItemResource> item(GameTestHelper h) {
        ResourceHandler<ItemResource> handler = h.getLevel().getCapability(
            Capabilities.Item.BLOCK,
            h.absolutePos(POS),
            Direction.UP
        );
        if (handler == null) throw new IllegalStateException("Missing Coal TOP Item capability");
        return handler;
    }

    private static EnergyHandler energy(GameTestHelper h) {
        EnergyHandler handler = h.getLevel().getCapability(
            Capabilities.Energy.BLOCK,
            h.absolutePos(POS),
            Direction.SOUTH
        );
        if (handler == null) throw new IllegalStateException("Missing Coal BACK Energy capability");
        return handler;
    }

    private static void insert(GameTestHelper h, ItemResource resource, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            equal(h, amount, item(h).insert(0, resource, amount, tx), "Fuel insertion");
            tx.commit();
        }
    }

    private static int pull(EnergyHandler handler, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static void ticks(GameTestHelper h, CoalGeneratorBlockEntity g, int count) {
        for (int i = 0; i < count; i++) {
            CoalGeneratorBlockEntity.serverTick(
                h.getLevel(),
                g.getBlockPos(),
                g.getBlockState(),
                g
            );
        }
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void state(
        GameTestHelper h,
        CoalGeneratorBlockEntity g,
        long stored,
        int remaining,
        int duration,
        int rate,
        CoalGeneratorFrontState front
    )
    {
        equal(h, stored, g.getStoredEnergy(), "Stored FE");
        equal(h, remaining, g.getBurnTime(), "Remaining fuel ticks");
        equal(h, duration, g.getBurnDuration(), "Fuel cycle duration");
        equal(h, rate, g.getCurrentProductionRate(), "Production rate");
        check(h, g.isProducingEnergy() == (rate > 0), "isProducingEnergy disagrees with rate");
        check(
            h,
            g.getFrontState() == front,
            "Front state: expected=" + front + ", actual=" + g.getFrontState()
        );
    }

    private static void mode(GameTestHelper h, CoalGeneratorBlockEntity g, RedstoneControlMode mode)
    {
        boolean changed = g.getRedstoneControlMode() != mode;
        check(
            h,
            g.changeRedstoneControlMode(mode) == changed,
            "Unexpected redstone mode change result"
        );
        check(h, g.getRedstoneControlMode() == mode, "Unexpected redstone mode");
    }

    private static void signal(GameTestHelper h, CoalGeneratorBlockEntity g, boolean powered) {
        h.setBlock(SIGNAL, powered ? Blocks.REDSTONE_BLOCK : Blocks.AIR);
        check(h, g.hasRedstoneSignal() == powered, "Real redstone signal mismatch");
    }

    private static GameTestEnergySink sink(GameTestHelper h) {
        GameTestEnergySink sink = GameTestEnergySink.place(h, BACK_SINK, 10_000);
        check(
            h,
            h.getLevel()
                .getCapability(
                    Capabilities.Energy.BLOCK,
                    h.absolutePos(BACK_SINK),
                    Direction.NORTH
                ) == sink,
            "Receiver capability missing"
        );
        return sink;
    }

    private static void emptyFuel(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                ticks(h, g, 3);
                state(h, g, 0, 0, 0, 0, CoalGeneratorFrontState.OFF);
                equal(h, 0, item(h).getAmountAsLong(0), "Empty fuel slot");
                h.succeed();
            }
        );
    }

    private static void exactCycleAndRestart(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.STICK), 2);
                ticks(h, g, STICK_TICKS - 1);
                state(
                    h,
                    g,
                    (STICK_TICKS - 1L) * GENERATION,
                    1,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "Second fuel not consumed early");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    STICK_TICKS * GENERATION,
                    0,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "No new fuel on last paid tick");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    (STICK_TICKS + 1L) * GENERATION,
                    STICK_TICKS - 1,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 0, item(h).getAmountAsLong(0), "Second cycle consumed exactly one stick");
                ticks(h, g, STICK_TICKS - 1);
                state(
                    h,
                    g,
                    2L * STICK_TICKS * GENERATION,
                    0,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    2L * STICK_TICKS * GENERATION,
                    0,
                    STICK_TICKS,
                    0,
                    CoalGeneratorFrontState.OFF
                );
                h.succeed();
            }
        );
    }

    private static void fullBufferNoNewFuel(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                // Десять циклов по 100 тиков заполняют буфер точно; один stick остаётся.
                insert(h, ItemResource.of(Items.STICK), FILL_TICKS / STICK_TICKS + 1);
                ticks(h, g, FILL_TICKS);
                state(
                    h,
                    g,
                    CAPACITY,
                    0,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "Spare fuel at exact buffer capacity");
                ticks(h, g, 3);
                state(h, g, CAPACITY, 0, STICK_TICKS, 0, CoalGeneratorFrontState.OFF);
                equal(h, 1, item(h).getAmountAsLong(0), "Full buffer must not consume fuel");
                equal(
                    h,
                    GENERATION,
                    pull(energy(h), GENERATION),
                    "Free exactly one production portion"
                );
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    CAPACITY,
                    STICK_TICKS - 1,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(
                    h,
                    0,
                    item(h).getAmountAsLong(0),
                    "New cycle starts only when space is available"
                );
                h.succeed();
            }
        );
    }

    private static void freeSpace39And40(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 2);
                ticks(h, g, FILL_TICKS);
                int remaining = COAL_TICKS - FILL_TICKS;
                state(
                    h,
                    g,
                    CAPACITY,
                    remaining,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                ticks(h, g, 2);
                state(h, g, CAPACITY, remaining, COAL_TICKS, 0, CoalGeneratorFrontState.OFF);
                equal(h, 39, pull(energy(h), 39), "Free 39 FE");
                ticks(h, g, 2);
                state(h, g, CAPACITY - 39, remaining, COAL_TICKS, 0, CoalGeneratorFrontState.OFF);
                equal(h, 1, pull(energy(h), 1), "Free the 40th FE");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    CAPACITY,
                    remaining - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "Pause/resume preserves spare fuel");
                h.succeed();
            }
        );
    }

    private static void frontThreshold(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                // Заканчиваем оплаченный stick при пяти ещё не израсходованных coal.
                // После последнего тика stick: 0 + 5 * 1600 = 8000.
                insert(h, ItemResource.of(Items.STICK), 1);
                ticks(h, g, STICK_TICKS - 1);
                equal(h, 1, g.getBurnTime(), "One paid tick before threshold setup");
                equal(h, 0, item(h).getAmountAsLong(0), "Slot must be free for coal");
                insert(h, ItemResource.of(Items.COAL), 5);
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    STICK_TICKS * GENERATION,
                    0,
                    STICK_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_NORMAL
                );
                equal(h, 5, item(h).getAmountAsLong(0), "Exactly 8000 available fuel ticks");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    (STICK_TICKS + 1L) * GENERATION,
                    COAL_TICKS - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 4, item(h).getAmountAsLong(0), "Exactly 7999 available fuel ticks");
                h.succeed();
            }
        );
    }

    private static void serviceKeepsPaidCycle(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                ItemResource fuel = ItemResource.of(Items.COAL);
                insert(h, fuel, 3);
                ticks(h, g, 1);
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE),
                    "Cannot switch TOP to SERVICE"
                );
                ResourceHandler<ItemResource> service = item(h);
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, 2, service.extract(0, fuel, 64, tx), "Extract only unused fuel");
                    tx.commit();
                }
                equal(h, 0, service.getAmountAsLong(0), "No unused fuel left");
                state(
                    h,
                    g,
                    GENERATION,
                    COAL_TICKS - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                ticks(h, g, 2);
                state(
                    h,
                    g,
                    3L * GENERATION,
                    COAL_TICKS - 3,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 0, service.getAmountAsLong(0), "Paid cycle did not recreate items");
                h.succeed();
            }
        );
    }

    private static void redstonePauseAndResume(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 2);
                signal(h, g, false);
                mode(h, g, RedstoneControlMode.WHEN_POWERED);
                check(h, g.isRedstoneBlockingOperation(), "Unpowered mode must block");
                ticks(h, g, 2);
                state(h, g, 0, 0, 0, 0, CoalGeneratorFrontState.OFF);
                equal(h, 2, item(h).getAmountAsLong(0), "Blocked start must not consume fuel");
                signal(h, g, true);
                check(h, !g.isRedstoneBlockingOperation(), "Powered mode must allow");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    GENERATION,
                    COAL_TICKS - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                signal(h, g, false);
                ticks(h, g, 2);
                state(h, g, GENERATION, COAL_TICKS - 1, COAL_TICKS, 0, CoalGeneratorFrontState.OFF);
                mode(h, g, RedstoneControlMode.WHEN_UNPOWERED);
                check(
                    h,
                    !g.isRedstoneBlockingOperation(),
                    "Unpowered mode must allow without signal"
                );
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    2L * GENERATION,
                    COAL_TICKS - 2,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                signal(h, g, true);
                check(h, g.isRedstoneBlockingOperation(), "WHEN_UNPOWERED must block with signal");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    2L * GENERATION,
                    COAL_TICKS - 2,
                    COAL_TICKS,
                    0,
                    CoalGeneratorFrontState.OFF
                );
                mode(h, g, RedstoneControlMode.IGNORE);
                check(h, !g.isRedstoneBlockingOperation(), "IGNORE must allow with signal");
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    3L * GENERATION,
                    COAL_TICKS - 3,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "Resume must not consume spare fuel");
                h.succeed();
            }
        );
    }

    private static void redstonePushPull(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 2);
                ticks(h, g, 3);
                mode(h, g, RedstoneControlMode.WHEN_POWERED);
                signal(h, g, false);
                check(h, g.isRedstoneBlockingOperation(), "Production must be blocked");
                EnergyHandler handler = energy(h);
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, OUTPUT_LIMIT, handler.extract(OUTPUT_LIMIT, tx), "Tentative Pull");
                }
                equal(h, 3L * GENERATION, g.getStoredEnergy(), "Pull rollback must restore FE");
                equal(h, 20, pull(handler, 20), "Committed Pull while blocked");
                GameTestEnergySink sink = sink(h);
                ticks(h, g, 1);
                equal(h, OUTPUT_LIMIT - 20, sink.getAmountAsLong(), "Push shares budget with Pull");
                state(
                    h,
                    g,
                    3L * GENERATION - OUTPUT_LIMIT,
                    COAL_TICKS - 3,
                    COAL_TICKS,
                    0,
                    CoalGeneratorFrontState.OFF
                );
                equal(h, 0, pull(handler, 1), "No extra Pull after budget exhaustion");
                equal(h, 1, item(h).getAmountAsLong(0), "Blocked tick did not consume fuel");
                h.succeed();
            }
        );
    }

    private static void secondPush(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                GameTestEnergySink sink = sink(h);
                insert(h, ItemResource.of(Items.COAL), 1);
                ticks(h, g, 1);
                equal(
                    h,
                    GENERATION,
                    sink.getAmountAsLong(),
                    "New FE reaches BACK receiver in same tick"
                );
                state(
                    h,
                    g,
                    0,
                    COAL_TICKS - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 0, item(h).getAmountAsLong(0), "One paid fuel consumed");
                h.succeed();
            }
        );
    }

    private static void firstPushResumes(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 2);
                ticks(h, g, FILL_TICKS);
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    CAPACITY,
                    COAL_TICKS - FILL_TICKS,
                    COAL_TICKS,
                    0,
                    CoalGeneratorFrontState.OFF
                );
                GameTestEnergySink sink = sink(h);
                ticks(h, g, 1);
                equal(
                    h,
                    OUTPUT_LIMIT,
                    sink.getAmountAsLong(),
                    "First Push frees room for production"
                );
                state(
                    h,
                    g,
                    CAPACITY - OUTPUT_LIMIT + GENERATION,
                    COAL_TICKS - FILL_TICKS - 1,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                equal(h, 1, item(h).getAmountAsLong(0), "Resume preserves spare fuel");
                h.succeed();
            }
        );
    }

    private static void twoOutputsShareLimit(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 1);
                ticks(h, g, 3);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.LEFT, EnergyPortMode.OUTPUT),
                    "Cannot enable LEFT output"
                );
                check(
                    h,
                    h.getLevel()
                        .getCapability(
                            Capabilities.Energy.BLOCK,
                            h.absolutePos(POS),
                            Direction.EAST
                        ) != null,
                    "LEFT Energy capability missing"
                );
                GameTestEnergySink back = sink(h);
                GameTestEnergySink left = GameTestEnergySink.place(h, LEFT_SINK, 10_000);
                check(
                    h,
                    h.getLevel()
                        .getCapability(
                            Capabilities.Energy.BLOCK,
                            h.absolutePos(LEFT_SINK),
                            Direction.WEST
                        ) ==
                        left,
                    "LEFT receiver capability missing"
                );
                ticks(h, g, 1);
                equal(
                    h,
                    OUTPUT_LIMIT,
                    back.getAmountAsLong() + left.getAmountAsLong(),
                    "Two outputs share one global limit"
                );
                state(
                    h,
                    g,
                    4L * GENERATION - OUTPUT_LIMIT,
                    COAL_TICKS - 4,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                h.succeed();
            }
        );
    }

    private static void allOutputsDisabled(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                GameTestEnergySink sink = sink(h);
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Cannot disable default output"
                );
                check(
                    h,
                    h.getLevel()
                        .getCapability(
                            Capabilities.Energy.BLOCK,
                            h.absolutePos(POS),
                            Direction.SOUTH
                        ) == null,
                    "Disabled BACK still exposed"
                );
                insert(h, ItemResource.of(Items.COAL), 1);
                ticks(h, g, FILL_TICKS);
                state(
                    h,
                    g,
                    CAPACITY,
                    COAL_TICKS - FILL_TICKS,
                    COAL_TICKS,
                    GENERATION,
                    CoalGeneratorFrontState.RUNNING_LOW_FUEL
                );
                ticks(h, g, 1);
                state(
                    h,
                    g,
                    CAPACITY,
                    COAL_TICKS - FILL_TICKS,
                    COAL_TICKS,
                    0,
                    CoalGeneratorFrontState.OFF
                );
                equal(h, 0, sink.getAmountAsLong(), "Disabled output must not transfer FE");
                h.succeed();
            }
        );
    }

    private static void automaticBlockTicker(GameTestHelper h) {
        withReadyGenerator(
            h, g -> {
                insert(h, ItemResource.of(Items.COAL), 2);
                long start = h.getLevel().getGameTime();
                // Единственный сценарий этого класса без явного serverTick().
                h.runAfterDelay(
                    3, () -> {
                        check(
                            h,
                            h.getLevel().getBlockEntity(h.absolutePos(POS)) == g,
                            "Automatic ticker fixture replaced"
                        );
                        equal(h, 3, h.getLevel().getGameTime() - start, "Elapsed world ticks");
                        long stored = g.getStoredEnergy();
                        // Порядок вызовов GameTest callback и BE ticker не является предметом проверки.
                        check(
                            h,
                            stored > 0 && stored % GENERATION == 0 && stored <= 4L * GENERATION,
                            "Automatic ticker must produce whole FE portions: " + stored
                        );
                        state(
                            h,
                            g,
                            stored,
                            COAL_TICKS - (int) (stored / GENERATION),
                            COAL_TICKS,
                            GENERATION,
                            CoalGeneratorFrontState.RUNNING_LOW_FUEL
                        );
                        equal(
                            h,
                            1,
                            item(h).getAmountAsLong(0),
                            "Automatic ticker consumes only one fuel"
                        );
                        h.succeed();
                    }
                );
            }
        );
    }
}
