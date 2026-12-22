package ru.greatdragonx.astralspace.gametest.modules.energy.coal;

import com.mojang.authlib.GameProfile;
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
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.RemoteSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.handling.ServerPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.network.SetMachinePortModeHandler;
import ru.greatdragonx.astralspace.common.network.SetMachinePortModePayload;
import ru.greatdragonx.astralspace.common.network.SetMachineRedstoneModeHandler;
import ru.greatdragonx.astralspace.common.network.SetMachineRedstoneModePayload;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;
import ru.greatdragonx.astralspace.modules.energy.menus.CoalGeneratorMenu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Проверяет интеграцию реального меню Coal Generator с хранилищем,
 * инвентарём, ContainerData и серверными обработчиками запросов.
 * Вызовы обработчиков и передача снимков между меню не являются
 * проверкой реального сетевого канала или клиентской отрисовки.
 */
public final class CoalGeneratorMenuGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos SIGNAL = new BlockPos(0, 1, 1);
    private static final Identifier ENVIRONMENT = id("coal_generator/menu_environment");
    private static final Identifier STRUCTURE = id("gametest/empty_3x3x3");
    static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("menu_layout_and_independent_copy", CoalGeneratorMenuGameTests::layoutAndCopy);
        add("menu_manual_insert_take", CoalGeneratorMenuGameTests::manualInsertTake);
        add("menu_manual_swap_and_filter", CoalGeneratorMenuGameTests::manualSwap);
        add("menu_shift_to_fuel", CoalGeneratorMenuGameTests::shiftToFuel);
        add("menu_shift_from_fuel", CoalGeneratorMenuGameTests::shiftFromFuel);
        add("menu_data_projection", CoalGeneratorMenuGameTests::dataProjection);
        add("menu_client_full_int_values", CoalGeneratorMenuGameTests::clientIntValues);
        add("menu_port_payload_requests", CoalGeneratorMenuGameTests::portRequests);
        add("menu_invalid_context_and_closed_runtime", CoalGeneratorMenuGameTests::invalidContext);
        add("menu_update_tag_and_packet", CoalGeneratorMenuGameTests::updateTag);
    }

    private CoalGeneratorMenuGameTests() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "coal_generator/" + name;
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

    private record Fixture(
        CoalGeneratorBlockEntity generator,
        Player player,
        CoalGeneratorMenu menu
    ) {}

    private static void withReady(GameTestHelper h, Consumer<Fixture> body) {
        h.setBlock(
            POS,
            EnergyBlocks.COAL_GENERATOR.get()
                .defaultBlockState()
                .setValue(CoalGeneratorBlock.FACING, Direction.NORTH)
        );
        var g = h.getBlockEntity(POS, CoalGeneratorBlockEntity.class);
        h.runAfterDelay(
            2, () -> {
                check(h, h.getLevel().getBlockEntity(h.absolutePos(POS)) == g, "Owner replaced");
                check(
                    h,
                    h.getLevel()
                        .getCapability(Capabilities.Item.BLOCK, h.absolutePos(POS), Direction.UP) !=
                        null,
                    "Item runtime not open"
                );
                Player p = h.makeMockPlayer(GameType.SURVIVAL);
                BlockPos pos = h.absolutePos(POS);
                p.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
                var menu = g.createMenu(1, p.getInventory(), p);
                check(h, menu instanceof CoalGeneratorMenu, "Wrong server menu");
                body.accept(new Fixture(g, p, (CoalGeneratorMenu) menu));
            }
        );
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void stack(
        GameTestHelper h,
        ItemStack expected,
        ItemStack actual,
        String message
    )
    {
        check(
            h,
            ItemStack.matches(expected, actual),
            message + ": expected=" + expected + ", actual=" + actual
        );
    }

    private static ItemStack coal(int count) {return new ItemStack(Items.COAL, count);}

    private static ItemStack namedCoal(int count) {
        ItemStack result = coal(count);
        result.set(DataComponents.CUSTOM_NAME, Component.literal("Menu fuel"));
        return result;
    }

    private static void tick(GameTestHelper h, CoalGeneratorBlockEntity g) {
        CoalGeneratorBlockEntity.serverTick(h.getLevel(), g.getBlockPos(), g.getBlockState(), g);
    }

    private static void click(Fixture f, int button) {
        f.menu().clicked(0, button, ClickType.PICKUP, f.player());
    }

    private static void insertCoal(GameTestHelper h, Fixture f, int count) {
        stack(
            h,
            ItemStack.EMPTY,
            f.menu().getSlot(0).safeInsert(coal(count)),
            "Fuel insertion remainder"
        );
    }

    private static void assertFuel(GameTestHelper h, Fixture f, ItemStack expected) {
        stack(h, expected, f.menu().getSlot(0).getItem(), "Fuel slot");
        // Independent capability read proves the menu uses the actual storage.
        var item = h.getLevel().getCapability(
            Capabilities.Item.BLOCK,
            h.absolutePos(POS),
            Direction.UP
        );
        if (f.generator().getItemPortMode(MachineSide.TOP) == ItemPortMode.DISABLED) {
            check(h, item == null, "Disabled TOP exposes Item capability");
        } else {
            check(h, item != null, "Active TOP missing Item capability");
            equal(h, expected.getCount(), item.getAmountAsLong(0), "Physical fuel amount");
            ItemResource resource = expected.isEmpty() ? ItemResource.EMPTY : ItemResource.of(
                expected);
            check(h, resource.equals(item.getResource(0)), "Physical fuel resource");
        }
    }

    private static void layoutAndCopy(GameTestHelper h) {
        withReady(
            h, f -> {
                var menu = f.menu();
                equal(h, 37, menu.slots.size(), "Slot count");
                check(h, menu.getSlot(0) instanceof ResourceHandlerSlot, "Fuel slot type");
                equal(h, 21, menu.getSlot(0).x, "Fuel x");
                equal(h, 33, menu.getSlot(0).y, "Fuel y");
                for (int i = 1; i < 28; i++) {
                    equal(
                        h,
                        i + 8,
                        menu.getSlot(i).getContainerSlot(),
                        "Main inventory index " + i
                    );
                    check(
                        h,
                        menu.getSlot(i).container == f.player().getInventory(),
                        "Main inventory owner"
                    );
                }
                for (int i = 28; i < 37; i++) {
                    equal(h, i - 28, menu.getSlot(i).getContainerSlot(), "Hotbar index " + i);
                    check(
                        h,
                        menu.getSlot(i).container == f.player().getInventory(),
                        "Hotbar owner"
                    );
                }
                stack(
                    h,
                    ItemStack.EMPTY,
                    menu.getSlot(0).safeInsert(namedCoal(7)),
                    "Named fuel insertion"
                );
                assertFuel(h, f, namedCoal(7));
                Player copyPlayer = h.makeMockPlayer(GameType.SURVIVAL);
                var client = new CoalGeneratorMenu(1, copyPlayer.getInventory());
                stack(
                    h,
                    ItemStack.EMPTY,
                    client.getSlot(0).getItem(),
                    "Client slot initially independent"
                );
                client.setItem(0, 0, menu.getSlot(0).getItem().copy());
                stack(
                    h,
                    namedCoal(7),
                    client.getSlot(0).getItem(),
                    "Client component preservation"
                );
                client.setItem(0, 1, new ItemStack(Items.STONE, 3));
                stack(
                    h,
                    new ItemStack(Items.STONE, 3),
                    client.getSlot(0).getItem(),
                    "Client copy has no server fuel filter"
                );
                assertFuel(h, f, namedCoal(7));
                h.succeed();
            }
        );
    }

    private static void manualInsertTake(GameTestHelper h) {
        withReady(
            h, f -> {
                // Manual access is independent of every external port.
                check(
                    h,
                    f.generator().changeItemPortMode(MachineSide.TOP, ItemPortMode.DISABLED),
                    "Disable TOP"
                );
                check(
                    h,
                    f.generator().changeEnergyPortMode(MachineSide.BACK, EnergyPortMode.DISABLED),
                    "Disable BACK"
                );
                check(
                    h,
                    h.getLevel()
                        .getCapability(Capabilities.Item.BLOCK, h.absolutePos(POS), Direction.UP) ==
                        null,
                    "Disabled capability exposed"
                );
                f.menu().setCarried(coal(60));
                click(f, 0);
                assertFuel(h, f, coal(60));
                stack(h, ItemStack.EMPTY, f.menu().getCarried(), "Initial cursor");
                f.menu().setCarried(coal(10));
                click(f, 0);
                assertFuel(h, f, coal(64));
                stack(h, coal(6), f.menu().getCarried(), "Partial insertion remainder");
                f.menu().setCarried(ItemStack.EMPTY);
                click(f, 1);
                assertFuel(h, f, coal(32));
                stack(h, coal(32), f.menu().getCarried(), "Half extraction");
                f.menu().setCarried(ItemStack.EMPTY);
                click(f, 0);
                assertFuel(h, f, ItemStack.EMPTY);
                stack(h, coal(32), f.menu().getCarried(), "Full extraction");
                check(
                    h,
                    f.generator().changeItemPortMode(MachineSide.TOP, ItemPortMode.INPUT),
                    "Re-enable TOP"
                );
                assertFuel(h, f, ItemStack.EMPTY);
                h.succeed();
            }
        );
    }

    private static void manualSwap(GameTestHelper h) {
        withReady(
            h, f -> {
                for (ItemStack bad : List.of(
                    new ItemStack(Items.STONE, 4),
                    new ItemStack(Items.LAVA_BUCKET)
                )) {
                    f.menu().setCarried(bad.copy());
                    click(f, 0);
                    assertFuel(h, f, ItemStack.EMPTY);
                    stack(h, bad, f.menu().getCarried(), "Invalid insertion must preserve cursor");
                }
                insertCoal(h, f, 8);
                for (ItemStack bad : List.of(
                    new ItemStack(Items.STONE, 4),
                    new ItemStack(Items.LAVA_BUCKET)
                )) {
                    f.menu().setCarried(bad.copy());
                    click(f, 0);
                    assertFuel(h, f, coal(8));
                    stack(h, bad, f.menu().getCarried(), "Invalid swap must preserve cursor");
                }
                ItemStack charcoal = new ItemStack(Items.CHARCOAL, 5);
                f.menu().setCarried(charcoal.copy());
                click(f, 0);
                assertFuel(h, f, charcoal);
                stack(h, coal(8), f.menu().getCarried(), "Valid swap returns previous fuel");
                h.succeed();
            }
        );
    }

    private static void shiftToFuel(GameTestHelper h) {
        withReady(
            h, f -> {
                var m = f.menu();
                m.getSlot(1).setByPlayer(coal(60));
                stack(h, coal(60), m.quickMoveStack(f.player(), 1), "Main inventory move result");
                stack(h, ItemStack.EMPTY, m.getSlot(1).getItem(), "Main source emptied");
                assertFuel(h, f, coal(60));
                m.getSlot(28).setByPlayer(coal(10));
                stack(h, coal(10), m.quickMoveStack(f.player(), 28), "Hotbar partial move result");
                stack(h, coal(6), m.getSlot(28).getItem(), "Hotbar remainder");
                assertFuel(h, f, coal(64));
                stack(
                    h,
                    ItemStack.EMPTY,
                    m.quickMoveStack(f.player(), 28),
                    "Full fuel rejects move"
                );
                stack(h, coal(6), m.getSlot(28).getItem(), "Full target preserves source");
                m.getSlot(0).safeTake(64, 64, f.player());
                assertFuel(h, f, ItemStack.EMPTY);
                m.getSlot(27).setByPlayer(new ItemStack(Items.STONE, 12));
                m.getSlot(36).setByPlayer(new ItemStack(Items.LAVA_BUCKET));
                for (int index : new int[]{27, 36, 1}) {
                    ItemStack original = m.getSlot(index).getItem().copy();
                    stack(
                        h,
                        ItemStack.EMPTY,
                        m.quickMoveStack(f.player(), index),
                        "Invalid or empty source " + index
                    );
                    stack(
                        h,
                        original,
                        m.getSlot(index).getItem(),
                        "Rejected source preserved " + index
                    );
                }
                assertFuel(h, f, ItemStack.EMPTY);
                h.succeed();
            }
        );
    }

    private static void shiftFromFuel(GameTestHelper h) {
        withReady(
            h, f -> {
                var m = f.menu();
                insertCoal(h, f, 10);
                stack(h, coal(10), m.quickMoveStack(f.player(), 0), "Full move out");
                stack(
                    h,
                    coal(10),
                    m.getSlot(36).getItem(),
                    "Reverse move starts at last hotbar slot"
                );
                assertFuel(h, f, ItemStack.EMPTY);
                for (int i = 1; i < 37; i++)
                    m.getSlot(i).setByPlayer(new ItemStack(
                        Items.STONE,
                        64
                    ));
                m.getSlot(36).setByPlayer(coal(62));
                insertCoal(h, f, 5);
                stack(h, coal(5), m.quickMoveStack(f.player(), 0), "Partial move out");
                stack(h, coal(64), m.getSlot(36).getItem(), "Hotbar filled");
                assertFuel(h, f, coal(3));
                stack(
                    h,
                    ItemStack.EMPTY,
                    m.quickMoveStack(f.player(), 0),
                    "Full inventory rejects move"
                );
                assertFuel(h, f, coal(3));
                m.getSlot(1).setByPlayer(ItemStack.EMPTY);
                stack(h, coal(3), m.quickMoveStack(f.player(), 0), "Move to first main slot");
                stack(h, coal(3), m.getSlot(1).getItem(), "First inventory slot included");
                assertFuel(h, f, ItemStack.EMPTY);
                h.succeed();
            }
        );
    }

    /**
     * Перехватывает значения на границе меню, до кодирования пакетов.
     */
    private static final class Capture implements ContainerSynchronizer {
        private int[] data;
        private List<ItemStack> initialItems;
        private int initialCalls;
        private final List<Integer> changedIds = new ArrayList<>();

        @Override
        public void sendInitialData(
            AbstractContainerMenu menu,
            List<ItemStack> items,
            ItemStack carried,
            int[] values
        )
        {
            this.data = values.clone();
            this.initialItems = items.stream().map(ItemStack::copy).toList();
            this.initialCalls++;
        }

        @Override
        public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack item) {}

        @Override
        public void sendCarriedChange(AbstractContainerMenu menu, ItemStack item) {}

        @Override
        public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
            this.data[id] = value;
            this.changedIds.add(id);
        }

        @Override
        public RemoteSlot createSlot() {return RemoteSlot.PLACEHOLDER;}
    }

    private static void raw(GameTestHelper h, Capture capture, int... expected) {
        check(h, capture.data != null, "No captured ContainerData");
        equal(h, 21, capture.data.length, "Exact ContainerData size");
        check(
            h,
            Arrays.equals(expected, capture.data),
            "ContainerData expected=" +
                Arrays.toString(expected) +
                ", actual=" +
                Arrays.toString(capture.data)
        );
    }

    private static void dataProjection(GameTestHelper h) {
        withReady(
            h, f -> {
                Capture capture = new Capture();
                f.menu().setSynchronizer(capture);
                f.menu().sendAllDataToRemote();
                check(h, capture.initialCalls > 0, "Initial data not sent");
                equal(h, 37, capture.initialItems.size(), "Initial slot snapshot size");
                raw(h, capture, 0, 0, 0, 0, 0, 0, -1, 2, 0, 0, 0, 0, -1, 0, 0, 0, 1, 0, 0, 0, 0);
                insertCoal(h, f, 6);
                tick(h, f.generator());
                check(
                    h,
                    f.generator().changeEnergyPortMode(MachineSide.TOP, EnergyPortMode.OUTPUT),
                    "TOP FE"
                );
                check(
                    h,
                    f.generator().changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE),
                    "TOP Item SERVICE"
                );
                f.menu().broadcastChanges();
                raw(
                    h,
                    capture,
                    40,
                    1599,
                    1600,
                    1,
                    40,
                    0,
                    -1,
                    2,
                    0,
                    0,
                    2,
                    0,
                    -1,
                    0,
                    0,
                    0,
                    3,
                    0,
                    0,
                    0,
                    0
                );
                check(
                    h,
                    capture.changedIds.containsAll(List.of(0, 1, 2, 3, 4, 10, 16)),
                    "Missing incremental data updates"
                );
                equal(h, 40, f.menu().getEnergyStored(), "Server menu energy");
                equal(h, 1599, f.menu().getBurnTime(), "Server menu burn time");
                equal(h, 1600, f.menu().getBurnDuration(), "Server menu burn duration");
                equal(h, 40000, f.menu().getEnergyCapacity(), "Server menu capacity");
                check(
                    h,
                    f.menu().getFrontState() == CoalGeneratorFrontState.RUNNING_NORMAL,
                    "Server front enum"
                );
                check(
                    h,
                    f.menu().getEnergyPortMode(MachineSide.TOP) == EnergyPortMode.OUTPUT,
                    "FE codec consumer"
                );
                check(
                    h,
                    f.menu().getItemPortMode(MachineSide.TOP) == ItemPortMode.SERVICE,
                    "Item codec consumer"
                );
                check(
                    h,
                    f.menu().getEnergyPortMode(MachineSide.FRONT) == null &&
                        f.menu().getItemPortMode(MachineSide.FRONT) == null,
                    "FRONT null"
                );
                h.setBlock(SIGNAL, Blocks.REDSTONE_BLOCK);
                check(
                    h,
                    f.generator().changeRedstoneControlMode(RedstoneControlMode.WHEN_UNPOWERED),
                    "Redstone mode"
                );
                tick(h, f.generator());
                f.menu().broadcastChanges();
                raw(
                    h,
                    capture,
                    40,
                    1599,
                    1600,
                    0,
                    0,
                    0,
                    -1,
                    2,
                    0,
                    0,
                    2,
                    0,
                    -1,
                    0,
                    0,
                    0,
                    3,
                    0,
                    2,
                    1,
                    1
                );
                check(
                    h,
                    f.menu().isRedstoneBlocked() && f.menu().hasRedstoneSignal(),
                    "Server redstone flags"
                );
                check(
                    h,
                    f.menu().getRedstoneControlMode() == RedstoneControlMode.WHEN_UNPOWERED,
                    "Server redstone mode"
                );
                h.succeed();
            }
        );
    }

    private static void clientIntValues(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        var m = new CoalGeneratorMenu(1, p.getInventory());
        // Локальное применение целых значений, не передача через реальный канал.
        for (int value : new int[]{32768, 40000, Integer.MAX_VALUE}) {
            m.setData(0, value);
            m.setData(1, value);
            m.setData(2, value);
            equal(h, value, m.getEnergyStored(), "Energy int");
            equal(h, value, m.getBurnTime(), "Remaining int");
            equal(h, value, m.getBurnDuration(), "Duration int");
        }
        m.setData(6, -1);
        m.setData(12, -1);
        check(
            h,
            m.getEnergyPortMode(MachineSide.FRONT) == null &&
                m.getItemPortMode(MachineSide.FRONT) == null,
            "Signed absent mode"
        );
        m.setData(7, 0);
        m.setData(13, 0);
        check(
            h,
            m.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.DISABLED &&
                m.getItemPortMode(MachineSide.BACK) == ItemPortMode.DISABLED,
            "Disabled is not absent"
        );
        m.setData(3, 1);
        check(h, m.getFrontState() == CoalGeneratorFrontState.RUNNING_NORMAL, "Front normal");
        m.setData(3, 2);
        check(h, m.getFrontState() == CoalGeneratorFrontState.RUNNING_LOW_FUEL, "Front low");
        m.setData(3, 999);
        check(h, m.getFrontState() == CoalGeneratorFrontState.OFF, "Front fallback");
        m.setData(18, -1);
        check(h, m.getRedstoneControlMode() == RedstoneControlMode.IGNORE, "Redstone fallback");
        m.setData(18, 999);
        check(
            h,
            m.getRedstoneControlMode() == RedstoneControlMode.IGNORE,
            "Redstone high fallback"
        );
        m.setData(19, 1);
        m.setData(20, 0);
        check(h, m.isRedstoneBlocked() && !m.hasRedstoneSignal(), "Independent flags");
        m.setData(19, 0);
        m.setData(20, 1);
        check(h, !m.isRedstoneBlocked() && m.hasRedstoneSignal(), "Independent flags reversed");
        h.succeed();
    }

    private static ServerPlayer serverPlayer(GameTestHelper h) {
        // Не добавляем игрока в мир и не открываем GUI через FakePlayer.openMenu.
        var p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "CoalMenuTest"));
        BlockPos pos = h.absolutePos(POS);
        p.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        return p;
    }

    private static CoalGeneratorMenu openServerMenu(
        GameTestHelper h,
        CoalGeneratorBlockEntity g,
        ServerPlayer p
    )
    {
        var m = (CoalGeneratorMenu) g.createMenu(1, p.getInventory(), p);
        check(h, m != null && m.stillValid(p), "Server menu invalid near owner");
        p.containerMenu = m;
        return m;
    }

    // Прямой вызов настоящего handler в игровом потоке, без транспорта пакетов.
    private static void request(
        ServerPlayer p,
        MachineSide side,
        VisualPortType type,
        String mode
    )
    {
        var payload = new SetMachinePortModePayload(side, type, mode);
        SetMachinePortModeHandler.handle(
            payload,
            new ServerPayloadContext(p.connection, SetMachinePortModePayload.TYPE.id())
        );
    }

    private static void redstone(ServerPlayer p, RedstoneControlMode mode) {
        var payload = new SetMachineRedstoneModePayload(mode);
        SetMachineRedstoneModeHandler.handle(
            payload,
            new ServerPayloadContext(p.connection, SetMachineRedstoneModePayload.TYPE.id())
        );
    }

    private static void portRequests(GameTestHelper h) {
        withReady(
            h, f -> {
                var g = f.generator();
                var p = serverPlayer(h);
                var m = openServerMenu(h, g, p);
                request(p, MachineSide.TOP, VisualPortType.ENERGY, "output");
                check(
                    h,
                    g.getEnergyPortMode(MachineSide.TOP) == EnergyPortMode.OUTPUT,
                    "ENERGY OUTPUT rejected"
                );
                request(p, MachineSide.TOP, VisualPortType.ITEM, "service");
                check(
                    h,
                    g.getItemPortMode(MachineSide.TOP) == ItemPortMode.SERVICE,
                    "ITEM SERVICE rejected"
                );
                var fe = h.getLevel().getCapability(
                    Capabilities.Energy.BLOCK,
                    h.absolutePos(POS),
                    Direction.UP
                );
                var item = h.getLevel().getCapability(
                    Capabilities.Item.BLOCK,
                    h.absolutePos(POS),
                    Direction.UP
                );
                check(h, fe != null && item != null, "Independent endpoints absent");
                var snapshot = g.saveWithoutMetadata(h.getLevel().registryAccess());
                request(p, MachineSide.TOP, VisualPortType.ENERGY, "output");
                request(p, MachineSide.TOP, VisualPortType.ITEM, "service");
                for (String invalid : List.of("input", "service", "OUTPUT", "unknown", ""))
                    request(p, MachineSide.TOP, VisualPortType.ENERGY, invalid);
                for (String invalid : List.of("output", "INPUT", "unknown", ""))
                    request(p, MachineSide.TOP, VisualPortType.ITEM, invalid);
                request(p, MachineSide.TOP, VisualPortType.FLUID, "input");
                request(p, MachineSide.TOP, VisualPortType.GAS, "output");
                request(p, MachineSide.FRONT, VisualPortType.ENERGY, "output");
                request(p, MachineSide.FRONT, VisualPortType.ITEM, "input");
                check(
                    h,
                    snapshot.equals(g.saveWithoutMetadata(h.getLevel().registryAccess())),
                    "Invalid/repeated requests mutated saved state"
                );
                check(
                    h,
                    fe ==
                        h.getLevel()
                            .getCapability(
                                Capabilities.Energy.BLOCK,
                                h.absolutePos(POS),
                                Direction.UP
                            ),
                    "FE binding replaced"
                );
                check(
                    h,
                    item ==
                        h.getLevel()
                            .getCapability(
                                Capabilities.Item.BLOCK,
                                h.absolutePos(POS),
                                Direction.UP
                            ),
                    "Item binding replaced"
                );
                request(p, MachineSide.TOP, VisualPortType.ENERGY, "disabled");
                check(
                    h,
                    m.getEnergyPortMode(MachineSide.TOP) == EnergyPortMode.DISABLED,
                    "Menu FE disabled"
                );
                check(
                    h,
                    m.getItemPortMode(MachineSide.TOP) == ItemPortMode.SERVICE,
                    "FE changed Item mode"
                );
                request(p, MachineSide.TOP, VisualPortType.ITEM, "input");
                check(
                    h,
                    m.getItemPortMode(MachineSide.TOP) == ItemPortMode.INPUT,
                    "Menu ITEM input"
                );
                request(p, MachineSide.TOP, VisualPortType.ITEM, "disabled");
                check(
                    h,
                    m.getItemPortMode(MachineSide.TOP) == ItemPortMode.DISABLED,
                    "Menu ITEM disabled"
                );
                redstone(p, RedstoneControlMode.WHEN_POWERED);
                check(
                    h,
                    g.getRedstoneControlMode() == RedstoneControlMode.WHEN_POWERED &&
                        m.getRedstoneControlMode() == RedstoneControlMode.WHEN_POWERED,
                    "Redstone delegation"
                );
                p.containerMenu = p.inventoryMenu;
                h.succeed();
            }
        );
    }

    private static void invalidContext(GameTestHelper h) {
        withReady(
            h, f -> {
                var g = f.generator();
                var p = serverPlayer(h);
                var m = openServerMenu(h, g, p);
                p.containerMenu = p.inventoryMenu;
                request(p, MachineSide.BACK, VisualPortType.ENERGY, "disabled");
                redstone(p, RedstoneControlMode.WHEN_POWERED);
                check(
                    h,
                    g.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.OUTPUT &&
                        g.getRedstoneControlMode() == RedstoneControlMode.IGNORE,
                    "Wrong menu accepted request"
                );
                p.containerMenu = m;
                BlockPos pos = h.absolutePos(POS);
                p.setPos(pos.getX() + 100, pos.getY(), pos.getZ());
                check(h, !m.stillValid(p), "Distant menu still valid");
                request(p, MachineSide.BACK, VisualPortType.ENERGY, "disabled");
                redstone(p, RedstoneControlMode.WHEN_POWERED);
                check(
                    h,
                    g.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.OUTPUT &&
                        g.getRedstoneControlMode() == RedstoneControlMode.IGNORE,
                    "Distant request accepted"
                );
                p.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
                // Только lifecycle callback, не физическая выгрузка чанка.
                g.onChunkUnloaded();
                check(h, m.stillValid(p), "Block should remain present for closed-runtime test");
                request(p, MachineSide.BACK, VisualPortType.ENERGY, "disabled");
                request(p, MachineSide.TOP, VisualPortType.ITEM, "service");
                redstone(p, RedstoneControlMode.WHEN_POWERED);
                check(
                    h,
                    g.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.OUTPUT &&
                        g.getItemPortMode(MachineSide.TOP) == ItemPortMode.INPUT &&
                        g.getRedstoneControlMode() == RedstoneControlMode.IGNORE,
                    "Closed runtime accepted mutation"
                );
                g.onLoad();
                h.setBlock(POS, Blocks.AIR);
                check(h, !m.stillValid(p), "Removed block menu still valid");
                request(p, MachineSide.BACK, VisualPortType.ENERGY, "disabled");
                redstone(p, RedstoneControlMode.WHEN_POWERED);
                check(
                    h,
                    g.getEnergyPortMode(MachineSide.BACK) == EnergyPortMode.OUTPUT &&
                        g.getRedstoneControlMode() == RedstoneControlMode.IGNORE,
                    "Removed owner mutated"
                );
                p.containerMenu = p.inventoryMenu;
                h.succeed();
            }
        );
    }

    private static void updateTag(GameTestHelper h) {
        withReady(
            h, f -> {
                insertCoal(h, f, 6);
                tick(h, f.generator());
                var g = f.generator();
                check(
                    h,
                    g.changeEnergyPortMode(MachineSide.TOP, EnergyPortMode.OUTPUT),
                    "FE config"
                );
                check(
                    h,
                    g.changeItemPortMode(MachineSide.TOP, ItemPortMode.SERVICE),
                    "Item config"
                );
                var registry = h.getLevel().registryAccess();
                var tag = g.getUpdateTag(registry);
                check(
                    h,
                    tag.equals(g.saveWithoutMetadata(registry)),
                    "Update tag differs from saved data"
                );
                for (String key : List.of(
                    "energy",
                    "energy_ports",
                    "item_storage",
                    "item_ports",
                    "generation_process",
                    "front_state",
                    "redstone_control_mode"
                ))
                    check(h, tag.contains(key), "Missing update section " + key);
                for (String key : List.of("energy_ports", "item_ports")) {
                    CompoundTag ports = tag.getCompoundOrEmpty(key);
                    check(
                        h,
                        IntTag.valueOf(1).equals(ports.get("version")) &&
                            ports.get("modes") instanceof CompoundTag,
                        "Invalid port configuration section: " + key
                    );
                }
                check(
                    h,
                    g.getUpdatePacket() instanceof ClientboundBlockEntityDataPacket,
                    "Wrong update packet type"
                );
                var packet = (ClientboundBlockEntityDataPacket) g.getUpdatePacket();
                check(h, packet.getPos().equals(g.getBlockPos()), "Update position");
                check(h, packet.getType() == g.getType(), "Update BE type");
                check(h, tag.equals(packet.getTag()), "Update packet tag differs");
                h.succeed();
            }
        );
    }
}
