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
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Интеграционные проверки конкретного Coal Generator Mk I.
 *
 * <p>Первый набор проверяет конфигурацию, реальные ресурсные capabilities,
 * совместное топливное хранилище, фильтр и начальный запуск производства.
 * Не заменяет тесты общей энергетической и предметной инфраструктуры.</p>
 */
public final class CoalGeneratorIntegrationGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Identifier STRUCTURE_ID = id("gametest/empty_3x3x3");
    private static final Identifier ENVIRONMENT_ID = id("coal_generator/integration_environment");

    public static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    /**
     * Логические стороны и их мировые направления при FACING=NORTH.
     */
    private record PortSide(MachineSide logical, Direction world) {}

    private static final List<PortSide> SIDES = List.of(
        new PortSide(MachineSide.BACK, Direction.SOUTH),
        new PortSide(MachineSide.LEFT, Direction.EAST),
        new PortSide(MachineSide.RIGHT, Direction.WEST),
        new PortSide(MachineSide.TOP, Direction.UP),
        new PortSide(MachineSide.BOTTOM, Direction.DOWN)
    );
    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("default_configuration", CoalGeneratorIntegrationGameTests::defaultConfiguration);
        add("five_item_ports_share_fuel_slot", CoalGeneratorIntegrationGameTests::sharedFuelSlot);
        add("fuel_slot_effective_capacity", CoalGeneratorIntegrationGameTests::effectiveCapacity);
        add("rejects_non_fuel_and_remainders", CoalGeneratorIntegrationGameTests::fuelFilter);
        add("item_modes_on_held_handler", CoalGeneratorIntegrationGameTests::itemModes);
        add("independent_energy_and_item", CoalGeneratorIntegrationGameTests::independentResources);
        add("fuel_insert_rollback_and_first_tick", CoalGeneratorIntegrationGameTests::firstTick);
    }

    private CoalGeneratorIntegrationGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    public static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            ENVIRONMENT_ID,
            new TestEnvironmentDefinition.AllOf(List.of())
        );
        for (Entry entry : TESTS) {
            event.registerTest(
                entry.id(), new FunctionGameTestInstance(
                    entry.function().getKey(),
                    new TestData<>(
                        environment,
                        STRUCTURE_ID,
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

    private static void withReady(GameTestHelper h, Consumer<CoalGeneratorBlockEntity> body) {
        h.setBlock(
            POS,
            EnergyBlocks.COAL_GENERATOR.get()
                .defaultBlockState()
                .setValue(CoalGeneratorBlock.FACING, Direction.NORTH)
        );
        CoalGeneratorBlockEntity generator = h.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
        h.runAfterDelay(
            2, () -> {
                check(
                    h,
                    h.getLevel().getBlockEntity(h.absolutePos(POS)) == generator,
                    "Блок-сущность заменена до начала проверки"
                );
                check(
                    h,
                    fe(h, Direction.SOUTH) != null && item(h, Direction.UP) != null,
                    "Ресурсные capabilities не готовы"
                );
                body.accept(generator);
                h.succeed();
            }
        );
    }

    private static @Nullable EnergyHandler fe(GameTestHelper h, @Nullable Direction direction) {
        return h.getLevel().getCapability(Capabilities.Energy.BLOCK, h.absolutePos(POS), direction);
    }

    private static @Nullable ResourceHandler<ItemResource> item(
        GameTestHelper h,
        @Nullable Direction direction
    )
    {
        return h.getLevel().getCapability(Capabilities.Item.BLOCK, h.absolutePos(POS), direction);
    }

    private static EnergyHandler requireFe(GameTestHelper h, Direction side) {
        return Objects.requireNonNull(fe(h, side), "Missing FE capability: " + side);
    }

    private static ResourceHandler<ItemResource> requireItem(GameTestHelper h, Direction side) {
        return Objects.requireNonNull(item(h, side), "Missing Item capability: " + side);
    }

    private static ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static int insert(
        ResourceHandler<ItemResource> handler,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int inserted = handler.insert(0, resource, amount, tx);
            tx.commit();
            return inserted;
        }
    }

    private static int extract(
        ResourceHandler<ItemResource> handler,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(0, resource, amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static int extractEnergy(EnergyHandler handler, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static void tick(GameTestHelper h, CoalGeneratorBlockEntity generator) {
        CoalGeneratorBlockEntity.serverTick(
            h.getLevel(),
            generator.getBlockPos(),
            generator.getBlockState(),
            generator
        );
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": ожидалось " + expected + ", получено " + actual);
    }

    // CG-G-01, CG-G-02: конкретная конфигурация и фактическая публикация capabilities.
    private static void defaultConfiguration(GameTestHelper h) {
        withReady(
            h, g -> {
                equal(h, 40_000, g.getEnergyCapacity(), "Ёмкость FE");
                equal(
                    h,
                    40_000,
                    requireFe(h, Direction.SOUTH).getCapacityAsLong(),
                    "Ёмкость capability"
                );
                equal(h, 0, g.getStoredEnergy(), "Начальная энергия");
                equal(h, 0, g.getBurnTime(), "Начальный остаток цикла");
                equal(h, 0, g.getBurnDuration(), "Начальная длительность цикла");
                check(h, g.getFrontState() == CoalGeneratorFrontState.OFF, "Начальный фронт");
                for (PortSide side : SIDES) {
                    EnergyPortMode expectedFe =
                        side.logical() == MachineSide.BACK ? EnergyPortMode.OUTPUT :
                            EnergyPortMode.DISABLED;
                    ItemPortMode expectedItem =
                        side.logical() == MachineSide.TOP ? ItemPortMode.INPUT :
                            ItemPortMode.DISABLED;
                    check(
                        h,
                        g.getEnergyPortMode(side.logical()) == expectedFe,
                        "Default FE: " + side.logical()
                    );
                    check(
                        h,
                        g.getItemPortMode(side.logical()) == expectedItem,
                        "Default Item: " + side.logical()
                    );
                    check(
                        h,
                        (fe(h, side.world()) != null) == (expectedFe == EnergyPortMode.OUTPUT),
                        "Публикация FE: " + side.logical()
                    );
                    check(
                        h,
                        (item(h, side.world()) != null) == (expectedItem == ItemPortMode.INPUT),
                        "Публикация Item: " + side.logical()
                    );
                }
                check(h, g.getEnergyPortMode(MachineSide.FRONT) == null, "FE FRONT присутствует");
                check(h, g.getItemPortMode(MachineSide.FRONT) == null, "Item FRONT присутствует");
                check(
                    h,
                    fe(h, Direction.NORTH) == null && item(h, Direction.NORTH) == null,
                    "FRONT опубликовал capability"
                );
                check(h, fe(h, null) == null && item(h, null) == null, "Unsided capability");
                ResourceHandler<ItemResource> input = requireItem(h, Direction.UP);
                equal(h, 1, input.size(), "Количество доступных слотов топлива");
                equal(h, 64, input.getCapacityAsLong(0, coal()), "Ёмкость fuel-слота");
                equal(h, 0, input.getAmountAsLong(0), "Начальное топливо");
            }
        );
    }

    // CG-G-07: пять физических портов маршрутизируют в один fuel-слот.
    private static void sharedFuelSlot(GameTestHelper h) {
        withReady(
            h, g -> {
                for (PortSide side : SIDES) {
                    if (side.logical() != MachineSide.TOP) {
                        check(
                            h,
                            g.changeItemPortMode(side.logical(), ItemPortMode.INPUT),
                            "Не удалось включить Item INPUT: " + side.logical()
                        );
                    }
                }
                long stored = 0;
                for (PortSide side : SIDES) {
                    var handler = requireItem(h, side.world());
                    equal(h, 1, handler.size(), "Размер внешнего маршрута");
                    int expected = 12;
                    equal(
                        h,
                        expected,
                        insert(handler, coal(), 12),
                        "Вставка через " + side.logical()
                    );
                    stored += expected;
                    for (PortSide probe : SIDES) {
                        equal(
                            h,
                            stored,
                            requireItem(h, probe.world()).getAmountAsLong(0),
                            "Единое хранилище: " + probe.logical()
                        );
                    }
                    equal(h, 0, extract(handler, coal(), 1), "INPUT не должен извлекать");
                }
                equal(h, 60, stored, "Вставка через все пять портов");
                equal(
                    h,
                    4,
                    insert(requireItem(h, Direction.DOWN), coal(), 10),
                    "Частичная вставка"
                );
                stored += 4;
                equal(h, 64, stored, "Общая ёмкость пяти портов");
                for (PortSide side : SIDES) {
                    equal(
                        h,
                        64,
                        requireItem(h, side.world()).getAmountAsLong(0),
                        "Общий полный слот"
                    );
                    equal(h, 0, insert(requireItem(h, side.world()), coal(), 1), "Полный слот");
                }
                for (PortSide side : SIDES) {
                    check(
                        h,
                        g.changeItemPortMode(side.logical(), ItemPortMode.SERVICE),
                        "Не удалось включить SERVICE: " + side.logical()
                    );
                    var handler = requireItem(h, side.world());
                    equal(h, 0, insert(handler, coal(), 1), "SERVICE не должен вставлять");
                    equal(h, 1, extract(handler, coal(), 1), "SERVICE извлечение");
                    stored--;
                }
                equal(h, 59, stored, "Сумма извлечений");
                for (PortSide side : SIDES) {
                    equal(h, 59, requireItem(h, side.world()).getAmountAsLong(0), "Общий остаток");
                }
                equal(h, 0, g.getStoredEnergy(), "Перенос топлива не запускает производство");
                equal(h, 0, g.getBurnTime(), "Перенос топлива не запускает цикл");
            }
        );
    }

    // CG-G-02: эффективное ограничение по компоненту MAX_STACK_SIZE и сохранение ресурса.
    private static void effectiveCapacity(GameTestHelper h) {
        withReady(
            h, g -> {
                var handler = requireItem(h, Direction.UP);
                ItemResource limited = coal().with(DataComponents.MAX_STACK_SIZE, 4);
                check(h, handler.isValid(0, limited), "Допустимое топливо с компонентом отклонено");
                equal(h, 4, handler.getCapacityAsLong(0, limited), "Эффективная вместимость");
                equal(h, 4, insert(handler, limited, 10), "Частичная вставка");
                check(h, limited.equals(handler.getResource(0)), "Компоненты топлива потеряны");
                equal(h, 0, insert(handler, limited, 1), "Превышение вместимости");
                equal(h, 0, insert(handler, coal(), 1), "Несовместимый ресурс смешан со стеком");
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE),
                    "Смена режима"
                );
                equal(h, 3, extract(handler, limited, 3), "Частичное извлечение");
                equal(h, 1, handler.getAmountAsLong(0), "Остаток");
                check(h, limited.equals(handler.getResource(0)), "Компоненты остатка потеряны");
            }
        );
    }

    // CG-G-03: реальный фильтр Coal, а не произвольный предикат тестового storage.
    private static void fuelFilter(GameTestHelper h) {
        withReady(
            h, g -> {
                var handler = requireItem(h, Direction.UP);
                for (ItemResource forbidden : List.of(
                    ItemResource.of(Items.IRON_INGOT),
                    ItemResource.of(Items.LAVA_BUCKET)
                )) {
                    check(
                        h,
                        !handler.isValid(0, forbidden),
                        "Непригодное топливо принято: " + forbidden
                    );
                    equal(
                        h,
                        0,
                        handler.getCapacityAsLong(0, forbidden),
                        "Вместимость запрещённого топлива"
                    );
                    equal(h, 0, insert(handler, forbidden, 1), "Вставка запрещённого топлива");
                }
                check(h, !handler.isValid(0, ItemResource.EMPTY), "Пустой ресурс признан топливом");
                equal(h, 0, handler.getAmountAsLong(0), "Запрещённое топливо изменило storage");
                check(h, handler.isValid(0, coal()), "Уголь отклонён");
                equal(h, 1, insert(handler, coal(), 1), "Вставка допустимого топлива");
            }
        );
    }

    // CG-G-07, CG-N-09: живое применение mode к ранее выданному обработчику.
    private static void itemModes(GameTestHelper h) {
        withReady(
            h, g -> {
                var held = requireItem(h, Direction.UP);
                equal(h, 3, insert(held, coal(), 3), "Начальная вставка");
                check(
                    h,
                    !g.changeItemPortMode(MachineSide.TOP, ItemPortMode.INPUT),
                    "Повторный Set"
                );
                check(
                    h,
                    !g.changeItemPortMode(MachineSide.TOP, ItemPortMode.OUTPUT),
                    "Запрещённый OUTPUT"
                );
                check(
                    h,
                    !g.changeItemPortMode(MachineSide.FRONT, ItemPortMode.INPUT),
                    "Настройка FRONT"
                );
                check(h, g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE), "SERVICE");
                check(
                    h,
                    requireItem(h, Direction.UP) == held,
                    "INPUT/SERVICE заменили физическую привязку"
                );
                equal(h, 0, insert(held, coal(), 1), "SERVICE insert");
                equal(h, 1, extract(held, coal(), 1), "SERVICE extract");
                check(h, g.changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED), "DISABLED");
                check(h, item(h, Direction.UP) == null, "DISABLED публикует capability");
                equal(h, 0, insert(held, coal(), 1), "Удержанный DISABLED insert");
                equal(h, 0, extract(held, coal(), 1), "Удержанный DISABLED extract");
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.INPUT),
                    "Повторный INPUT"
                );
                equal(
                    h,
                    2,
                    requireItem(h, Direction.UP).getAmountAsLong(0),
                    "Режимы изменили содержимое"
                );
            }
        );
    }

    // CG-G-08: независимость обоих ресурсов на одной физической стороне.
    private static void independentResources(GameTestHelper h) {
        withReady(
            h, g -> {
                check(
                    h,
                    g.changeItemPortMode(MachineSide.BACK, ItemPortMode.INPUT),
                    "BACK Item INPUT"
                );
                var energy = requireFe(h, Direction.SOUTH);
                var fuel = requireItem(h, Direction.SOUTH);
                equal(h, 2, insert(fuel, coal(), 2), "Вставка топлива");
                tick(h, g);
                equal(h, 40, g.getStoredEnergy(), "Полная порция FE");
                equal(h, 1, fuel.getAmountAsLong(0), "Списан один предмет");
                equal(h, 40, extractEnergy(energy, 40), "Извлечение FE с той же грани");
                equal(h, 1, fuel.getAmountAsLong(0), "FE изменила Item storage");
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "FE DISABLED"
                );
                check(h, fe(h, Direction.SOUTH) == null, "Отключённый FE доступен");
                check(h, requireItem(h, Direction.SOUTH) == fuel, "FE изменил Item привязку");
                equal(h, 1, insert(fuel, coal(), 1), "Item заблокирован отключённым FE");
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.OUTPUT),
                    "FE OUTPUT"
                );
                var newEnergy = requireFe(h, Direction.SOUTH);
                check(
                    h,
                    g.changeItemPortMode(MachineSide.BACK, ItemPortMode.DISABLED),
                    "Item DISABLED"
                );
                check(h, item(h, Direction.SOUTH) == null, "Отключённый Item доступен");
                check(h, requireFe(h, Direction.SOUTH) == newEnergy, "Item изменил FE привязку");
                tick(h, g);
                equal(h, 40, extractEnergy(newEnergy, 40), "Item DISABLED заблокировал FE");
                equal(
                    h,
                    2,
                    requireItem(h, Direction.UP).getAmountAsLong(0),
                    "Общий остаток топлива"
                );
            }
        );
    }

    // CG-G-05/06: rollback ВСТАВКИ и штатный запуск оплаченного цикла.
    // Не утверждает, что проверена принудительная ошибка внутри tryConsumeFuel.
    private static void firstTick(GameTestHelper h) {
        withReady(
            h, g -> {
                var handler = requireItem(h, Direction.UP);
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, 2, handler.insert(0, coal(), 2, tx), "Предварительная вставка");
                }
                equal(h, 0, handler.getAmountAsLong(0), "Rollback вставки не восстановил storage");
                tick(h, g);
                equal(h, 0, g.getStoredEnergy(), "Производство без оплаченного топлива");
                equal(h, 0, g.getBurnTime(), "Цикл без топлива");
                equal(h, 2, insert(handler, coal(), 2), "Подтверждённая вставка");
                int duration = coal().toStack().getBurnTime(null, h.getLevel().fuelValues());
                check(h, duration > 2, "Fixture: ожидается положительная длительность угля");
                tick(h, g);
                equal(h, 40, g.getStoredEnergy(), "Первый производственный тик");
                equal(h, 40, g.getCurrentProductionRate(), "Скорость производства");
                equal(h, 1, handler.getAmountAsLong(0), "Цена нового цикла");
                equal(h, duration, g.getBurnDuration(), "Длительность из FuelValues");
                equal(h, duration - 1L, g.getBurnTime(), "Остаток после первого тика");
                tick(h, g);
                equal(h, 80, g.getStoredEnergy(), "Второй производственный тик");
                equal(h, 1, handler.getAmountAsLong(0), "Повторное списание топлива");
                equal(h, duration - 2L, g.getBurnTime(), "Остаток после второго тика");
            }
        );
    }
}
