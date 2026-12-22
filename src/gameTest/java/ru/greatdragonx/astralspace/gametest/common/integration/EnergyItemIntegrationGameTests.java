package ru.greatdragonx.astralspace.gametest.common.integration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.energy.blockentities.AbstractEnergyMachineBlockEntity;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortOperations;
import ru.greatdragonx.astralspace.common.item.port.ItemPortId;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortRoute;
import ru.greatdragonx.astralspace.common.item.runtime.ItemRuntimeParticipant;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;
import ru.greatdragonx.astralspace.common.machine.port.ResourceEndpointHandler;
import ru.greatdragonx.astralspace.gametest.AstralSpaceGameTestMod;

import java.lang.ref.Reference;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static net.minecraft.core.Direction.*;
import static ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState.*;

/**
 * Real FE and Item participants on a single registered test BE.
 * Existing Machine Core and probe-based MR-G tests remain independent.
 * Callback-level unload/reopen is not physical chunk IO or disk restart.
 */
public final class EnergyItemIntegrationGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final long CAPACITY = 10_000L;
    // Identical strings and world points intentionally belong to distinct resource contours.
    private static final EnergyPortId FE_FRONT = new EnergyPortId("front");
    private static final EnergyPortId FE_TOP = new EnergyPortId("top");
    private static final ItemPortId ITEM_FRONT = new ItemPortId("front");
    private static final ItemPortId ITEM_TOP = new ItemPortId("top");
    private static final ItemPortId ITEM_BACK = new ItemPortId("back");
    private static final ItemPortId ITEM_REMOTE = new ItemPortId("remote");
    private static final BlockPos REMOTE_OFFSET = new BlockPos(1_000_000, 0, 0);
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId RESULT = new ItemSlotId("result");
    private static final ItemSlotId UNUSED = new ItemSlotId("unused");
    private static final PortRules<EnergyPortId, EnergyPortMode> ENERGY_RULES = new PortRules<>(
        PortRules.ConfigurationType.CONFIGURABLE, List.of(
        new PortRule<>(
            FE_FRONT,
            EnergyPortMode.INPUT,
            Set.of(EnergyPortMode.INPUT, EnergyPortMode.OUTPUT, EnergyPortMode.DISABLED)
        ),
        new PortRule<>(
            FE_TOP,
            EnergyPortMode.INPUT,
            Set.of(EnergyPortMode.INPUT, EnergyPortMode.DISABLED)
        )
    )
    );
    private static final PortTopology<EnergyPortId> ENERGY_TOPOLOGY =
        new PortTopology<>(List.of(
            new PortPoint<>(FE_FRONT, BlockPos.ZERO, NORTH),
            new PortPoint<>(FE_TOP, BlockPos.ZERO, UP)
        ));
    private static final PortRules<ItemPortId, ItemPortMode> ITEM_RULES = new PortRules<>(
        PortRules.ConfigurationType.CONFIGURABLE, List.of(
        new PortRule<>(
            ITEM_FRONT,
            ItemPortMode.INPUT,
            Set.of(ItemPortMode.INPUT, ItemPortMode.SERVICE, ItemPortMode.DISABLED)
        ),
        new PortRule<>(
            ITEM_TOP,
            ItemPortMode.INPUT,
            Set.of(ItemPortMode.INPUT, ItemPortMode.DISABLED)
        ),
        new PortRule<>(
            ITEM_BACK,
            ItemPortMode.OUTPUT,
            Set.of(ItemPortMode.OUTPUT, ItemPortMode.DISABLED)
        ),
        new PortRule<>(
            ITEM_REMOTE,
            ItemPortMode.DISABLED,
            Set.of(ItemPortMode.INPUT, ItemPortMode.DISABLED)
        )
    )
    );
    private static final PortTopology<ItemPortId> ITEM_TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(ITEM_FRONT, BlockPos.ZERO, NORTH),
        new PortPoint<>(ITEM_TOP, BlockPos.ZERO, UP),
        new PortPoint<>(ITEM_BACK, BlockPos.ZERO, SOUTH),
        new PortPoint<>(ITEM_REMOTE, REMOTE_OFFSET, EAST)
    ));
    private static final Map<ItemPortId, ItemPortRoute> ROUTES = Map.of(
        ITEM_FRONT,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of(FUEL)),
        ITEM_TOP,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of()),
        ITEM_BACK,
        new ItemPortRoute(List.of(), List.of(RESULT), List.of()),
        ITEM_REMOTE,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of())
    );

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(
        AstralSpaceGameTestMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredBlock<MachineBlock> BLOCK = BLOCKS.registerBlock(
        "energy_item_runtime_machine",
        MachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<Machine>> TYPE = TYPES.register(
        "energy_item_runtime_machine_entity",
        () -> new BlockEntityType<>(Machine::new, false, BLOCK.get())
    );
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("ei01_real_independent_contours", EnergyItemIntegrationGameTests::independentContours);
        add("ei02_shared_lifecycle_publication", EnergyItemIntegrationGameTests::sharedLifecycle);
        add("ei03_item_modes_and_both_caches", EnergyItemIntegrationGameTests::itemModesAndCaches);
        add(
            "ei04_energy_modes_and_both_caches",
            EnergyItemIntegrationGameTests::energyModesAndCaches
        );
        add(
            "ei05_item_availability_and_replacement",
            EnergyItemIntegrationGameTests::availabilityAndReplacement
        );
        add("ei06_rotation_and_stable_vertical_bindings", EnergyItemIntegrationGameTests::rotation);
        add("ei07_disabled_binding_rotation", EnergyItemIntegrationGameTests::disabledRotation);
        add("ei08_real_owner_replacement", EnergyItemIntegrationGameTests::replaceOwner);
        add("ei09_combined_persistence", EnergyItemIntegrationGameTests::persistence);
        add("ei10_second_participant_open_failure", EnergyItemIntegrationGameTests::openFailure);
        add(
            "ei11_second_participant_rotation_failure",
            EnergyItemIntegrationGameTests::rotationFailure
        );
        add(
            "ei12_unloaded_remote_item_position",
            EnergyItemIntegrationGameTests::unloadedRemotePosition
        );
        add(
            "ei13_shared_rotation_publication",
            EnergyItemIntegrationGameTests::sharedRotationPublication
        );
    }

    private EnergyItemIntegrationGameTests() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        TEST_FUNCTIONS.register(bus);
        bus.addListener(EnergyItemIntegrationGameTests::registerCapabilities);
        bus.addListener(EnergyItemIntegrationGameTests::registerGameTests);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
            Capabilities.Energy.BLOCK,
            TYPE.get(),
            Machine::getEnergyHandlerForSide
        );
        event.registerBlockEntity(
            Capabilities.Item.BLOCK,
            TYPE.get(),
            Machine::getItemHandlerForSide
        );
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "energy_item_runtime/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            id("energy_item_runtime/environment"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (Entry entry : TESTS) {
            event.registerTest(
                entry.id(), new FunctionGameTestInstance(
                    entry.function().getKey(), new TestData<>(
                    environment,
                    id("gametest/empty_3x3x3"),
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

    private static final class MachineBlock extends Block implements EntityBlock {
        MachineBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.@NonNull Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING);
        }

        @Override
        public @NonNull BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state)
        {
            return new Machine(pos, state);
        }
    }

    private record GateObservation(MachineRuntimeState state, boolean open, Direction facing) {}

    private static final class Machine extends AbstractEnergyMachineBlockEntity {
        private final ItemRuntimeParticipant item;
        final List<String> events = new ArrayList<>();
        final List<GateObservation> itemChecks = new ArrayList<>();
        final List<GateObservation> energyChecks = new ArrayList<>();
        final List<ICapabilityInvalidationListener> retainedListeners = new ArrayList<>();
        final Set<ItemPortId> unavailable = new HashSet<>();
        final Set<ItemPortId> absent = new HashSet<>();
        boolean listenersActive = true;
        boolean remoteAvailable;
        RuntimeException itemFailure;
        int energySynchronizations;

        Machine(BlockPos pos, BlockState state) {
            super(TYPE.get(), pos, state, CAPACITY, ENERGY_RULES, ENERGY_TOPOLOGY);
            bindEnergyPortOperations(new EnergyPortOperations() {
                @Override
                public long getStoredEnergy() {return Machine.this.getStoredEnergy();}

                @Override
                public long getCapacity() {return Machine.this.getEnergyCapacity();}

                @Override
                public int insert(
                    @NonNull EnergyPortId portId,
                    int amount,
                    @NonNull TransactionContext transaction
                )
                {
                    return getEnergyComponent().insertEnergy(amount, transaction);
                }

                @Override
                public int extract(
                    @NonNull EnergyPortId portId,
                    int amount,
                    @NonNull TransactionContext transaction
                )
                {
                    return getEnergyComponent().extractEnergy(amount, transaction);
                }
            });
            item = new ItemRuntimeParticipant(
                getRuntimeContext(),
                List.of(
                    new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 64, resource -> true),
                    new ItemSlotDefinition(RESULT, ItemSlotRole.OUTPUT, 64, resource -> true),
                    new ItemSlotDefinition(UNUSED, ItemSlotRole.INPUT, 64, resource -> true)
                ),
                ITEM_RULES,
                ITEM_TOPOLOGY,
                ROUTES,
                this::isStructureReady,
                this::itemAvailable,
                this::itemPresent,
                id -> events.add("item:" + id.value())
            );
            registerRuntimeParticipant(item);
        }

        @Nullable ResourceHandler<ItemResource> getItemHandlerForSide(@Nullable Direction side) {
            return item.getHandlerForSide(side);
        }

        private boolean itemAvailable(PortPoint<ItemPortId> point) {
            GateObservation observation = observation();
            itemChecks.add(observation);
            // Direct providers are safe to inspect while the gate is closed; neither
            // may get as far as a policy availability callback or create a binding.
            if (!observation.open()) {
                for (Direction side : Direction.values()) {
                    require(
                        getEnergyHandlerForSide(side) == null,
                        "FE leaked during Item preparation"
                    );
                    require(getItemHandlerForSide(side) == null, "Item leaked during preparation");
                }
                require(getEnergyPortPolicy().allowsInsert(FE_TOP), "FE not prepared before Item");
            }
            if (itemFailure != null) throw itemFailure;
            return (
                point.localOffset().equals(BlockPos.ZERO) ||
                    (point.portId().equals(ITEM_REMOTE) && remoteAvailable)
            ) && !unavailable.contains(point.portId());
        }

        private boolean itemPresent(ItemPortId id, WorldPortPoint point) {
            // The common context checks the owner chunk/identity; a remote endpoint
            // needs its own non-loading membership check. No remote hatch is installed in this fixture.
            if (!(getLevel() instanceof ServerLevel serverLevel) || absent.contains(id))
                return false;
            BlockPos pos = point.worldPos();
            if (!serverLevel.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4))
                return false;
            return getBlockPos().equals(pos);
        }

        MachineRuntimeState state() {return getMachineRuntimeState();}

        GateObservation observation() {
            return new GateObservation(
                state(),
                getRuntimeContext().runtimeOpen().getAsBoolean(),
                getFacing()
            );
        }

        @Override
        protected void synchronizeEnergyTransferPorts() {
            energySynchronizations++;
            energyChecks.add(observation());
            events.add("fe:sync");
            if (!getRuntimeContext().runtimeOpen().getAsBoolean()) {
                for (Direction side : Direction.values()) {
                    require(
                        getEnergyHandlerForSide(side) == null,
                        "FE leaked during synchronization"
                    );
                    require(
                        getItemHandlerForSide(side) == null,
                        "Item leaked during FE synchronization"
                    );
                }
            }
        }

        @Override
        public void setChanged() {
            events.add("changed");
            super.setChanged();
        }

        @Override
        protected void onEnergyChanged() {events.add("fe:changed");}

        @Override
        protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId id) {
            events.add("fe:" + id.value());
        }

        @Override
        protected void saveAdditional(@NonNull ValueOutput output) {
            super.saveAdditional(output);
            item.save(output);
        }

        @Override
        protected void loadAdditional(@NonNull ValueInput input) {
            super.loadAdditional(input);
            item.load(input);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void check(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    private static void equal(GameTestHelper h, long expected, long actual, String message) {
        check(h, expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static Machine place(GameTestHelper h) {
        h.setBlock(POS, BLOCK.get().defaultBlockState());
        return h.getBlockEntity(POS, Machine.class);
    }

    private static Machine detached(GameTestHelper h) {
        Machine machine = new Machine(h.absolutePos(POS), BLOCK.get().defaultBlockState());
        machine.setLevel(h.getLevel());
        return machine;
    }

    private static void withReady(GameTestHelper h, Consumer<Machine> body) {
        Machine machine = place(h);
        h.runAfterDelay(
            2, () -> {
                check(
                    h,
                    h.getLevel().getBlockEntity(h.absolutePos(POS)) == machine,
                    "Fixture replaced"
                );
                check(
                    h,
                    machine.state() == OPEN && machine.observation().open(),
                    "Runtime not open"
                );
                check(
                    h,
                    fe(h, NORTH) != null && item(h, NORTH) != null,
                    "Missing initial capabilities"
                );
                body.accept(machine);
            }
        );
    }

    private static @Nullable EnergyHandler fe(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.Energy.BLOCK, h.absolutePos(POS), side);
    }

    private static @Nullable ResourceHandler<ItemResource> item(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.Item.BLOCK, h.absolutePos(POS), side);
    }

    private static EnergyHandler requireFe(GameTestHelper h, Direction side) {
        return Objects.requireNonNull(fe(h, side), "Missing FE: " + side);
    }

    private static ResourceHandler<ItemResource> requireItem(GameTestHelper h, Direction side) {
        return Objects.requireNonNull(item(h, side), "Missing Item: " + side);
    }

    private static ItemResource fuel() {
        return ItemResource.of(Items.COAL).with(
            DataComponents.CUSTOM_NAME,
            Component.literal("Saved fuel")
        );
    }

    private static ItemResource result() {return ItemResource.of(Items.IRON_INGOT);}

    private static int insert(EnergyHandler handler, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            int accepted = handler.insert(amount, tx);
            tx.commit();
            return accepted;
        }
    }

    private static int extract(EnergyHandler handler, int amount) {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static int insert(
        ResourceHandler<ItemResource> handler,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int accepted = handler.insert(resource, amount, tx);
            tx.commit();
            return accepted;
        }
    }

    private static int extract(
        ResourceHandler<ItemResource> handler,
        ItemResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(resource, amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static void assertRevoked(GameTestHelper h, EnergyHandler handler) {
        equal(h, 0, handler.getAmountAsLong(), "Revoked FE amount");
        equal(h, 0, handler.getCapacityAsLong(), "Revoked FE capacity");
        equal(h, 0, insert(handler, 1), "Revoked FE insert");
        equal(h, 0, extract(handler, 1), "Revoked FE extract");
    }

    private static void assertRevoked(GameTestHelper h, ResourceHandler<ItemResource> handler) {
        equal(h, 0, handler.size(), "Revoked Item size");
        check(h, ItemResource.EMPTY.equals(handler.getResource(0)), "Revoked Item resource");
        equal(h, 0, handler.getAmountAsLong(0), "Revoked Item amount");
        equal(h, 0, handler.getCapacityAsLong(0, fuel()), "Revoked Item capacity");
        check(h, !handler.isValid(0, fuel()), "Revoked Item accepted resource");
        try (Transaction tx = Transaction.openRoot()) {
            equal(h, 0, handler.insert(0, fuel(), 1, tx), "Revoked Item insert");
            equal(h, 0, handler.extract(0, fuel(), 1, tx), "Revoked Item extract");
        }
    }

    private static void assertClosed(GameTestHelper h, Machine g) {
        check(h, g.state() == CLOSED && !g.observation().open(), "Runtime not closed");
        for (Direction side : Direction.values()) {
            check(h, g.getEnergyHandlerForSide(side) == null, "Closed FE exposed: " + side);
            check(h, g.getItemHandlerForSide(side) == null, "Closed Item exposed: " + side);
        }
    }

    private static void rotate(GameTestHelper h, Machine g, Direction direction) {
        h.setBlock(
            POS,
            g.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction)
        );
        check(h, h.getLevel().getBlockEntity(h.absolutePos(POS)) == g, "Rotation replaced BE");
        check(h, g.observation().facing() == direction, "Rotation not delivered");
    }

    private static void listen(GameTestHelper h, Machine g, Runnable action) {
        ICapabilityInvalidationListener listener = () -> {
            if (!g.listenersActive) return false;
            action.run();
            return true;
        };
        g.retainedListeners.add(listener);
        h.getLevel().registerCapabilityListener(h.absolutePos(POS), listener);
    }

    private static void finish(GameTestHelper h, Machine g) {
        g.listenersActive = false;
        Reference.reachabilityFence(g.retainedListeners);
        h.succeed();
    }

    // IRP-22/28, ITOP-02, MCTX-08: same string IDs and physical points, separate contours.
    private static void independentContours(GameTestHelper h) {
        withReady(
            h, g -> {
                var fe = requireFe(h, NORTH);
                var item = requireItem(h, NORTH);
                check(h, item != g.item.getStorage(), "Raw storage exposed");
                check(h, item instanceof ResourceEndpointHandler<?>, "Not a physical Item endpoint");
                check(
                    h,
                    g.itemChecks.stream().anyMatch(o -> o.state() == OPENING && !o.open()),
                    "Item preparation not observed behind closed gate"
                );
                int sync = g.energySynchronizations;
                equal(h, 600, insert(fe, 600), "FE input");
                equal(h, 0, g.item.getStorage().getAmountAsLong(0), "FE modified Item");
                g.events.clear();
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, 7, item.insert(fuel(), 7, tx), "Tentative Item input");
                    check(h, g.events.isEmpty(), "Dirty before root commit");
                }
                equal(h, 0, item.getAmountAsLong(0), "Item rollback failed");
                check(h, g.events.isEmpty(), "Rollback published changes");
                equal(h, 9, insert(item, fuel(), 9), "Committed Item input");
                check(
                    h,
                    g.events.equals(List.of("changed")),
                    "Unexpected Item events: " + g.events
                );
                equal(h, 600, g.getStoredEnergy(), "Item modified FE");
                equal(h, sync, g.energySynchronizations, "Item content triggered FE sync");
                g.item.getStorage().set(1, result(), 4);
                var output = requireItem(h, SOUTH);
                equal(h, 0, insert(output, result(), 1), "OUTPUT allowed insert");
                equal(h, 3, extract(output, result(), 3), "OUTPUT extraction");
                check(
                    h,
                    g.item.getPortMode(ITEM_FRONT) == ItemPortMode.INPUT &&
                        g.getEnergyPortMode(FE_FRONT) == EnergyPortMode.INPUT,
                    "Modes changed unexpectedly"
                );
                check(h, fe(h, NORTH) == fe && item(h, NORTH) == item, "Stable binding lost");
                finish(h, g);
            }
        );
    }

    // IRP-18/19/22/29, MR-G04..09: common collector deduplication and cached null on open.
    private static void sharedLifecycle(GameTestHelper h) {
        withReady(
            h, g -> {
                var oldFe = requireFe(h, NORTH);
                var oldItem = requireItem(h, NORTH);
                equal(h, 200, insert(oldFe, 200), "Initial FE");
                equal(h, 5, insert(oldItem, fuel(), 5), "Initial items");
                List<GateObservation> publications = new ArrayList<>();
                listen(h, g, () -> publications.add(g.observation()));
                g.onChunkUnloaded();
                assertClosed(h, g);
                check(
                    h,
                    publications.equals(List.of(new GateObservation(CLOSED, false, NORTH))),
                    "Close publication count/gate: " + publications
                );
                assertRevoked(h, oldFe);
                assertRevoked(h, oldItem);
                AtomicInteger feInvalidations = new AtomicInteger();
                AtomicInteger itemInvalidations = new AtomicInteger();
                var feCache = BlockCapabilityCache.create(
                    Capabilities.Energy.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    feInvalidations::incrementAndGet
                );
                var itemCache = BlockCapabilityCache.create(
                    Capabilities.Item.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    itemInvalidations::incrementAndGet
                );
                check(
                    h,
                    feCache.getCapability() == null && itemCache.getCapability() == null,
                    "Closed cache not null"
                );
                publications.clear();
                g.onLoad();
                check(
                    h,
                    publications.equals(List.of(new GateObservation(OPEN, true, NORTH))),
                    "Open publication count/gate: " + publications
                );
                equal(h, 1, feInvalidations.get(), "FE cached null not invalidated");
                equal(h, 1, itemInvalidations.get(), "Item cached null not invalidated");
                h.runAfterDelay(
                    1, () -> {
                        var freshFe = requireFe(h, NORTH);
                        var freshItem = requireItem(h, NORTH);
                        check(
                            h,
                            feCache.getCapability() == freshFe &&
                                itemCache.getCapability() == freshItem,
                            "Cache did not refresh after open"
                        );
                        check(h, freshFe != oldFe && freshItem != oldItem, "Reopen reused binding");
                        equal(h, 200, freshFe.getAmountAsLong(), "Close lost FE");
                        equal(h, 5, freshItem.getAmountAsLong(0), "Close lost items");
                        assertRevoked(h, oldFe);
                        assertRevoked(h, oldItem);
                        finish(h, g);
                    }
                );
            }
        );
    }

    // IRP-13/14/28: active mode change does not invalidate either cache, disable invalidates both.
    private static void itemModesAndCaches(GameTestHelper h) {
        withReady(
            h, g -> {
                AtomicInteger fi = new AtomicInteger(), ii = new AtomicInteger();
                var fc = BlockCapabilityCache.create(
                    Capabilities.Energy.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    fi::incrementAndGet
                );
                var ic = BlockCapabilityCache.create(
                    Capabilities.Item.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    ii::incrementAndGet
                );
                var fe = requireFe(h, NORTH);
                var old = requireItem(h, NORTH);
                check(
                    h,
                    fc.getCapability() == fe && ic.getCapability() == old,
                    "Initial cache identity"
                );
                equal(h, 8, insert(old, fuel(), 8), "Initial items");
                int sync = g.energySynchronizations;
                check(
                    h,
                    g.item.changePortMode(ITEM_FRONT, ItemPortMode.SERVICE),
                    "SERVICE rejected"
                );
                equal(h, 0, fi.get() + ii.get(), "Active mode invalidated cache");
                equal(h, 0, insert(old, fuel(), 1), "SERVICE insertion");
                equal(h, 2, extract(old, fuel(), 2), "SERVICE extraction");
                check(h, ic.getCapability() == old, "Active mode replaced binding");
                check(
                    h,
                    g.item.changePortMode(ITEM_FRONT, ItemPortMode.DISABLED),
                    "Disable rejected"
                );
                equal(h, 1, fi.get(), "Shared FE cache invalidation");
                equal(h, 1, ii.get(), "Item cache invalidation");
                h.runAfterDelay(
                    1, () -> {
                        check(
                            h,
                            ic.getCapability() == null && fc.getCapability() == fe,
                            "Disabled cache state"
                        );
                        equal(h, 6, old.getAmountAsLong(0), "Disabled binding lost read access");
                        equal(h, 0, insert(old, fuel(), 1), "Disabled insert");
                        equal(h, 0, extract(old, fuel(), 1), "Disabled extract");
                        check(
                            h,
                            g.item.changePortMode(ITEM_FRONT, ItemPortMode.INPUT),
                            "Enable rejected"
                        );
                        equal(h, 2, fi.get(), "FE reenable invalidation");
                        equal(h, 2, ii.get(), "Item reenable invalidation");
                        h.runAfterDelay(
                            1, () -> {
                                check(
                                    h,
                                    ic.getCapability() == old && fc.getCapability() == fe,
                                    "Enable replaced binding"
                                );
                                equal(
                                    h,
                                    sync,
                                    g.energySynchronizations,
                                    "Item mode caused FE sync"
                                );
                                check(
                                    h,
                                    g.getEnergyPortMode(FE_FRONT) == EnergyPortMode.INPUT,
                                    "Item changed FE mode"
                                );
                                finish(h, g);
                            }
                        );
                    }
                );
            }
        );
    }

    // ITOP-02, IRP-22/28: FE changes cannot alter Item modes or binding identity.
    private static void energyModesAndCaches(GameTestHelper h) {
        withReady(
            h, g -> {
                AtomicInteger fi = new AtomicInteger(), ii = new AtomicInteger();
                var fc = BlockCapabilityCache.create(
                    Capabilities.Energy.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    fi::incrementAndGet
                );
                var ic = BlockCapabilityCache.create(
                    Capabilities.Item.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    ii::incrementAndGet
                );
                var fe = requireFe(h, NORTH);
                var item = requireItem(h, NORTH);
                check(
                    h,
                    fc.getCapability() == fe && ic.getCapability() == item,
                    "Initial cache identity"
                );
                check(
                    h,
                    g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.OUTPUT),
                    "FE OUTPUT rejected"
                );
                equal(h, 0, fi.get() + ii.get(), "Active FE mode invalidated caches");
                check(
                    h,
                    g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.DISABLED),
                    "FE disable rejected"
                );
                equal(h, 1, fi.get(), "FE cache not invalidated");
                equal(h, 1, ii.get(), "Shared Item cache not invalidated");
                h.runAfterDelay(
                    1, () -> {
                        check(
                            h,
                            fc.getCapability() == null && ic.getCapability() == item,
                            "Disabled FE affected Item"
                        );
                        equal(h, 3, insert(item, fuel(), 3), "Item input blocked by FE");
                        check(
                            h,
                            g.item.getPortMode(ITEM_FRONT) == ItemPortMode.INPUT,
                            "FE changed Item mode"
                        );
                        check(
                            h,
                            g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.INPUT),
                            "FE enable rejected"
                        );
                        h.runAfterDelay(
                            1, () -> {
                                check(
                                    h,
                                    fc.getCapability() == fe && ic.getCapability() == item,
                                    "FE enable replaced binding"
                                );
                                finish(h, g);
                            }
                        );
                    }
                );
            }
        );
    }

    // IRP-12/15/16/28: ordinary availability events and explicit replacement on the same point.
    private static void availabilityAndReplacement(GameTestHelper h) {
        withReady(
            h, g -> {
                var fe = requireFe(h, NORTH);
                var old = requireItem(h, NORTH);
                equal(h, 5, insert(old, fuel(), 5), "Initial Item input");
                int sync = g.energySynchronizations;
                AtomicInteger publications = new AtomicInteger();
                listen(h, g, publications::incrementAndGet);
                g.unavailable.add(ITEM_FRONT);
                g.item.onPortAvailabilityChanged();
                equal(h, 1, publications.get(), "Availability disappearance publication");
                check(h, item(h, NORTH) == null, "Unavailable port still provided");
                equal(h, 0, insert(old, fuel(), 1), "Unavailable held endpoint accepted items");
                equal(h, 5, old.getAmountAsLong(0), "Availability revoked physical reads");
                g.item.onPortAvailabilityChanged();
                equal(h, 1, publications.get(), "Unchanged snapshot published");
                g.unavailable.clear();
                g.item.onPortAvailabilityChanged();
                equal(h, 2, publications.get(), "Availability appearance publication");
                check(h, item(h, NORTH) == old, "Availability revoked binding");
                g.absent.add(ITEM_FRONT);
                assertRevoked(h, old);
                g.absent.clear();
                equal(h, 5, old.getAmountAsLong(0), "Temporary physical loss did not recover");
                g.item.onPortEndpointChanged(ITEM_FRONT);
                equal(h, 3, publications.get(), "Explicit replacement publication");
                var fresh = requireItem(h, NORTH);
                check(h, fresh != old, "Explicit replacement reused binding");
                assertRevoked(h, old);
                equal(h, 5, fresh.getAmountAsLong(0), "Replacement lost items");
                check(h, fe(h, NORTH) == fe, "Item replacement revoked FE");
                equal(h, sync, g.energySynchronizations, "Item events triggered FE sync");
                finish(h, g);
            }
        );
    }

    // IRP-17/21/29, MR-G13..15: real BlockState rotation of both contours.
    private static void rotation(GameTestHelper h) {
        withReady(
            h, g -> {
                var frontFe = requireFe(h, NORTH);
                var frontItem = requireItem(h, NORTH);
                var topFe = requireFe(h, UP);
                var topItem = requireItem(h, UP);
                equal(h, 100, insert(frontFe, 100), "Initial FE");
                equal(h, 4, insert(frontItem, fuel(), 4), "Initial Item");
                g.itemChecks.clear();
                g.energyChecks.clear();
                rotate(h, g, EAST);
                check(
                    h,
                    g.energyChecks.contains(new GateObservation(OPEN, false, EAST)),
                    "FE rotation gate"
                );
                check(
                    h,
                    g.itemChecks.contains(new GateObservation(OPEN, false, EAST)),
                    "Item rotation gate"
                );
                assertRevoked(h, frontFe);
                assertRevoked(h, frontItem);
                check(h, fe(h, NORTH) == null && item(h, NORTH) == null, "Old side exposed");
                check(h, fe(h, UP) == topFe && item(h, UP) == topItem, "Vertical binding replaced");
                equal(h, 20, insert(requireFe(h, EAST), 20), "Rotated FE input");
                equal(h, 2, insert(requireItem(h, EAST), fuel(), 2), "Rotated Item input");
                rotate(h, g, NORTH);
                assertRevoked(h, frontFe);
                assertRevoked(h, frontItem);
                check(
                    h,
                    requireFe(h, NORTH) != frontFe && requireItem(h, NORTH) != frontItem,
                    "Rotation back resurrected bindings"
                );
                equal(h, 120, g.getStoredEnergy(), "Rotation lost FE");
                equal(h, 6, topItem.getAmountAsLong(0), "Rotation lost items");
                finish(h, g);
            }
        );
    }

    // IRP-17: disabled but still physically valid horizontal endpoints must be revoked on rotation.
    private static void disabledRotation(GameTestHelper h) {
        withReady(
            h, g -> {
                var oldFe = requireFe(h, NORTH);
                var oldItem = requireItem(h, NORTH);
                equal(h, 3, insert(oldItem, fuel(), 3), "Initial Item");
                check(h, g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.DISABLED), "Disable FE");
                check(h, g.item.changePortMode(ITEM_FRONT, ItemPortMode.DISABLED), "Disable Item");
                equal(h, 3, oldItem.getAmountAsLong(0), "Disabled Item lost reads");
                rotate(h, g, EAST);
                assertRevoked(h, oldFe);
                assertRevoked(h, oldItem);
                rotate(h, g, NORTH);
                check(h, g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.INPUT), "Enable FE");
                check(h, g.item.changePortMode(ITEM_FRONT, ItemPortMode.INPUT), "Enable Item");
                check(
                    h,
                    requireFe(h, NORTH) != oldFe && requireItem(h, NORTH) != oldItem,
                    "Disabled binding resurrected"
                );
                assertRevoked(h, oldFe);
                assertRevoked(h, oldItem);
                finish(h, g);
            }
        );
    }

    // IRP-21, MR-G08/20: actual owner removal and replacement in ServerLevel.
    private static void replaceOwner(GameTestHelper h) {
        withReady(
            h, old -> {
                var staleFe = requireFe(h, NORTH);
                var staleItem = requireItem(h, NORTH);
                equal(h, 300, insert(staleFe, 300), "Initial FE");
                equal(h, 5, insert(staleItem, fuel(), 5), "Initial Item");
                h.setBlock(POS, Blocks.AIR);
                check(h, old.isRemoved(), "super.setRemoved skipped");
                assertClosed(h, old);
                assertRevoked(h, staleFe);
                assertRevoked(h, staleItem);
                Machine replacement = place(h);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            replacement != old && replacement.state() == OPEN,
                            "Replacement failed"
                        );
                        var freshFe = requireFe(h, NORTH);
                        var freshItem = requireItem(h, NORTH);
                        check(
                            h,
                            freshFe != staleFe && freshItem != staleItem,
                            "Replacement reused endpoints"
                        );
                        equal(h, 0, replacement.getStoredEnergy(), "Inherited FE");
                        equal(h, 0, freshItem.getAmountAsLong(0), "Inherited items");
                        equal(h, 80, insert(freshFe, 80), "Replacement FE input");
                        equal(h, 2, insert(freshItem, fuel(), 2), "Replacement Item input");
                        assertRevoked(h, staleFe);
                        assertRevoked(h, staleItem);
                        equal(h, 300, old.getStoredEnergy(), "Old FE mutated");
                        equal(h, 5, old.item.getStorage().getAmountAsLong(0), "Old items mutated");
                        finish(h, replacement);
                    }
                );
            }
        );
    }

    // INBT-12..15, MR-G19/20: real registry context, combined BE save/load and new installed owner.
    private static void persistence(GameTestHelper h) {
        withReady(
            h, old -> {
                var staleFe = requireFe(h, NORTH);
                var staleItem = requireItem(h, NORTH);
                equal(h, 640, insert(staleFe, 640), "Initial FE");
                equal(h, 11, insert(staleItem, fuel(), 11), "Initial Item");
                old.item.getStorage().set(1, result(), 4);
                check(
                    h,
                    old.changeEnergyPortMode(FE_FRONT, EnergyPortMode.OUTPUT),
                    "FE mode change"
                );
                check(
                    h,
                    old.item.changePortMode(ITEM_FRONT, ItemPortMode.SERVICE),
                    "Item mode change"
                );
                check(
                    h,
                    old.item.changePortMode(ITEM_TOP, ItemPortMode.DISABLED),
                    "Item TOP disable"
                );
                TagValueOutput output = TagValueOutput.createWithContext(
                    ProblemReporter.DISCARDING,
                    h.getLevel().registryAccess()
                );
                old.saveAdditional(output);
                CompoundTag root = output.buildResult();
                check(
                    h,
                    root.get("energy") instanceof CompoundTag &&
                        root.get("energy_ports") instanceof CompoundTag &&
                        root.get("item_storage") instanceof CompoundTag &&
                        root.get("item_ports") instanceof CompoundTag,
                    "Missing combined sections"
                );
                for (String key : List.of("energy_ports", "item_ports")) {
                    CompoundTag ports = root.getCompoundOrEmpty(key);
                    check(
                        h,
                        IntTag.valueOf(1).equals(ports.get("version")) &&
                            ports.get("modes") instanceof CompoundTag,
                        "Invalid port configuration section: " + key
                    );
                }
                h.setBlock(POS, Blocks.AIR);
                assertClosed(h, old);
                Machine restored = new Machine(h.absolutePos(POS), BLOCK.get().defaultBlockState());
                restored.loadAdditional(TagValueInput.create(
                    ProblemReporter.DISCARDING,
                    h.getLevel().registryAccess(),
                    root
                ));
                assertClosed(h, restored);
                check(
                    h,
                    restored.events.isEmpty() &&
                        restored.itemChecks.isEmpty() &&
                        restored.energySynchronizations == 0,
                    "Load triggered runtime callbacks"
                );
                equal(h, 640, restored.getStoredEnergy(), "Restored FE");
                equal(h, 11, restored.item.getStorage().getAmountAsLong(0), "Restored fuel");
                equal(h, 4, restored.item.getStorage().getAmountAsLong(1), "Restored result");
                equal(h, 0, restored.item.getStorage().getAmountAsLong(2), "Restored empty slot");
                check(
                    h,
                    fuel().equals(restored.item.getStorage().getResource(0)),
                    "Lost Data Components"
                );
                check(
                    h,
                    restored.getEnergyPortMode(FE_FRONT) == EnergyPortMode.OUTPUT &&
                        restored.item.getPortMode(ITEM_FRONT) == ItemPortMode.SERVICE,
                    "Restored modes"
                );
                h.setBlock(POS, BLOCK.get().defaultBlockState());
                h.getLevel().setBlockEntity(restored);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            h.getLevel().getBlockEntity(h.absolutePos(POS)) == restored &&
                                restored.state() == OPEN,
                            "Restored owner not open"
                        );
                        var freshFe = requireFe(h, NORTH);
                        var freshItem = requireItem(h, NORTH);
                        check(
                            h,
                            item(h, UP) == null && fe(h, UP) != null,
                            "Restored TOP mode isolation"
                        );
                        check(
                            h,
                            freshFe != staleFe && freshItem != staleItem,
                            "Restored old bindings"
                        );
                        assertRevoked(h, staleFe);
                        assertRevoked(h, staleItem);
                        equal(h, 40, extract(freshFe, 40), "Restored FE OUTPUT");
                        equal(h, 2, extract(freshItem, fuel(), 2), "Restored SERVICE");
                        equal(h, 600, restored.getStoredEnergy(), "Restored FE amount");
                        equal(h, 9, freshItem.getAmountAsLong(0), "Restored Item amount");
                        equal(h, 640, old.getStoredEnergy(), "Old FE changed");
                        equal(h, 11, old.item.getStorage().getAmountAsLong(0), "Old Item changed");
                        finish(h, restored);
                    }
                );
            }
        );
    }

    private static RuntimeException capture(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            return exception;
        }
        throw new AssertionError("Expected RuntimeException");
    }

    // MR-G10/12: a genuine Item preparation failure after FE has already opened.
    // Detached BE avoids propagating injected exceptions into Minecraft automatic callbacks.
    private static void openFailure(GameTestHelper h) {
        Machine g = detached(h);
        RuntimeException failure = new IllegalStateException("Item preparation failure");
        g.itemFailure = failure;
        check(h, capture(g::onLoad) == failure, "Open primary exception replaced");
        assertClosed(h, g);
        check(
            h, g.energyChecks.equals(List.of(
                new GateObservation(OPENING, false, NORTH),
                new GateObservation(CLOSING, false, NORTH)
            )), "FE not cleaned up after second open failure: " + g.energyChecks
        );
        g.itemFailure = null;
        g.onLoad();
        check(
            h,
            g.state() == OPEN && g.observation().open(),
            "Reopen after successful cleanup failed"
        );
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }

    // MR-G16/17: real Item snapshot computation fails during coordinated rotation.
    private static void rotationFailure(GameTestHelper h) {
        Machine g = detached(h);
        g.onLoad();
        g.energyChecks.clear();
        RuntimeException failure = new IllegalStateException("Item rotation failure");
        g.itemFailure = failure;
        check(
            h,
            capture(() -> g.setBlockState(g.getBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, EAST))) == failure,
            "Rotation primary exception replaced"
        );
        assertClosed(h, g);
        check(h, g.observation().facing() == EAST, "Facing rolled back");
        check(
            h,
            g.energyChecks.equals(List.of(
                new GateObservation(OPEN, false, EAST),
                new GateObservation(CLOSING, false, EAST)
            )),
            "FE not cleaned up after Item rotation failure: " + g.energyChecks
        );
        g.itemFailure = null;
        g.onLoad();
        check(
            h,
            g.state() == OPEN && g.observation().facing() == EAST,
            "Reopen at new facing failed"
        );
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }

    // IRP-11/21, MR-G18: intentionally report a remote point as logically available
    // without installing a hatch, to exercise the real Item snapshot and non-loading gate.
    private static void unloadedRemotePosition(GameTestHelper h) {
        withReady(
            h, g -> {
                WorldPortPoint remote = ITEM_TOPOLOGY.resolvePort(
                    ITEM_REMOTE,
                    g.getBlockPos(),
                    NORTH
                ).orElseThrow();
                BlockPos pos = remote.worldPos();
                check(h, !loaded(h, pos), "Remote test chunk unexpectedly loaded");
                g.remoteAvailable = true;
                int sync = g.energySynchronizations;
                check(
                    h,
                    g.item.changePortMode(ITEM_REMOTE, ItemPortMode.INPUT),
                    "Remote enable rejected"
                );
                check(h, !loaded(h, pos), "Item publication loaded remote chunk");
                var remoteHandler = g.item.getHandlerAt(pos, remote.outwardFace());
                check(h, remoteHandler != null, "Missing logically exposed remote wrapper");
                assertRevoked(h, remoteHandler);
                check(h, !loaded(h, pos), "Remote validity loaded chunk");
                equal(h, sync, g.energySynchronizations, "Remote Item change triggered FE sync");
                g.onChunkUnloaded();
                assertClosed(h, g);
                check(h, !loaded(h, pos), "Close publication loaded remote chunk");
                g.onLoad();
                check(h, !loaded(h, pos), "Open publication loaded remote chunk");
                assertRevoked(h, remoteHandler);
                finish(h, g);
            }
        );
    }

    private static boolean loaded(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    // MR-G13/14, IRP-22/29: use direct BlockState callback to isolate the
    // coordinator's publication from additional vanilla block-update invalidations.
    private static void sharedRotationPublication(GameTestHelper h) {
        Machine g = detached(h);
        g.onLoad();
        g.itemChecks.clear();
        g.energyChecks.clear();
        List<GateObservation> publications = new ArrayList<>();
        listen(h, g, () -> publications.add(g.observation()));
        g.setBlockState(g.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, EAST));
        check(
            h,
            publications.equals(List.of(new GateObservation(OPEN, true, EAST))),
            "Rotation publication duplicated or premature: " + publications
        );
        check(
            h,
            g.energyChecks.equals(List.of(new GateObservation(OPEN, false, EAST))),
            "Unexpected FE rotation synchronization"
        );
        check(
            h,
            g.itemChecks.contains(new GateObservation(OPEN, false, EAST)),
            "Item not reconciled behind common gate"
        );
        g.listenersActive = false;
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }
}
