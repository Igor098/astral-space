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
import net.minecraft.world.level.material.Fluids;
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
import net.neoforged.neoforge.transfer.fluid.FluidResource;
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
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortId;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortRoute;
import ru.greatdragonx.astralspace.common.fluid.runtime.FluidRuntimeParticipant;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankRole;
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
import ru.greatdragonx.astralspace.gametest.support.world.GameTestNeighborObserverBlock;

import java.lang.ref.Reference;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static net.minecraft.core.Direction.*;
import static ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState.*;

/**
 * Real FE, Item and Fluid participants on a single registered test BE.
 * Existing FE + Item and Machine Core tests remain independent.
 * Callback-level unload/reopen is not physical chunk IO or disk restart.
 */
public final class EnergyItemFluidIntegrationGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final long CAPACITY = 10_000L;
    // Identical strings and world points intentionally belong to distinct resource contours.
    private static final EnergyPortId FE_FRONT = new EnergyPortId("front");
    private static final EnergyPortId FE_TOP = new EnergyPortId("top");
    private static final ItemPortId ITEM_FRONT = new ItemPortId("front");
    private static final ItemPortId ITEM_TOP = new ItemPortId("top");
    private static final ItemPortId ITEM_BACK = new ItemPortId("back");
    private static final FluidPortId FLUID_FRONT = new FluidPortId("front");
    private static final FluidPortId FLUID_TOP = new FluidPortId("top");
    private static final FluidPortId FLUID_BACK = new FluidPortId("back");
    private static final FluidPortId FLUID_REMOTE = new FluidPortId("remote");
    private static final FluidTankId FLUID_FUEL = new FluidTankId("fuel");
    private static final FluidTankId FLUID_RESULT = new FluidTankId("result");
    private static final FluidTankId FLUID_UNUSED = new FluidTankId("unused");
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
        )
    )
    );
    private static final PortTopology<ItemPortId> ITEM_TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(ITEM_FRONT, BlockPos.ZERO, NORTH),
        new PortPoint<>(ITEM_TOP, BlockPos.ZERO, UP),
        new PortPoint<>(ITEM_BACK, BlockPos.ZERO, SOUTH)
    ));
    private static final Map<ItemPortId, ItemPortRoute> ITEM_ROUTES = Map.of(
        ITEM_FRONT,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of(FUEL)),
        ITEM_TOP,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of()),
        ITEM_BACK,
        new ItemPortRoute(List.of(), List.of(RESULT), List.of())
    );

    private static final PortRules<FluidPortId, FluidPortMode> FLUID_RULES = new PortRules<>(
        PortRules.ConfigurationType.CONFIGURABLE, List.of(
        new PortRule<>(
            FLUID_FRONT,
            FluidPortMode.INPUT,
            Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE, FluidPortMode.DISABLED)
        ),
        new PortRule<>(
            FLUID_TOP,
            FluidPortMode.INPUT,
            Set.of(FluidPortMode.INPUT, FluidPortMode.DISABLED)
        ),
        new PortRule<>(
            FLUID_BACK,
            FluidPortMode.OUTPUT,
            Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
        ),
        new PortRule<>(
            FLUID_REMOTE,
            FluidPortMode.DISABLED,
            Set.of(FluidPortMode.INPUT, FluidPortMode.DISABLED)
        )
    )
    );
    private static final PortTopology<FluidPortId> FLUID_TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(FLUID_FRONT, BlockPos.ZERO, NORTH),
        new PortPoint<>(FLUID_TOP, BlockPos.ZERO, UP),
        new PortPoint<>(FLUID_BACK, BlockPos.ZERO, SOUTH),
        new PortPoint<>(FLUID_REMOTE, REMOTE_OFFSET, EAST)
    ));
    private static final Map<FluidPortId, FluidPortRoute> FLUID_ROUTES = Map.of(
        FLUID_FRONT,
        new FluidPortRoute(List.of(FLUID_FUEL), List.of(), List.of(FLUID_FUEL)),
        FLUID_TOP,
        new FluidPortRoute(List.of(FLUID_FUEL), List.of(), List.of()),
        FLUID_BACK,
        new FluidPortRoute(List.of(), List.of(FLUID_RESULT), List.of()),
        FLUID_REMOTE,
        new FluidPortRoute(List.of(FLUID_FUEL), List.of(), List.of())
    );

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(
        AstralSpaceGameTestMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredBlock<MachineBlock> BLOCK = BLOCKS.registerBlock(
        "energy_item_fluid_runtime_machine",
        MachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<Machine>> TYPE = TYPES.register(
        "energy_item_fluid_runtime_machine_entity",
        () -> new BlockEntityType<>(Machine::new, false, BLOCK.get())
    );
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("eif01_independent_contours", EnergyItemFluidIntegrationGameTests::independentContours);
        add("eif02_shared_lifecycle", EnergyItemFluidIntegrationGameTests::sharedLifecycle);
        add(
            "eif03_fluid_modes_and_caches",
            EnergyItemFluidIntegrationGameTests::fluidModesAndCaches
        );
        add(
            "eif04_other_modes_and_fluid_cache",
            EnergyItemFluidIntegrationGameTests::otherModesAndCaches
        );
        add(
            "eif05_availability_and_replacement",
            EnergyItemFluidIntegrationGameTests::availabilityAndReplacement
        );
        add("eif06_rotation_and_vertical_bindings", EnergyItemFluidIntegrationGameTests::rotation);
        add("eif07_real_owner_replacement", EnergyItemFluidIntegrationGameTests::replaceOwner);
        add("eif08_combined_persistence", EnergyItemFluidIntegrationGameTests::persistence);
        add(
            "eif09_third_participant_open_failure",
            EnergyItemFluidIntegrationGameTests::openFailure
        );
        add(
            "eif10_third_participant_rotation_failure",
            EnergyItemFluidIntegrationGameTests::rotationFailure
        );
        add(
            "eif11_unloaded_remote_fluid_position",
            EnergyItemFluidIntegrationGameTests::unloadedRemotePosition
        );
        add(
            "eif12_shared_rotation_publication",
            EnergyItemFluidIntegrationGameTests::sharedRotationPublication
        );
    }

    private EnergyItemFluidIntegrationGameTests() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        TEST_FUNCTIONS.register(bus);
        bus.addListener(EnergyItemFluidIntegrationGameTests::registerCapabilities);
        bus.addListener(EnergyItemFluidIntegrationGameTests::registerGameTests);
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
        event.registerBlockEntity(
            Capabilities.Fluid.BLOCK,
            TYPE.get(),
            Machine::getFluidHandlerForSide
        );
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "energy_item_fluid_runtime/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            id(
                "energy_item_fluid_runtime/environment"),
            new TestEnvironmentDefinition.AllOf(List.of())
        );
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
        private final FluidRuntimeParticipant fluid;
        final List<String> events = new ArrayList<>();
        final List<GateObservation> itemChecks = new ArrayList<>();
        final List<GateObservation> fluidChecks = new ArrayList<>();
        final List<GateObservation> energyChecks = new ArrayList<>();
        final List<ICapabilityInvalidationListener> retainedListeners = new ArrayList<>();
        final Set<FluidPortId> unavailable = new HashSet<>();
        final Set<FluidPortId> absent = new HashSet<>();
        boolean listenersActive = true;
        boolean remoteAvailable;
        RuntimeException fluidFailure;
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
                ITEM_ROUTES,
                this::isStructureReady,
                this::itemAvailable,
                this::itemPresent,
                id -> events.add("item:" + id.value())
            );
            registerRuntimeParticipant(item);
            fluid = new FluidRuntimeParticipant(
                getRuntimeContext(),
                List.of(
                    new FluidTankDefinition(
                        FLUID_FUEL,
                        FluidTankRole.INPUT,
                        8_000,
                        resource -> true
                    ),
                    new FluidTankDefinition(
                        FLUID_RESULT,
                        FluidTankRole.OUTPUT,
                        4_000,
                        resource -> true
                    ),
                    new FluidTankDefinition(
                        FLUID_UNUSED,
                        FluidTankRole.INPUT,
                        2_000,
                        resource -> true
                    )
                ),
                FLUID_RULES,
                FLUID_TOPOLOGY,
                FLUID_ROUTES,
                this::isStructureReady,
                this::fluidAvailable,
                this::fluidPresent,
                id -> events.add("fluid:" + id.value())
            );
            registerRuntimeParticipant(fluid);
        }

        @Nullable ResourceHandler<FluidResource> getFluidHandlerForSide(@Nullable Direction side) {
            return fluid.getHandlerForSide(side);
        }

        private boolean fluidAvailable(PortPoint<FluidPortId> point) {
            GateObservation observation = observation();
            fluidChecks.add(observation);
            if (!observation.open()) {
                for (Direction side : Direction.values()) {
                    require(
                        getEnergyHandlerForSide(side) == null,
                        "FE leaked during Fluid preparation"
                    );
                    require(
                        getItemHandlerForSide(side) == null,
                        "Item leaked during Fluid preparation"
                    );
                    require(
                        getFluidHandlerForSide(side) == null,
                        "Fluid leaked during preparation"
                    );
                }
            }
            if (fluidFailure != null) throw fluidFailure;
            return (
                point.localOffset().equals(BlockPos.ZERO) ||
                    (point.portId().equals(FLUID_REMOTE) && remoteAvailable)
            ) && !unavailable.contains(point.portId());
        }

        private boolean fluidPresent(FluidPortId id, WorldPortPoint point) {
            if (!(getLevel() instanceof ServerLevel serverLevel) || absent.contains(id))
                return false;
            BlockPos pos = point.worldPos();
            if (!serverLevel.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4))
                return false;
            return getBlockPos().equals(pos);
        }

        @Nullable ResourceHandler<ItemResource> getItemHandlerForSide(@Nullable Direction side) {
            return item.getHandlerForSide(side);
        }

        private boolean itemAvailable(PortPoint<ItemPortId> point) {
            GateObservation observation = observation();
            itemChecks.add(observation);
            // Direct providers are safe to inspect while the gate is closed; none
            // may get as far as a policy availability callback or create a binding.
            if (!observation.open()) {
                for (Direction side : Direction.values()) {
                    require(
                        getEnergyHandlerForSide(side) == null,
                        "FE leaked during Item preparation"
                    );
                    require(getItemHandlerForSide(side) == null, "Item leaked during preparation");
                    require(
                        getFluidHandlerForSide(side) == null,
                        "Fluid leaked during Item preparation"
                    );
                }
                require(getEnergyPortPolicy().allowsInsert(FE_TOP), "FE not prepared before Item");
            }
            return point.localOffset().equals(BlockPos.ZERO);
        }

        private boolean itemPresent(ItemPortId id, WorldPortPoint point) {
            if (!(getLevel() instanceof ServerLevel serverLevel)) return false;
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
                    require(
                        getFluidHandlerForSide(side) == null,
                        "Fluid leaked during FE synchronization"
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
            fluid.save(output);
        }

        @Override
        protected void loadAdditional(@NonNull ValueInput input) {
            super.loadAdditional(input);
            item.load(input);
            fluid.load(input);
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
                    fe(h, NORTH) != null && item(h, NORTH) != null && fluid(h, NORTH) != null,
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

    private static @Nullable ResourceHandler<FluidResource> fluid(GameTestHelper h, Direction side)
    {
        return h.getLevel().getCapability(Capabilities.Fluid.BLOCK, h.absolutePos(POS), side);
    }

    private static ResourceHandler<FluidResource> requireFluid(GameTestHelper h, Direction side) {
        return Objects.requireNonNull(fluid(h, side), "Missing Fluid: " + side);
    }

    private static FluidResource lava() {
        return FluidResource.of(Fluids.LAVA).with(
            DataComponents.CUSTOM_NAME,
            Component.literal("Saved lava")
        );
    }

    private static FluidResource water() {
        return FluidResource.of(Fluids.WATER);
    }

    private static int insertFluid(
        ResourceHandler<FluidResource> handler,
        FluidResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int accepted = handler.insert(resource, amount, tx);
            tx.commit();
            return accepted;
        }
    }

    private static int extractFluid(
        ResourceHandler<FluidResource> handler,
        FluidResource resource,
        int amount
    )
    {
        try (Transaction tx = Transaction.openRoot()) {
            int extracted = handler.extract(resource, amount, tx);
            tx.commit();
            return extracted;
        }
    }

    private static void assertFluidRevoked(GameTestHelper h, ResourceHandler<FluidResource> handler)
    {
        check(h, handler != null, "Missing revoked Fluid binding");
        equal(h, 0, handler.size(), "Revoked Fluid size");
        check(h, FluidResource.EMPTY.equals(handler.getResource(0)), "Revoked Fluid resource");
        equal(h, 0, handler.getAmountAsLong(0), "Revoked Fluid amount");
        equal(h, 0, handler.getCapacityAsLong(0, lava()), "Revoked Fluid capacity");
        check(h, !handler.isValid(0, lava()), "Revoked Fluid accepted resource");
        try (Transaction tx = Transaction.openRoot()) {
            equal(h, 0, handler.insert(0, lava(), 100, tx), "Revoked Fluid insert");
            equal(h, 0, handler.extract(0, lava(), 100, tx), "Revoked Fluid extract");
        }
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
            check(h, g.getFluidHandlerForSide(side) == null, "Closed Fluid exposed: " + side);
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

    // Same physical face and string ID, but independent resource storage, modes and bindings.
    private static void independentContours(GameTestHelper h) {
        withReady(
            h, g -> {
                var energy = requireFe(h, NORTH);
                var items = requireItem(h, NORTH);
                var liquids = requireFluid(h, NORTH);
                check(
                    h,
                    liquids instanceof ResourceEndpointHandler<?> && liquids != g.fluid.getStorage(),
                    "Raw Fluid storage exposed"
                );
                check(
                    h,
                    g.fluidChecks.stream().anyMatch(o -> o.state() == OPENING && !o.open()),
                    "Fluid preparation was not observed behind closed gate"
                );
                equal(h, 600, insert(energy, 600), "FE input");
                equal(h, 9, insert(items, fuel(), 9), "Item input");
                equal(h, 0, liquids.getAmountAsLong(0), "Non-Fluid input changed tank");
                int sync = g.energySynchronizations;
                g.events.clear();
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, 700, liquids.insert(lava(), 700, tx), "Tentative Fluid input");
                    equal(
                        h,
                        700,
                        requireFluid(h, UP).getAmountAsLong(0),
                        "Shared tank not visible"
                    );
                    check(h, g.events.isEmpty(), "Dirty before root commit");
                }
                equal(h, 0, liquids.getAmountAsLong(0), "Fluid rollback");
                check(h, g.events.isEmpty(), "Rollback published changes");
                equal(h, 900, insertFluid(liquids, lava(), 900), "Committed Fluid input");
                check(h, g.events.equals(List.of("changed")), "Fluid commit events: " + g.events);
                equal(h, 600, g.getStoredEnergy(), "Fluid changed FE");
                equal(h, 9, items.getAmountAsLong(0), "Fluid changed items");
                g.fluid.getStorage().set(1, water(), 500);
                var output = requireFluid(h, SOUTH);
                equal(h, 0, insertFluid(output, water(), 100), "OUTPUT accepted insert");
                equal(h, 300, extractFluid(output, water(), 300), "OUTPUT extraction");
                equal(h, 200, g.fluid.getStorage().getAmountAsLong(1), "Output tank");
                equal(h, 900, liquids.getAmountAsLong(0), "Output changed fuel tank");
                equal(h, sync, g.energySynchronizations, "Fluid contents caused FE sync");
                check(
                    h,
                    fe(h, NORTH) == energy && item(h, NORTH) == items && fluid(h, NORTH) == liquids,
                    "Stable bindings lost"
                );
                check(
                    h,
                    g.fluid.getPortMode(FLUID_FRONT) == FluidPortMode.INPUT &&
                        g.item.getPortMode(ITEM_FRONT) == ItemPortMode.INPUT &&
                        g.getEnergyPortMode(FE_FRONT) == EnergyPortMode.INPUT,
                    "Modes changed"
                );
                finish(h, g);
            }
        );
    }

    // Callback-level unload/reopen, real capability caches, common positional deduplication.
    private static void sharedLifecycle(GameTestHelper h) {
        withReady(
            h, g -> {
                var oldFe = requireFe(h, NORTH);
                var oldItem = requireItem(h, NORTH);
                var oldFluid = requireFluid(h, NORTH);
                equal(h, 200, insert(oldFe, 200), "Initial FE");
                equal(h, 5, insert(oldItem, fuel(), 5), "Initial items");
                equal(h, 700, insertFluid(oldFluid, lava(), 700), "Initial fluid");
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
                assertFluidRevoked(h, oldFluid);

                AtomicInteger fi = new AtomicInteger(), ii = new AtomicInteger(), li =
                    new AtomicInteger();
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
                var lc = BlockCapabilityCache.create(
                    Capabilities.Fluid.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    li::incrementAndGet
                );
                check(
                    h,
                    fc.getCapability() == null &&
                        ic.getCapability() == null &&
                        lc.getCapability() == null,
                    "Closed caches not null"
                );
                publications.clear();
                g.onLoad();
                check(
                    h,
                    publications.equals(List.of(new GateObservation(OPEN, true, NORTH))),
                    "Open publication count/gate: " + publications
                );
                equal(h, 1, fi.get(), "FE cached null not invalidated");
                equal(h, 1, ii.get(), "Item cached null not invalidated");
                equal(h, 1, li.get(), "Fluid cached null not invalidated");
                h.runAfterDelay(
                    1, () -> {
                        var newFe = requireFe(h, NORTH);
                        var newItem = requireItem(h, NORTH);
                        var newFluid = requireFluid(h, NORTH);
                        check(
                            h,
                            fc.getCapability() == newFe &&
                                ic.getCapability() == newItem &&
                                lc.getCapability() == newFluid,
                            "Caches did not refresh after reopen"
                        );
                        check(
                            h,
                            newFe != oldFe && newItem != oldItem && newFluid != oldFluid,
                            "Reopen reused binding"
                        );
                        equal(h, 200, newFe.getAmountAsLong(), "Close lost FE");
                        equal(h, 5, newItem.getAmountAsLong(0), "Close lost items");
                        equal(h, 700, newFluid.getAmountAsLong(0), "Close lost fluid");
                        assertRevoked(h, oldFe);
                        assertRevoked(h, oldItem);
                        assertFluidRevoked(h, oldFluid);
                        finish(h, g);
                    }
                );
            }
        );
    }

    // Active mode switches notify neighbors without invalidating; visibility changes invalidate all
    // caches at the shared position but must not replace the other two resource bindings.
    private static void fluidModesAndCaches(GameTestHelper h) {
        var observer = GameTestNeighborObserverBlock.place(h, POS.relative(NORTH));
        withReady(
            h, g -> {
                AtomicInteger fi = new AtomicInteger(), ii = new AtomicInteger(), li =
                    new AtomicInteger();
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
                var lc = BlockCapabilityCache.create(
                    Capabilities.Fluid.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    li::incrementAndGet
                );
                var energy = requireFe(h, NORTH);
                var items = requireItem(h, NORTH);
                var old = requireFluid(h, NORTH);
                check(
                    h,
                    fc.getCapability() == energy &&
                        ic.getCapability() == items &&
                        lc.getCapability() == old,
                    "Initial cache identity"
                );
                equal(h, 800, insertFluid(old, lava(), 800), "Initial fluid");
                int sync = g.energySynchronizations;
                List<String> notifications = new ArrayList<>();
                listen(h, g, () -> notifications.add("invalidate"));
                observer.observe(source -> {
                    if (source != BLOCK.get()) return;
                    notifications.add("neighbor");
                    var mode = g.fluid.getPortMode(FLUID_FRONT);
                    check(
                        h,
                        mode == FluidPortMode.SERVICE || mode == FluidPortMode.DISABLED,
                        "Neighbor observed stale mode"
                    );
                    check(
                        h,
                        fluid(h, NORTH) == (mode == FluidPortMode.SERVICE ? old : null),
                        "Neighbor observed stale Fluid exposure"
                    );
                });
                try {
                    check(
                        h,
                        g.fluid.changePortMode(FLUID_FRONT, FluidPortMode.SERVICE),
                        "SERVICE rejected"
                    );
                    equal(h, 0, fi.get() + ii.get() + li.get(), "Active mode invalidated caches");
                    check(
                        h,
                        notifications.equals(List.of("neighbor")),
                        "Active mode notifications: " + notifications
                    );
                    equal(h, 0, insertFluid(old, lava(), 100), "SERVICE insertion");
                    equal(h, 200, extractFluid(old, lava(), 200), "SERVICE extraction");
                    check(h, lc.getCapability() == old, "Active mode replaced binding");
                    notifications.clear();
                    check(
                        h,
                        g.fluid.changePortMode(FLUID_FRONT, FluidPortMode.DISABLED),
                        "Disable rejected"
                    );
                    check(
                        h,
                        notifications.equals(List.of("invalidate", "neighbor")),
                        "Disable notification order: " + notifications
                    );
                    equal(h, 1, fi.get(), "Shared FE cache invalidation");
                    equal(h, 1, ii.get(), "Shared Item cache invalidation");
                    equal(h, 1, li.get(), "Fluid cache invalidation");
                } finally {
                    observer.disarm();
                }
                h.runAfterDelay(
                    1, () -> {
                        check(
                            h,
                            lc.getCapability() == null &&
                                fc.getCapability() == energy &&
                                ic.getCapability() == items,
                            "Disabled cache state"
                        );
                        equal(h, 600, old.getAmountAsLong(0), "Disabled binding lost read access");
                        equal(h, 0, insertFluid(old, lava(), 100), "Disabled insert");
                        equal(h, 0, extractFluid(old, lava(), 100), "Disabled extract");
                        check(
                            h,
                            g.fluid.changePortMode(FLUID_FRONT, FluidPortMode.INPUT),
                            "Enable rejected"
                        );
                        equal(h, 2, fi.get(), "FE reenable invalidation");
                        equal(h, 2, ii.get(), "Item reenable invalidation");
                        equal(h, 2, li.get(), "Fluid reenable invalidation");
                        h.runAfterDelay(
                            1, () -> {
                                check(
                                    h,
                                    lc.getCapability() == old &&
                                        fc.getCapability() == energy &&
                                        ic.getCapability() == items,
                                    "Enable replaced binding"
                                );
                                equal(
                                    h,
                                    sync,
                                    g.energySynchronizations,
                                    "Fluid mode caused FE sync"
                                );
                                check(
                                    h,
                                    g.getEnergyPortMode(FE_FRONT) == EnergyPortMode.INPUT &&
                                        g.item.getPortMode(ITEM_FRONT) == ItemPortMode.INPUT,
                                    "Fluid changed foreign modes"
                                );
                                finish(h, g);
                            }
                        );
                    }
                );
            }
        );
    }

    // FE and Item visibility changes also invalidate the position-scoped Fluid cache,
    // yet the resource-specific Fluid binding and policy remain unchanged.
    private static void otherModesAndCaches(GameTestHelper h) {
        withReady(
            h, g -> {
                AtomicInteger li = new AtomicInteger();
                var lc = BlockCapabilityCache.create(
                    Capabilities.Fluid.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    NORTH,
                    () -> !g.isRemoved(),
                    li::incrementAndGet
                );
                var old = requireFluid(h, NORTH);
                check(h, lc.getCapability() == old, "Initial Fluid cache");
                check(
                    h,
                    g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.OUTPUT),
                    "FE OUTPUT rejected"
                );
                check(
                    h,
                    g.item.changePortMode(ITEM_FRONT, ItemPortMode.SERVICE),
                    "Item SERVICE rejected"
                );
                equal(h, 0, li.get(), "Active foreign modes invalidated Fluid cache");
                check(
                    h,
                    g.changeEnergyPortMode(FE_FRONT, EnergyPortMode.DISABLED),
                    "FE disable rejected"
                );
                equal(h, 1, li.get(), "Shared FE position did not invalidate Fluid cache");
                h.runAfterDelay(
                    1, () -> {
                        check(
                            h,
                            fe(h, NORTH) == null && lc.getCapability() == old,
                            "FE mode affected Fluid"
                        );
                        equal(h, 500, insertFluid(old, lava(), 500), "FE blocked Fluid input");
                        check(
                            h,
                            g.item.changePortMode(ITEM_FRONT, ItemPortMode.DISABLED),
                            "Item disable rejected"
                        );
                        equal(
                            h,
                            2,
                            li.get(),
                            "Shared Item position did not invalidate Fluid cache"
                        );
                        h.runAfterDelay(
                            1, () -> {
                                check(
                                    h,
                                    item(h, NORTH) == null && lc.getCapability() == old,
                                    "Item mode affected Fluid"
                                );
                                equal(
                                    h,
                                    300,
                                    insertFluid(old, lava(), 300),
                                    "Item blocked Fluid input"
                                );
                                equal(h, 800, old.getAmountAsLong(0), "Fluid contents");
                                check(
                                    h,
                                    g.fluid.getPortMode(FLUID_FRONT) == FluidPortMode.INPUT,
                                    "Foreign modes changed Fluid"
                                );
                                finish(h, g);
                            }
                        );
                    }
                );
            }
        );
    }

    private static void availabilityAndReplacement(GameTestHelper h) {
        withReady(
            h, g -> {
                var energy = requireFe(h, NORTH);
                var items = requireItem(h, NORTH);
                var old = requireFluid(h, NORTH);
                equal(h, 500, insertFluid(old, lava(), 500), "Initial Fluid input");
                int sync = g.energySynchronizations;
                AtomicInteger publications = new AtomicInteger();
                listen(h, g, publications::incrementAndGet);
                g.unavailable.add(FLUID_FRONT);
                g.fluid.onPortAvailabilityChanged();
                equal(h, 1, publications.get(), "Availability disappearance publication");
                check(h, fluid(h, NORTH) == null, "Unavailable port still provided");
                equal(
                    h,
                    0,
                    insertFluid(old, lava(), 100),
                    "Unavailable held endpoint accepted fluid"
                );
                equal(h, 500, old.getAmountAsLong(0), "Availability revoked physical reads");
                g.fluid.onPortAvailabilityChanged();
                equal(h, 1, publications.get(), "Unchanged snapshot published");
                g.unavailable.clear();
                g.fluid.onPortAvailabilityChanged();
                equal(h, 2, publications.get(), "Availability appearance publication");
                check(h, fluid(h, NORTH) == old, "Availability revoked binding");
                g.absent.add(FLUID_FRONT);
                assertFluidRevoked(h, old);
                g.absent.clear();
                equal(h, 500, old.getAmountAsLong(0), "Temporary physical loss did not recover");
                g.fluid.onPortEndpointChanged(FLUID_FRONT);
                equal(h, 3, publications.get(), "Explicit replacement publication");
                var fresh = requireFluid(h, NORTH);
                check(h, fresh != old, "Explicit replacement reused binding");
                assertFluidRevoked(h, old);
                equal(h, 500, fresh.getAmountAsLong(0), "Replacement lost fluid");
                check(
                    h,
                    fe(h, NORTH) == energy && item(h, NORTH) == items,
                    "Fluid replacement revoked foreign bindings"
                );
                equal(h, sync, g.energySynchronizations, "Fluid events triggered FE sync");
                finish(h, g);
            }
        );
    }

    // Real BlockState rotation, including a disabled-but-still-physically-valid held binding.
    private static void rotation(GameTestHelper h) {
        withReady(
            h, g -> {
                var frontFe = requireFe(h, NORTH);
                var frontItem = requireItem(h, NORTH);
                var frontFluid = requireFluid(h, NORTH);
                var backFluid = requireFluid(h, SOUTH);
                var topFe = requireFe(h, UP);
                var topItem = requireItem(h, UP);
                var topFluid = requireFluid(h, UP);
                equal(h, 100, insert(frontFe, 100), "Initial FE");
                equal(h, 4, insert(frontItem, fuel(), 4), "Initial items");
                equal(h, 700, insertFluid(frontFluid, lava(), 700), "Initial fluid");
                check(
                    h,
                    g.fluid.changePortMode(FLUID_FRONT, FluidPortMode.DISABLED),
                    "Disable Fluid"
                );
                equal(h, 700, frontFluid.getAmountAsLong(0), "Disabled Fluid lost reads");
                g.fluidChecks.clear();
                rotate(h, g, EAST);
                check(
                    h,
                    g.fluidChecks.contains(new GateObservation(OPEN, false, EAST)),
                    "Fluid rotation gate"
                );
                assertRevoked(h, frontFe);
                assertRevoked(h, frontItem);
                assertFluidRevoked(h, frontFluid);
                assertFluidRevoked(h, backFluid);
                check(
                    h,
                    requireFluid(h, WEST) != backFluid,
                    "Active output binding survived rotation"
                );
                check(
                    h,
                    fe(h, NORTH) == null && item(h, NORTH) == null && fluid(h, NORTH) == null,
                    "Old side exposed"
                );
                check(
                    h,
                    fe(h, UP) == topFe && item(h, UP) == topItem && fluid(h, UP) == topFluid,
                    "Vertical binding replaced"
                );
                check(h, fluid(h, EAST) == null, "Disabled rotated port exposed");
                check(
                    h,
                    g.fluid.changePortMode(FLUID_FRONT, FluidPortMode.INPUT),
                    "Enable rotated Fluid"
                );
                var rotatedFluid = requireFluid(h, EAST);
                check(h, rotatedFluid != frontFluid, "Rotation reused Fluid binding");
                equal(h, 300, insertFluid(rotatedFluid, lava(), 300), "Rotated Fluid input");
                rotate(h, g, NORTH);
                assertFluidRevoked(h, frontFluid);
                assertFluidRevoked(h, rotatedFluid);
                check(
                    h,
                    requireFluid(h, NORTH) != frontFluid,
                    "Rotation back resurrected Fluid binding"
                );
                check(
                    h,
                    fluid(h, UP) == topFluid && fe(h, UP) == topFe && item(h, UP) == topItem,
                    "Return rotation replaced vertical binding"
                );
                equal(h, 100, g.getStoredEnergy(), "Rotation lost FE");
                equal(h, 4, topItem.getAmountAsLong(0), "Rotation lost items");
                equal(h, 1_000, topFluid.getAmountAsLong(0), "Rotation lost fluid");
                finish(h, g);
            }
        );
    }

    // Actual removal and creation in the same world position, not merely a simulated predicate.
    private static void replaceOwner(GameTestHelper h) {
        withReady(
            h, old -> {
                var staleFe = requireFe(h, NORTH);
                var staleItem = requireItem(h, NORTH);
                var staleFluid = requireFluid(h, NORTH);
                equal(h, 300, insert(staleFe, 300), "Initial FE");
                equal(h, 5, insert(staleItem, fuel(), 5), "Initial items");
                equal(h, 500, insertFluid(staleFluid, lava(), 500), "Initial fluid");
                h.setBlock(POS, Blocks.AIR);
                check(h, old.isRemoved(), "super.setRemoved skipped");
                assertClosed(h, old);
                assertRevoked(h, staleFe);
                assertRevoked(h, staleItem);
                assertFluidRevoked(h, staleFluid);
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
                        var freshFluid = requireFluid(h, NORTH);
                        check(
                            h,
                            freshFe != staleFe &&
                                freshItem != staleItem &&
                                freshFluid != staleFluid,
                            "Replacement reused endpoints"
                        );
                        equal(h, 0, replacement.getStoredEnergy(), "Inherited FE");
                        equal(h, 0, freshItem.getAmountAsLong(0), "Inherited items");
                        equal(h, 0, freshFluid.getAmountAsLong(0), "Inherited fluid");
                        equal(h, 80, insert(freshFe, 80), "Replacement FE input");
                        equal(h, 2, insert(freshItem, fuel(), 2), "Replacement Item input");
                        equal(
                            h,
                            200,
                            insertFluid(freshFluid, lava(), 200),
                            "Replacement Fluid input"
                        );
                        assertRevoked(h, staleFe);
                        assertRevoked(h, staleItem);
                        assertFluidRevoked(h, staleFluid);
                        equal(h, 300, old.getStoredEnergy(), "Old FE mutated");
                        equal(h, 5, old.item.getStorage().getAmountAsLong(0), "Old items mutated");
                        equal(
                            h,
                            500,
                            old.fluid.getStorage().getAmountAsLong(0),
                            "Old fluid mutated"
                        );
                        finish(h, replacement);
                    }
                );
            }
        );
    }

    // Registry-aware NBT save/load of all three real participants, then installation of restored BE.
    private static void persistence(GameTestHelper h) {
        withReady(
            h, old -> {
                var staleFe = requireFe(h, NORTH);
                var staleItem = requireItem(h, NORTH);
                var staleFluid = requireFluid(h, NORTH);
                equal(h, 640, insert(staleFe, 640), "Initial FE");
                equal(h, 11, insert(staleItem, fuel(), 11), "Initial items");
                equal(h, 1_100, insertFluid(staleFluid, lava(), 1_100), "Initial fluid");
                old.item.getStorage().set(1, result(), 4);
                old.fluid.getStorage().set(1, water(), 400);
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
                    old.fluid.changePortMode(FLUID_FRONT, FluidPortMode.SERVICE),
                    "Fluid mode change"
                );
                check(
                    h,
                    old.fluid.changePortMode(FLUID_TOP, FluidPortMode.DISABLED),
                    "Fluid TOP disable"
                );
                TagValueOutput output = TagValueOutput.createWithContext(
                    ProblemReporter.DISCARDING,
                    h.getLevel().registryAccess()
                );
                old.saveAdditional(output);
                CompoundTag root = output.buildResult();
                for (String section : List.of(
                    "energy",
                    "energy_ports",
                    "item_storage",
                    "item_ports",
                    "fluid_storage",
                    "fluid_ports"
                )) {
                    check(
                        h,
                        root.get(section) instanceof CompoundTag,
                        "Missing section: " + section
                    );
                }

                for (String key : List.of("energy_ports", "item_ports", "fluid_ports")) {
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
                        restored.fluidChecks.isEmpty() &&
                        restored.energySynchronizations == 0,
                    "Load triggered runtime callbacks"
                );
                equal(h, 640, restored.getStoredEnergy(), "Restored FE");
                equal(h, 11, restored.item.getStorage().getAmountAsLong(0), "Restored items");
                equal(h, 4, restored.item.getStorage().getAmountAsLong(1), "Restored result");
                equal(h, 1_100, restored.fluid.getStorage().getAmountAsLong(0), "Restored fluid");
                equal(
                    h,
                    400,
                    restored.fluid.getStorage().getAmountAsLong(1),
                    "Restored fluid result"
                );
                equal(h, 0, restored.fluid.getStorage().getAmountAsLong(2), "Restored empty tank");
                check(
                    h,
                    lava().equals(restored.fluid.getStorage().getResource(0)),
                    "Lost Fluid components"
                );
                check(
                    h,
                    fuel().equals(restored.item.getStorage().getResource(0)),
                    "Lost Item components"
                );
                check(
                    h,
                    restored.getEnergyPortMode(FE_FRONT) == EnergyPortMode.OUTPUT &&
                        restored.item.getPortMode(ITEM_FRONT) == ItemPortMode.SERVICE &&
                        restored.fluid.getPortMode(FLUID_FRONT) == FluidPortMode.SERVICE &&
                        restored.fluid.getPortMode(FLUID_TOP) == FluidPortMode.DISABLED,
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
                        var freshFluid = requireFluid(h, NORTH);
                        check(
                            h,
                            fluid(h, UP) == null && item(h, UP) != null && fe(h, UP) != null,
                            "Restored TOP mode isolation"
                        );
                        check(
                            h,
                            freshFe != staleFe &&
                                freshItem != staleItem &&
                                freshFluid != staleFluid,
                            "Restored old bindings"
                        );
                        assertRevoked(h, staleFe);
                        assertRevoked(h, staleItem);
                        assertFluidRevoked(h, staleFluid);
                        equal(h, 40, extract(freshFe, 40), "Restored FE OUTPUT");
                        equal(h, 2, extract(freshItem, fuel(), 2), "Restored Item SERVICE");
                        equal(
                            h,
                            200,
                            extractFluid(freshFluid, lava(), 200),
                            "Restored Fluid SERVICE"
                        );
                        equal(h, 600, restored.getStoredEnergy(), "Restored FE amount");
                        equal(h, 9, freshItem.getAmountAsLong(0), "Restored Item amount");
                        equal(h, 900, freshFluid.getAmountAsLong(0), "Restored Fluid amount");
                        equal(h, 640, old.getStoredEnergy(), "Old FE changed");
                        equal(h, 11, old.item.getStorage().getAmountAsLong(0), "Old items changed");
                        equal(
                            h,
                            1_100,
                            old.fluid.getStorage().getAmountAsLong(0),
                            "Old fluid changed"
                        );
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

    // Detached BE with real server level: inject Fluid failure without crashing automatic world callbacks.
    private static void openFailure(GameTestHelper h) {
        Machine g = detached(h);
        RuntimeException failure = new IllegalStateException("Fluid preparation failure");
        g.fluidFailure = failure;
        check(h, capture(g::onLoad) == failure, "Open primary exception replaced");
        assertClosed(h, g);
        check(
            h,
            g.itemChecks.contains(new GateObservation(OPENING, false, NORTH)) &&
                g.fluidChecks.contains(new GateObservation(OPENING, false, NORTH)),
            "Item and Fluid preparation not observed"
        );
        check(
            h, g.energyChecks.equals(List.of(
                new GateObservation(OPENING, false, NORTH),
                new GateObservation(CLOSING, false, NORTH)
            )), "FE not cleaned up after third participant failure: " + g.energyChecks
        );
        g.fluidFailure = null;
        g.onLoad();
        check(h, g.state() == OPEN && g.observation().open(), "Reopen failed");
        check(
            h,
            g.getItemHandlerForSide(NORTH) != null && g.getFluidHandlerForSide(NORTH) != null,
            "Participants not prepared after reopen"
        );
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }

    private static void rotationFailure(GameTestHelper h) {
        Machine g = detached(h);
        g.onLoad();
        var oldItem = g.getItemHandlerForSide(UP);
        var oldFluid = g.getFluidHandlerForSide(UP);
        check(h, oldItem != null && oldFluid != null, "Missing detached wrappers");
        g.energyChecks.clear();
        RuntimeException failure = new IllegalStateException("Fluid rotation failure");
        g.fluidFailure = failure;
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
            "FE not cleaned up after Fluid rotation failure: " + g.energyChecks
        );
        g.fluidFailure = null;
        g.onLoad();
        check(
            h,
            g.state() == OPEN && g.observation().facing() == EAST,
            "Reopen at new facing failed"
        );
        var newItem = g.getItemHandlerForSide(UP);
        var newFluid = g.getFluidHandlerForSide(UP);
        check(
            h,
            newItem != null && newFluid != null && newItem != oldItem && newFluid != oldFluid,
            "Old binding reused or new binding missing after failure"
        );
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }

    // Logical availability of a remote Fluid point without a physical hatch must not load a chunk.
    private static void unloadedRemotePosition(GameTestHelper h) {
        withReady(
            h, g -> {
                WorldPortPoint remote = FLUID_TOPOLOGY.resolvePort(
                    FLUID_REMOTE,
                    g.getBlockPos(),
                    NORTH
                ).orElseThrow();
                BlockPos pos = remote.worldPos();
                check(h, !loaded(h, pos), "Remote test chunk unexpectedly loaded");
                g.remoteAvailable = true;
                int sync = g.energySynchronizations;
                check(
                    h,
                    g.fluid.changePortMode(FLUID_REMOTE, FluidPortMode.INPUT),
                    "Remote enable rejected"
                );
                check(h, !loaded(h, pos), "Fluid publication loaded remote chunk");
                var handler = g.fluid.getHandlerAt(pos, remote.outwardFace());
                check(h, handler != null, "Missing logically exposed remote wrapper");
                assertFluidRevoked(h, handler);
                check(h, !loaded(h, pos), "Fluid endpoint validity loaded chunk");
                equal(h, sync, g.energySynchronizations, "Remote Fluid mode caused FE sync");
                g.onChunkUnloaded();
                assertClosed(h, g);
                check(h, !loaded(h, pos), "Close loaded remote chunk");
                g.onLoad();
                check(h, !loaded(h, pos), "Open loaded remote chunk");
                assertFluidRevoked(h, handler);
                finish(h, g);
            }
        );
    }

    private static boolean loaded(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    // Direct callback isolates the machine's publication from vanilla BlockState notifications.
    private static void sharedRotationPublication(GameTestHelper h) {
        Machine g = detached(h);
        g.onLoad();
        g.energyChecks.clear();
        g.itemChecks.clear();
        g.fluidChecks.clear();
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
            g.itemChecks.contains(new GateObservation(OPEN, false, EAST)) &&
                g.fluidChecks.contains(new GateObservation(OPEN, false, EAST)),
            "Resource participants not reconciled behind common gate"
        );
        g.listenersActive = false;
        g.onChunkUnloaded();
        assertClosed(h, g);
        finish(h, g);
    }
}
