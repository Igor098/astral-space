package ru.greatdragonx.astralspace.gametest.common.energy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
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
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.energy.blockentities.AbstractEnergyMachineBlockEntity;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortOperations;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;
import ru.greatdragonx.astralspace.gametest.AstralSpaceGameTestMod;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState.*;

/**
 * FE01-FE09: universal FE base and real NeoForge capabilities.
 * MR01-MR10: FE plus an independent test-only resource participant (MR-G01..20).
 * No generator, mocks, reflection or production changes.
 * Unload/reopen exercises callbacks, not actual chunk IO.
 */
public final class AbstractEnergyMachineIntegrationGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final long CAPACITY = 10_000L;
    private static final EnergyPortId FRONT = new EnergyPortId("front");
    private static final EnergyPortId BACK = new EnergyPortId("back");
    private static final EnergyPortId TOP = new EnergyPortId("top");
    private static final Set<EnergyPortMode> MODES = Set.of(INPUT, OUTPUT, DISABLED);
    private static final PortRules<EnergyPortId, EnergyPortMode> RULES = new PortRules<>(
        PortRules.ConfigurationType.CONFIGURABLE, List.of(
        new PortRule<>(FRONT, INPUT, MODES),
        new PortRule<>(BACK, OUTPUT, MODES),
        new PortRule<>(TOP, INPUT, MODES)
    )
    );
    private static final PortTopology<EnergyPortId> TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(FRONT, BlockPos.ZERO, Direction.NORTH),
        new PortPoint<>(BACK, BlockPos.ZERO, Direction.SOUTH),
        new PortPoint<>(TOP, BlockPos.ZERO, Direction.UP)
    ));
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(
        AstralSpaceGameTestMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredBlock<MachineBlock> BLOCK = BLOCKS.registerBlock(
        "energy_runtime_machine",
        MachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final DeferredBlock<MachineBlock> MULTI_BLOCK = BLOCKS.registerBlock(
        "multi_resource_runtime_machine",
        MachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final DeferredBlock<EmptyMachineBlock> EMPTY_BLOCK = BLOCKS.registerBlock(
        "empty_energy_runtime_machine",
        EmptyMachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<Machine>> TYPE = TYPES.register(
        "energy_runtime_machine_entity",
        () -> new BlockEntityType<>(Machine::new, false, BLOCK.get(), MULTI_BLOCK.get())
    );
    private static final Supplier<BlockEntityType<EmptyMachine>> EMPTY_TYPE = TYPES.register(
        "empty_energy_runtime_machine_entity",
        () -> new BlockEntityType<>(EmptyMachine::new, false, EMPTY_BLOCK.get())
    );
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("fe01_input_output_shared_buffer", AbstractEnergyMachineIntegrationGameTests::fe01);
        add("fe02_input_output_live_cache", AbstractEnergyMachineIntegrationGameTests::fe02);
        add("fe03_disable_reenable_input_cache", AbstractEnergyMachineIntegrationGameTests::fe03);
        add("fe04_close_reopen_input", AbstractEnergyMachineIntegrationGameTests::fe04);
        add("fe05_rotation_input", AbstractEnergyMachineIntegrationGameTests::fe05);
        add("fe06_replace_owner_input", AbstractEnergyMachineIntegrationGameTests::fe06);
        add("fe07_portless_runtime", AbstractEnergyMachineIntegrationGameTests::fe07);
        add("fe08_missing_bind", AbstractEnergyMachineIntegrationGameTests::fe08);
        add("fe09_prepared_and_external_gate", AbstractEnergyMachineIntegrationGameTests::fe09);
        add("mr01_open_both", AbstractEnergyMachineIntegrationGameTests::mr01);
        add("mr02_open_publication", AbstractEnergyMachineIntegrationGameTests::mr02);
        add("mr03_close_reopen", AbstractEnergyMachineIntegrationGameTests::mr03);
        add("mr04_partial_open_failure", AbstractEnergyMachineIntegrationGameTests::mr04);
        add("mr05_close_failure", AbstractEnergyMachineIntegrationGameTests::mr05);
        add("mr06_rotation_publication", AbstractEnergyMachineIntegrationGameTests::mr06);
        add("mr07_stable_bindings_on_rotation", AbstractEnergyMachineIntegrationGameTests::mr07);
        add("mr08_rotation_failure", AbstractEnergyMachineIntegrationGameTests::mr08);
        add("mr09_unloaded_collector_position", AbstractEnergyMachineIntegrationGameTests::mr09);
        add("mr10_restore_and_replace", AbstractEnergyMachineIntegrationGameTests::mr10);
    }

    private AbstractEnergyMachineIntegrationGameTests() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        TEST_FUNCTIONS.register(bus);
        bus.addListener(AbstractEnergyMachineIntegrationGameTests::registerCapabilities);
        bus.addListener(AbstractEnergyMachineIntegrationGameTests::registerGameTests);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
            Capabilities.Energy.BLOCK,
            TYPE.get(),
            Machine::getEnergyHandlerForSide
        );
        event.registerBlockEntity(
            Capabilities.Energy.BLOCK,
            EMPTY_TYPE.get(),
            EmptyMachine::getEnergyHandlerForSide
        );
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "energy_runtime/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            id("energy_runtime/environment"), new TestEnvironmentDefinition.AllOf(List.of()));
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
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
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

    private static final class EmptyMachineBlock extends Block implements EntityBlock {
        EmptyMachineBlock(Properties properties) {super(properties);}

        @Override
        public @NonNull BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state)
        {
            return new EmptyMachine(pos, state);
        }
    }

    record SyncObservation(
        MachineRuntimeState state,
        boolean ready,
        boolean inputAllowed,
        boolean outputAllowed,
        boolean handlerExposedWhileGated
    ) {}

    /**
     * Test fixture, reusable for the subsequent multi-participant integration.
     */
    static class Machine extends AbstractEnergyMachineBlockEntity {
        final List<SyncObservation> synchronizations = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final List<ICapabilityInvalidationListener> retainedListeners = new ArrayList<>();
        boolean listenersActive = true;
        private final ProbeParticipant second;

        Machine(BlockPos pos, BlockState state) {this(pos, state, true);}

        Machine(BlockPos pos, BlockState state, boolean bind) {
            super(TYPE.get(), pos, state, CAPACITY, RULES, TOPOLOGY);
            if (bind) bindOperations();
            // Register only for the multi-resource block, after the inherited FE participant.
            if (state.is(MULTI_BLOCK.get())) {
                second = new ProbeParticipant(this, getRuntimeContext());
                registerRuntimeParticipant(second);
            } else {
                second = null;
            }
        }

        ProbeParticipant probe() {return Objects.requireNonNull(second);}

        MachineRuntimeContext context() {return getRuntimeContext();}

        Direction facing() {return getFacing();}

        boolean hasPreparedEnergyPorts() {
            for (EnergyPortId portId : getEnergyPortRules().portIds()) {
                if (getEnergyPortPolicy().allowsInsert(portId) ||
                    getEnergyPortPolicy().allowsExtract(portId)) return true;
            }
            return false;
        }

        @Override
        protected void saveAdditional(@NonNull ValueOutput output) {
            super.saveAdditional(output);
            if (second != null) output.putInt("test_resource", second.value);
        }

        @Override
        protected void loadAdditional(@NonNull ValueInput input) {
            super.loadAdditional(input);
            if (second != null) second.value = input.getIntOr("test_resource", 0);
        }

        void bindOperations() {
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
        }

        boolean ready() {return isEnergyRuntimeReady();}

        MachineRuntimeState state() {return getMachineRuntimeState();}

        @Override
        protected void synchronizeEnergyTransferPorts() {
            boolean runtimeReady = ready();
            boolean exposed = false;
            // Observe the closed external gate without creating physical bindings
            // during ordinary (OPEN) configuration synchronization.
            if (!runtimeReady) {
                for (Direction side : Direction.values()) {
                    if (getEnergyHandlerForSide(side) != null) exposed = true;
                }
            }
            synchronizations.add(new SyncObservation(
                state(),
                runtimeReady,
                getEnergyPortPolicy().allowsInsert(FRONT),
                getEnergyPortPolicy().allowsExtract(BACK),
                exposed
            ));
            events.add("sync");
        }

        @Override
        public void setChanged() {
            events.add("changed");
            super.setChanged();
        }

        @Override
        protected void onEnergyChanged() {events.add("energy");}

        @Override
        protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId) {
            events.add("port:" + portId.value());
        }
    }

    /**
     * Minimal independent resource participant. It is not ItemRuntimeParticipant,
     * does not register an Item capability, and does not model Item storage.
     * Its stable vertical endpoint is represented by a test-only identity token.
     */
    private static final class ProbeParticipant implements MachineRuntimeParticipant {
        final Machine owner;
        final MachineRuntimeContext context;
        boolean prepared;
        Direction synchronizedFacing;
        ProbeEndpoint binding;
        int value;
        int valueSeenOnOpen;
        long energySeenOnOpen;
        EnergyPortMode modeSeenOnOpen;
        RuntimeException openFailure;
        RuntimeException closeFailure;
        RuntimeException rotationFailure;
        BlockPos additionalPosition;

        ProbeParticipant(Machine owner, MachineRuntimeContext context) {
            this.owner = owner;
            this.context = context;
        }

        boolean externallyReady() {return prepared && context.runtimeOpen().getAsBoolean();}

        ProbeEndpoint endpoint() {
            if (!externallyReady() || !context.ownerPresent().getAsBoolean()) return null;
            if (binding == null) binding = new ProbeEndpoint(this);
            return binding;
        }

        private void assertCommonGateClosed() {
            require(
                !context.runtimeOpen().getAsBoolean(),
                "Common gate open during synchronization"
            );
            require(
                !owner.ready() && !externallyReady(),
                "Resource gate open during synchronization"
            );
            for (Direction side : Direction.values()) {
                require(
                    owner.getEnergyHandlerForSide(side) == null,
                    "FE exposed during synchronization: " + side
                );
            }
            require(endpoint() == null, "Probe endpoint exposed during synchronization");
        }

        private void collect(MachineResourceChanges changes) {
            changes.addCapabilityChange(context.origin().get());
            if (additionalPosition != null) changes.addCapabilityChange(additionalPosition);
        }

        @Override
        public void open(@NonNull MachineResourceChanges changes) {
            require(owner.state() == OPENING, "Probe opened outside OPENING");
            require(!prepared && binding == null, "Probe was already prepared");
            require(owner.hasPreparedEnergyPorts(), "FE not prepared before second participant");
            assertCommonGateClosed();
            prepared = true;
            synchronizedFacing = context.facing().get();
            valueSeenOnOpen = value;
            energySeenOnOpen = owner.getStoredEnergy();
            modeSeenOnOpen = owner.getEnergyPortMode(FRONT);
            owner.events.add("probe:open");
            assertCommonGateClosed();
            collect(changes);
            if (openFailure != null) throw openFailure;
        }

        @Override
        public void close(@NonNull MachineResourceChanges changes) {
            require(owner.state() == CLOSING, "Probe closed outside CLOSING");
            assertCommonGateClosed();
            // FE is still internally prepared: reverse registration order.
            require(owner.hasPreparedEnergyPorts(), "FE closed before second participant");
            owner.events.add("probe:close");
            prepared = false;
            binding = null;
            collect(changes);
            if (closeFailure != null) throw closeFailure;
        }

        @Override
        public void onFacingChanged(
            @NonNull Direction previous,
            @NonNull Direction current,
            @NonNull MachineResourceChanges changes
        )
        {
            require(owner.state() == OPEN && prepared, "Probe not prepared during rotation");
            require(context.facing().get() == current, "Context retained old facing");
            require(owner.hasPreparedEnergyPorts(), "FE lost prepared during rotation");
            assertCommonGateClosed();
            synchronizedFacing = current;
            owner.events.add("probe:rotate");
            // This synthetic vertical endpoint does not move on horizontal rotation.
            collect(changes);
            if (rotationFailure != null) throw rotationFailure;
        }
    }

    private record ProbeEndpoint(ProbeParticipant participant) {

        boolean valid() {
            return participant.binding == this &&
                participant.externallyReady() &&
                participant.context.ownerPresent().getAsBoolean();
        }
    }

    private static final class EmptyMachine extends AbstractEnergyMachineBlockEntity {
        final List<MachineRuntimeState> synchronizations = new ArrayList<>();

        EmptyMachine(BlockPos pos, BlockState state) {
            super(EMPTY_TYPE.get(), pos, state, CAPACITY);
        }

        boolean ready() {return isEnergyRuntimeReady();}

        MachineRuntimeState state() {return getMachineRuntimeState();}

        @Override
        protected void synchronizeEnergyTransferPorts() {
            synchronizations.add(state());
        }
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

    private static void withReadyMachine(GameTestHelper h, Consumer<Machine> body) {
        Machine machine = place(h);
        // Real NeoForge onLoad, not an explicit test-side open.
        h.runAfterDelay(
            2, () -> {
                check(
                    h,
                    h.getLevel().getBlockEntity(h.absolutePos(POS)) == machine,
                    "Fixture replaced"
                );
                check(h, machine.ready() && machine.state() == OPEN, "Runtime did not open");
                check(h, cap(h, Direction.NORTH) != null, "Missing initial INPUT capability");
                body.accept(machine);
            }
        );
    }

    private static EnergyHandler cap(GameTestHelper h, Direction side) {
        return h.getLevel().getCapability(Capabilities.Energy.BLOCK, h.absolutePos(POS), side);
    }

    private static EnergyHandler requireCap(GameTestHelper h, Direction side) {
        EnergyHandler result = cap(h, side);
        if (result == null) throw new IllegalStateException("Missing capability: " + side);
        return result;
    }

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

    private static void assertRevoked(GameTestHelper h, EnergyHandler handler) {
        equal(h, 0, handler.getAmountAsLong(), "Revoked amount");
        equal(h, 0, handler.getCapacityAsLong(), "Revoked capacity");
        equal(h, 0, insert(handler, 40), "Revoked insert");
        equal(h, 0, extract(handler, 40), "Revoked extract");
    }

    private static void rotate(GameTestHelper h, Machine machine, Direction direction) {
        h.setBlock(
            POS,
            machine.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction)
        );
        check(
            h,
            h.getLevel().getBlockEntity(h.absolutePos(POS)) == machine,
            "Rotation replaced BE"
        );
        check(
            h,
            machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING) == direction,
            "Rotation not delivered"
        );
    }

    // E-P01..04, E-B09: actual INPUT and OUTPUT share one buffer, with transaction semantics.
    private static void fe01(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                EnergyHandler input = requireCap(h, Direction.NORTH);
                EnergyHandler output = requireCap(h, Direction.SOUTH);
                EnergyHandler top = requireCap(h, Direction.UP);
                check(h, input != output && input != top, "Distinct ports share a wrapper");
                check(
                    h,
                    input == g.getEnergyHandlerAt(h.absolutePos(POS), Direction.NORTH),
                    "Provider mismatch"
                );
                equal(h, CAPACITY, input.getCapacityAsLong(), "INPUT capacity");
                g.events.clear();
                try (Transaction tx = Transaction.openRoot()) {
                    equal(h, 200, input.insert(200, tx), "Provisional insert");
                    equal(h, 200, output.getAmountAsLong(), "Shared provisional amount");
                    check(h, g.events.isEmpty(), "Premature notification");
                }
                equal(h, 0, g.getStoredEnergy(), "Rollback did not restore buffer");
                check(h, g.events.isEmpty(), "Rollback notified owner");
                equal(h, 500, insert(input, 500), "INPUT insertion");
                check(
                    h,
                    g.events.equals(List.of("changed", "energy")),
                    "Commit notifications: " + g.events
                );
                equal(h, 0, extract(input, 40), "INPUT permitted extraction");
                equal(h, 0, insert(output, 40), "OUTPUT permitted insertion");
                equal(h, 120, extract(output, 120), "OUTPUT extraction");
                equal(h, 380, top.getAmountAsLong(), "TOP shared amount");
                equal(h, 380, g.getStoredEnergy(), "Owner amount");
                h.succeed();
            }
        );
    }

    // E-P09..11, E-P14/16: changing only direction of transfer does not invalidate exposure.
    private static void fe02(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                AtomicInteger invalidations = new AtomicInteger();
                var cache = BlockCapabilityCache.create(
                    Capabilities.Energy.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    Direction.NORTH,
                    () -> !g.isRemoved(),
                    invalidations::incrementAndGet
                );
                EnergyHandler original = requireCap(h, Direction.NORTH);
                check(h, cache.getCapability() == original, "Initial cache identity");
                equal(h, 500, insert(original, 500), "Initial INPUT");
                g.events.clear();
                check(h, g.changeEnergyPortMode(FRONT, OUTPUT), "INPUT -> OUTPUT rejected");
                equal(h, 0, invalidations.get(), "INPUT -> OUTPUT invalidated cache");
                check(
                    h,
                    cache.getCapability() == original && cap(h, Direction.NORTH) == original,
                    "Endpoint replaced"
                );
                check(
                    h,
                    g.events.equals(List.of("changed", "sync", "port:front")),
                    "Configuration order: " + g.events
                );
                equal(h, 0, insert(original, 40), "Old INPUT permission retained");
                equal(h, 100, extract(original, 100), "New OUTPUT permission absent");
                check(h, g.changeEnergyPortMode(FRONT, INPUT), "OUTPUT -> INPUT rejected");
                equal(h, 0, invalidations.get(), "OUTPUT -> INPUT invalidated cache");
                check(
                    h,
                    cache.getCapability() == original && cap(h, Direction.NORTH) == original,
                    "Endpoint replaced on return"
                );
                equal(h, 0, extract(original, 40), "Old OUTPUT permission retained");
                equal(h, 40, insert(original, 40), "Restored INPUT permission absent");
                g.events.clear();
                check(h, !g.changeEnergyPortMode(FRONT, INPUT), "No-op changed configuration");
                check(h, g.events.isEmpty(), "No-op invoked callbacks");
                equal(h, 0, invalidations.get(), "No-op invalidated cache");
                equal(h, 440, g.getStoredEnergy(), "Final shared amount");
                h.succeed();
            }
        );
    }

    // E-P12/13/15/17..19: cached null, live disabled binding, same identity after reenable.
    private static void fe03(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                AtomicInteger invalidations = new AtomicInteger();
                var cache = BlockCapabilityCache.create(
                    Capabilities.Energy.BLOCK,
                    h.getLevel(),
                    h.absolutePos(POS),
                    Direction.NORTH,
                    () -> !g.isRemoved(),
                    invalidations::incrementAndGet
                );
                EnergyHandler old = requireCap(h, Direction.NORTH);
                check(h, cache.getCapability() == old, "Initial cache identity");
                equal(h, 500, insert(old, 500), "Initial charge");
                check(h, g.changeEnergyPortMode(FRONT, DISABLED), "Cannot disable INPUT");
                equal(h, 1, invalidations.get(), "Disable invalidation count");
                h.runAfterDelay(
                    1, () -> {
                        check(h, cache.getCapability() == null, "Cache retained disabled INPUT");
                        equal(h, 500, old.getAmountAsLong(), "Disabled live amount");
                        equal(h, CAPACITY, old.getCapacityAsLong(), "Disabled live capacity");
                        equal(h, 0, insert(old, 40), "Disabled insert");
                        equal(h, 0, extract(old, 40), "Disabled extract");
                        check(h, g.changeEnergyPortMode(FRONT, INPUT), "Cannot reenable INPUT");
                        equal(h, 2, invalidations.get(), "Enable invalidation count");
                        h.runAfterDelay(
                            1, () -> {
                                check(
                                    h,
                                    cache.getCapability() == old && cap(h, Direction.NORTH) == old,
                                    "Reenable replaced binding"
                                );
                                equal(h, 40, insert(old, 40), "Reenabled INPUT");
                                equal(h, 540, g.getStoredEnergy(), "Reenabled amount");
                                h.succeed();
                            }
                        );
                    }
                );
            }
        );
    }

    // E-H01..06/12: callback-level close and reopen of the same installed BE.
    private static void fe04(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                EnergyHandler old = requireCap(h, Direction.NORTH);
                equal(h, 500, insert(old, 500), "Initial charge");
                g.onChunkUnloaded();
                check(h, g.state() == CLOSED && !g.ready(), "Unload did not close FE");
                check(
                    h,
                    g.getEnergyHandlerForSide(Direction.NORTH) == null,
                    "Closed provider exposed INPUT"
                );
                assertRevoked(h, old);
                equal(h, 500, g.getStoredEnergy(), "Unload lost FE");
                g.onLoad();
                check(h, g.state() == OPEN && g.ready(), "Reopen failed");
                EnergyHandler fresh = requireCap(h, Direction.NORTH);
                check(h, fresh != old, "Reopen reused revoked binding");
                assertRevoked(h, old);
                equal(h, 40, insert(fresh, 40), "New INPUT cannot insert");
                equal(h, 540, g.getStoredEnergy(), "Reopen amount");
                h.succeed();
            }
        );
    }

    // E-H07..09: disabled horizontal INPUT is revoked, unchanged vertical INPUT survives.
    private static void fe05(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                EnergyHandler old = requireCap(h, Direction.NORTH);
                EnergyHandler top = requireCap(h, Direction.UP);
                equal(h, 500, insert(old, 500), "Initial charge");
                check(h, g.changeEnergyPortMode(FRONT, DISABLED), "Disable FRONT");
                rotate(h, g, Direction.EAST);
                assertRevoked(h, old);
                check(h, cap(h, Direction.UP) == top, "Rotation replaced TOP binding");
                equal(h, 40, insert(top, 40), "TOP stopped accepting INPUT");
                rotate(h, g, Direction.NORTH);
                assertRevoked(h, old);
                check(h, g.changeEnergyPortMode(FRONT, INPUT), "Reenable FRONT");
                EnergyHandler fresh = requireCap(h, Direction.NORTH);
                check(h, fresh != old, "Rotation back resurrected old binding");
                equal(h, 40, insert(fresh, 40), "Fresh INPUT");
                equal(h, 580, g.getStoredEnergy(), "Rotation amount");
                h.succeed();
            }
        );
    }

    // E-H11: world removal/replacement, old INPUT cannot mutate either owner.
    private static void fe06(GameTestHelper h) {
        withReadyMachine(
            h, old -> {
                EnergyHandler stale = requireCap(h, Direction.NORTH);
                equal(h, 300, insert(stale, 300), "Initial charge");
                h.setBlock(POS, Blocks.AIR);
                check(h, old.isRemoved() && old.state() == CLOSED, "Old BE not removed/closed");
                assertRevoked(h, stale);
                Machine replacement = place(h);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            replacement != old && replacement.ready(),
                            "Replacement did not open"
                        );
                        EnergyHandler fresh = requireCap(h, Direction.NORTH);
                        check(h, fresh != stale, "Replacement reused old binding");
                        assertRevoked(h, stale);
                        equal(h, 300, old.getStoredEnergy(), "Old owner changed");
                        equal(
                            h,
                            0,
                            replacement.getStoredEnergy(),
                            "Replacement inherited old buffer"
                        );
                        equal(h, 80, insert(fresh, 80), "Replacement INPUT");
                        equal(h, 80, replacement.getStoredEnergy(), "Replacement amount");
                        equal(h, 300, old.getStoredEnergy(), "Replacement mutated old buffer");
                        h.succeed();
                    }
                );
            }
        );
    }

    // E-L10: actual capacity-only BE opens without bind and has no capabilities.
    private static void fe07(GameTestHelper h) {
        h.setBlock(POS, EMPTY_BLOCK.get().defaultBlockState());
        EmptyMachine g = h.getBlockEntity(POS, EmptyMachine.class);
        h.runAfterDelay(
            2, () -> {
                check(h, g.ready() && g.state() == OPEN, "Portless FE did not open");
                check(
                    h,
                    g.synchronizations.equals(List.of(OPENING)),
                    "Portless participant did not prepare: " + g.synchronizations
                );
                for (Direction side : Direction.values())
                    check(h, cap(h, side) == null, "Portless FE exposed " + side);
                check(h, cap(h, null) == null, "Portless FE exposed unsided capability");
                equal(h, CAPACITY, g.getEnergyCapacity(), "Portless capacity");
                g.onChunkUnloaded();
                check(h, !g.ready() && g.state() == CLOSED, "Portless FE did not close");
                check(
                    h,
                    g.synchronizations.equals(List.of(OPENING, CLOSING)),
                    "Portless cleanup: " + g.synchronizations
                );
                h.succeed();
            }
        );
    }

    // E-B05: detached fixture with real ServerLevel; avoid crashing automatic onLoad.
    private static void fe08(GameTestHelper h) {
        Machine g = new Machine(h.absolutePos(POS), BLOCK.get().defaultBlockState(), false);
        g.setLevel(h.getLevel());
        boolean thrown = false;
        try {
            g.onLoad();
        } catch (IllegalStateException expected) {
            thrown = true;
        }
        check(h, thrown, "Unbound declared ports did not fail validation");
        check(h, !g.ready() && g.state() == CLOSED, "Failed validation opened runtime");
        check(h, g.synchronizations.isEmpty(), "Validation failure started participant");
        check(
            h,
            g.getEnergyHandlerForSide(Direction.NORTH) == null,
            "Unbound provider exposed capability"
        );
        g.bindOperations();
        // A dependency failure before OPENING is recoverable after supplying the dependency.
        g.onLoad();
        check(h, g.ready() && g.state() == OPEN, "Corrected dependencies could not open runtime");
        g.onChunkUnloaded();
        h.succeed();
    }

    // E-L02..09: observations through the actual FE owner hook, not a synthetic context.
    private static void fe09(GameTestHelper h) {
        withReadyMachine(
            h, g -> {
                SyncObservation opening = new SyncObservation(OPENING, false, true, true, false);
                SyncObservation rotating = new SyncObservation(OPEN, false, true, true, false);
                SyncObservation closing = new SyncObservation(CLOSING, false, false, false, false);
                check(
                    h,
                    g.synchronizations.equals(List.of(opening)),
                    "Opening observation: " + g.synchronizations
                );
                rotate(h, g, Direction.EAST);
                check(
                    h,
                    g.synchronizations.equals(List.of(opening, rotating)),
                    "Rotation observation: " + g.synchronizations
                );
                check(
                    h,
                    g.ready() && cap(h, Direction.EAST) != null,
                    "Gate not reopened after rotation"
                );
                g.onChunkUnloaded();
                check(
                    h,
                    g.synchronizations.equals(List.of(opening, rotating, closing)),
                    "Closing observation: " + g.synchronizations
                );
                check(h, !g.ready() && g.state() == CLOSED, "Runtime not closed");
                h.succeed();
            }
        );
    }

    // Multi-resource composition. Fault injection is detached from automatic world callbacks.
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static Machine placeMulti(GameTestHelper h) {
        h.setBlock(POS, MULTI_BLOCK.get().defaultBlockState());
        return h.getBlockEntity(POS, Machine.class);
    }

    private static void withReadyMulti(GameTestHelper h, Consumer<Machine> body) {
        Machine g = placeMulti(h);
        h.runAfterDelay(
            2, () -> {
                check(
                    h,
                    h.getLevel().getBlockEntity(h.absolutePos(POS)) == g,
                    "Multi-resource owner replaced"
                );
                assertMultiOpen(h, g);
                check(
                    h,
                    requireCap(h, Direction.NORTH).getCapacityAsLong() == CAPACITY,
                    "FE not usable"
                );
                check(
                    h,
                    g.probe().endpoint() != null && g.probe().endpoint().valid(),
                    "Probe not usable"
                );
                body.accept(g);
            }
        );
    }

    private static Machine detachedMulti(GameTestHelper h) {
        Machine g = new Machine(h.absolutePos(POS), MULTI_BLOCK.get().defaultBlockState());
        g.setLevel(h.getLevel());
        return g;
    }

    private static void assertMultiOpen(GameTestHelper h, Machine g) {
        check(
            h,
            g.state() == OPEN && g.ready() && g.probe().externallyReady(),
            "Both gates must be open"
        );
        check(
            h,
            g.probe().prepared && g.hasPreparedEnergyPorts(),
            "Both participants must be prepared"
        );
    }

    private static void assertMultiClosed(GameTestHelper h, Machine g) {
        check(
            h,
            g.state() == CLOSED && !g.ready() && !g.probe().externallyReady(),
            "Both gates must be closed"
        );
        check(
            h,
            !g.probe().prepared && !g.hasPreparedEnergyPorts(),
            "Both participants must be cleared"
        );
        check(
            h,
            g.probe().binding == null && g.probe().endpoint() == null,
            "Probe binding survived close"
        );
        for (Direction side : Direction.values()) {
            check(h, g.getEnergyHandlerForSide(side) == null, "Closed FE exposed: " + side);
        }
    }

    private static void assertEvents(GameTestHelper h, Machine g, String... expected) {
        check(
            h,
            g.events.equals(List.of(expected)),
            "Lifecycle order: expected=" + List.of(expected) + ", actual=" + g.events
        );
    }

    private static RuntimeException captureFailure(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException failure) {
            return failure;
        }
        throw new AssertionError("Expected runtime exception");
    }

    // Raw listeners count each publication, including repeated invalidation of the same position.
    // Never query level, capabilities or cache from within these callbacks.
    private static void listen(GameTestHelper h, Machine g, BlockPos position, Runnable action) {
        ICapabilityInvalidationListener listener = () -> {
            if (!g.listenersActive) return false;
            action.run();
            return true;
        };
        g.retainedListeners.add(listener);
        h.getLevel().registerCapabilityListener(position, listener);
    }

    private record PublicationObservation(
        MachineRuntimeState state,
        boolean commonReady,
        boolean energyReady,
        boolean probeReady,
        Direction probeFacing
    ) {}

    private static PublicationObservation observePublication(Machine g) {
        return new PublicationObservation(
            g.state(),
            g.context().runtimeOpen().getAsBoolean(),
            g.ready(),
            g.probe().externallyReady(),
            g.probe().synchronizedFacing
        );
    }

    private static void finishMulti(GameTestHelper h, Machine g) {
        g.listenersActive = false;
        java.lang.ref.Reference.reachabilityFence(g.retainedListeners);
        h.succeed();
    }

    // MR-G01..03, MCTX03/04/07: real placement and shared owner context.
    private static void mr01(GameTestHelper h) {
        withReadyMulti(
            h, g -> {
                assertEvents(h, g, "sync", "probe:open");
                check(
                    h,
                    g.synchronizations.equals(List.of(new SyncObservation(
                        OPENING,
                        false,
                        true,
                        true,
                        false
                    ))),
                    "FE did not prepare before the second participant"
                );
                check(
                    h,
                    g.context() == g.probe().context,
                    "Second participant received another context"
                );
                check(h, g.context().ownerPresent().getAsBoolean(), "Installed owner is absent");
                check(
                    h,
                    g.context().origin().get().equals(h.absolutePos(POS)),
                    "Context origin mismatch"
                );
                check(h, g.context().facing().get() == Direction.NORTH, "Context facing mismatch");
                ProbeEndpoint token = g.probe().endpoint();
                g.probe().value = 7;
                equal(h, 300, insert(requireCap(h, Direction.NORTH), 300), "FE insertion");
                equal(h, 7, g.probe().value, "FE altered independent test resource");
                g.probe().value = 9;
                equal(h, 300, g.getStoredEnergy(), "Test resource altered FE");
                check(
                    h,
                    token == g.probe().endpoint() && token.valid(),
                    "Resource identity changed"
                );
                check(
                    h,
                    detachedMulti(h).context() != g.context(),
                    "Different machines share context"
                );
                h.succeed();
            }
        );
    }

    // MR-G04/05: overlapping positions, exactly one publication, both gates already open.
    private static void mr02(GameTestHelper h) {
        withReadyMulti(
            h, g -> {
                g.onChunkUnloaded();
                assertMultiClosed(h, g);
                g.events.clear();
                List<PublicationObservation> publications = new ArrayList<>();
                listen(
                    h, g, h.absolutePos(POS), () -> {
                        publications.add(observePublication(g));
                        g.events.add("published");
                    }
                );
                g.onLoad();
                assertMultiOpen(h, g);
                assertEvents(h, g, "sync", "probe:open", "published");
                check(
                    h,
                    publications.equals(List.of(new PublicationObservation(
                        OPEN,
                        true,
                        true,
                        true,
                        Direction.NORTH
                    ))),
                    "Opening publication was duplicated or premature: " + publications
                );
                check(
                    h,
                    requireCap(h, Direction.NORTH) != null && g.probe().endpoint() != null,
                    "Resource inaccessible after publication"
                );
                finishMulti(h, g);
            }
        );
    }

    // MR-G06..09: common close gate, reverse order, removal callback, irreversible revocation.
    private static void mr03(GameTestHelper h) {
        withReadyMulti(
            h, g -> {
                EnergyHandler old = requireCap(h, Direction.NORTH);
                ProbeEndpoint token = g.probe().endpoint();
                equal(h, 500, insert(old, 500), "Initial FE");
                g.probe().value = 23;
                g.events.clear();
                List<PublicationObservation> publications = new ArrayList<>();
                listen(
                    h, g, h.absolutePos(POS), () -> {
                        publications.add(observePublication(g));
                        g.events.add("published");
                    }
                );
                g.onChunkUnloaded();
                assertMultiClosed(h, g);
                assertEvents(h, g, "probe:close", "sync", "published");
                check(
                    h,
                    publications.equals(List.of(new PublicationObservation(
                        CLOSED,
                        false,
                        false,
                        false,
                        Direction.NORTH
                    ))),
                    "Closing publication was duplicated or premature: " + publications
                );
                assertRevoked(h, old);
                check(h, !token.valid(), "Probe survived close");
                equal(h, 500, g.getStoredEnergy(), "Close lost FE");
                equal(h, 23, g.probe().value, "Close lost test resource");
                g.onLoad();
                assertMultiOpen(h, g);
                EnergyHandler fresh = requireCap(h, Direction.NORTH);
                ProbeEndpoint freshToken = g.probe().endpoint();
                check(
                    h,
                    fresh != old && freshToken != token && freshToken.valid(),
                    "Reopen reused revoked endpoint"
                );
                assertRevoked(h, old);
                check(h, !token.valid(), "Reopen resurrected probe endpoint");
                g.listenersActive = false;
                g.events.clear();
                h.setBlock(POS, Blocks.AIR);
                assertMultiClosed(h, g);
                check(h, g.isRemoved(), "super.setRemoved not executed");
                assertEvents(h, g, "probe:close", "sync");
                assertRevoked(h, fresh);
                check(h, !freshToken.valid(), "Probe survived owner removal");
                finishMulti(h, g);
            }
        );
    }

    // MR-G10/12: second open fails after preparation; reverse cleanup; successful cleanup permits retry.
    private static void mr04(GameTestHelper h) {
        Machine g = detachedMulti(h);
        RuntimeException first = new IllegalStateException("Intentional second open failure");
        g.probe().openFailure = first;
        check(h, captureFailure(g::onLoad) == first, "Opening exception identity lost");
        assertMultiClosed(h, g);
        assertEvents(h, g, "sync", "probe:open", "probe:close", "sync");
        g.probe().openFailure = null;
        g.events.clear();
        g.onLoad();
        assertMultiOpen(h, g);
        assertEvents(h, g, "sync", "probe:open");
        g.onChunkUnloaded();
        assertMultiClosed(h, g);

        Machine broken = detachedMulti(h);
        RuntimeException primary = new IllegalStateException("Open failure");
        RuntimeException secondary = new IllegalStateException("Cleanup failure");
        broken.probe().openFailure = primary;
        broken.probe().closeFailure = secondary;
        check(h, captureFailure(broken::onLoad) == primary, "Primary exception lost");
        check(
            h,
            List.of(primary.getSuppressed()).equals(List.of(secondary)),
            "Cleanup exception not suppressed"
        );
        assertMultiClosed(h, broken);
        assertEvents(h, broken, "sync", "probe:open", "probe:close", "sync");
        broken.probe().openFailure = null;
        broken.probe().closeFailure = null;
        broken.events.clear();
        check(
            h,
            captureFailure(broken::onLoad) instanceof IllegalStateException,
            "Failed cleanup allowed reopen"
        );
        assertMultiClosed(h, broken);
        assertEvents(h, broken);
        h.succeed();
    }

    // MR-G11/12: failure closing second participant does not skip Energy.close.
    private static void mr05(GameTestHelper h) {
        Machine g = detachedMulti(h);
        g.onLoad();
        assertMultiOpen(h, g);
        g.events.clear();
        RuntimeException first = new IllegalStateException("Intentional second close failure");
        g.probe().closeFailure = first;
        check(h, captureFailure(g::onChunkUnloaded) == first, "Close exception identity lost");
        assertMultiClosed(h, g);
        assertEvents(h, g, "probe:close", "sync");
        g.probe().closeFailure = null;
        g.events.clear();
        check(
            h,
            captureFailure(g::onLoad) instanceof IllegalStateException,
            "Failed close allowed reopen"
        );
        assertEvents(h, g);
        assertMultiClosed(h, g);
        h.succeed();
    }

    // MR-G13/14: one collector publication after both contours have synchronized.
    private static void mr06(GameTestHelper h) {
        Machine g = detachedMulti(h);
        g.onLoad();
        g.events.clear();
        List<PublicationObservation> publications = new ArrayList<>();
        listen(
            h, g, h.absolutePos(POS), () -> {
                publications.add(observePublication(g));
                g.events.add("published");
            }
        );
        g.setBlockState(g.getBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        assertMultiOpen(h, g);
        assertEvents(h, g, "sync", "probe:rotate", "published");
        check(
            h,
            publications.equals(List.of(new PublicationObservation(
                OPEN,
                true,
                true,
                true,
                Direction.EAST
            ))),
            "Rotation publication was duplicated or premature: " + publications
        );
        check(
            h,
            g.synchronizations.getLast()
                .equals(new SyncObservation(OPEN, false, true, true, false)),
            "FE rotation gate observation mismatch"
        );
        check(h, g.context().facing().get() == Direction.EAST, "Context facing is stale");
        g.listenersActive = false;
        g.onChunkUnloaded();
        assertMultiClosed(h, g);
        finishMulti(h, g);
    }

    // MR-G15: real world rotation, stable vertical FE and independent resource endpoint.
    private static void mr07(GameTestHelper h) {
        withReadyMulti(
            h, g -> {
                EnergyHandler front = requireCap(h, Direction.NORTH);
                EnergyHandler top = requireCap(h, Direction.UP);
                ProbeEndpoint token = g.probe().endpoint();
                equal(h, 500, insert(front, 500), "Initial FE");
                g.events.clear();
                rotate(h, g, Direction.EAST);
                assertEvents(h, g, "sync", "probe:rotate");
                assertMultiOpen(h, g);
                check(
                    h,
                    g.probe().synchronizedFacing == Direction.EAST,
                    "Second participant did not rotate"
                );
                assertRevoked(h, front);
                check(h, requireCap(h, Direction.EAST) != front, "Moved binding reused");
                check(h, top == requireCap(h, Direction.UP), "Stable FE binding replaced");
                check(
                    h,
                    token == g.probe().endpoint() && token.valid(),
                    "Stable probe binding replaced"
                );
                equal(h, 40, insert(top, 40), "Stable FE binding not usable");
                equal(h, 540, g.getStoredEnergy(), "Rotation altered FE");
                h.succeed();
            }
        );
    }

    // MR-G16/17: second rotation fails; both participants close, new state retained.
    private static void mr08(GameTestHelper h) {
        Machine g = detachedMulti(h);
        g.onLoad();
        g.events.clear();
        RuntimeException first = new IllegalStateException("Intentional second rotation failure");
        g.probe().rotationFailure = first;
        List<PublicationObservation> publications = new ArrayList<>();
        listen(
            h, g, h.absolutePos(POS), () -> {
                publications.add(observePublication(g));
                g.events.add("published");
            }
        );
        check(
            h,
            captureFailure(() -> g.setBlockState(g.getBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST))) == first,
            "Rotation exception identity lost"
        );
        assertMultiClosed(h, g);
        assertEvents(h, g, "sync", "probe:rotate", "probe:close", "sync", "published");
        check(h, g.facing() == Direction.EAST, "Failed rotation rolled back facing");
        check(
            h,
            publications.equals(List.of(new PublicationObservation(
                CLOSED,
                false,
                false,
                false,
                Direction.EAST
            ))),
            "Failure publication duplicated or premature: " + publications
        );
        g.probe().rotationFailure = null;
        g.listenersActive = false;
        g.onLoad();
        assertMultiOpen(h, g);
        check(h, g.probe().synchronizedFacing == Direction.EAST, "Retry opened wrong facing");
        g.onChunkUnloaded();
        finishMulti(h, g);
    }

    // MR-G18: second participant contributes a genuinely unloaded position to the common collector.
    private static void mr09(GameTestHelper h) {
        Machine g = detachedMulti(h);
        BlockPos far = h.absolutePos(POS).offset(32768, 0, 0);
        check(h, !loaded(h, far), "Remote test chunk already loaded");
        g.probe().additionalPosition = far;
        AtomicInteger remote = new AtomicInteger();
        AtomicInteger local = new AtomicInteger();
        listen(h, g, far, remote::incrementAndGet);
        listen(h, g, h.absolutePos(POS), local::incrementAndGet);
        g.onLoad();
        assertMultiOpen(h, g);
        equal(h, 1, local.get(), "Local open publication count");
        equal(h, 0, remote.get(), "Unloaded open position published");
        check(h, !loaded(h, far), "Opening loaded remote chunk");
        g.setBlockState(g.getBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        equal(h, 2, local.get(), "Local rotation publication count");
        equal(h, 0, remote.get(), "Unloaded rotation position published");
        g.onChunkUnloaded();
        assertMultiClosed(h, g);
        equal(h, 3, local.get(), "Local close publication count");
        equal(h, 0, remote.get(), "Unloaded close position published");
        check(h, !loaded(h, far), "Lifecycle loaded remote chunk");
        h.runAfterDelay(
            1, () -> {
                check(h, !loaded(h, far), "Remote chunk loaded later");
                finishMulti(h, g);
            }
        );
    }

    private static boolean loaded(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static CompoundTag saveMulti(Machine g) {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        g.saveAdditional(output);
        return output.buildResult();
    }

    private static void loadMulti(Machine g, CompoundTag root) {
        g.loadAdditional(TagValueInput.create(
            ProblemReporter.DISCARDING,
            HolderLookup.Provider.create(Stream.empty()),
            root
        ));
    }

    // MR-G19/20: quiet NBT restoration before open, new owner, independent state/identity.
    private static void mr10(GameTestHelper h) {
        withReadyMulti(
            h, old -> {
                EnergyHandler stale = requireCap(h, Direction.NORTH);
                ProbeEndpoint staleToken = old.probe().endpoint();
                equal(h, 640, insert(stale, 640), "Initial FE");
                check(h, old.changeEnergyPortMode(FRONT, OUTPUT), "Change saved FE mode");
                old.probe().value = 51;
                CompoundTag root = saveMulti(old);
                h.setBlock(POS, Blocks.AIR);
                assertMultiClosed(h, old);
                assertRevoked(h, stale);
                check(h, !staleToken.valid(), "Removed probe remains valid");

                Machine restored = new Machine(
                    h.absolutePos(POS),
                    MULTI_BLOCK.get().defaultBlockState()
                );
                loadMulti(restored, root);
                assertMultiClosed(h, restored);
                check(
                    h,
                    restored.events.isEmpty() && restored.synchronizations.isEmpty(),
                    "NBT triggered runtime callbacks"
                );
                equal(h, 640, restored.getStoredEnergy(), "Restored FE");
                equal(h, 51, restored.probe().value, "Restored test resource");
                check(h, restored.getEnergyPortMode(FRONT) == OUTPUT, "Restored FE mode");
                check(h, restored.context() != old.context(), "Replacement reused context");
                // Install restored state before automatic onLoad, as in historical generator NBT tests.
                h.setBlock(POS, MULTI_BLOCK.get().defaultBlockState());
                h.getLevel().setBlockEntity(restored);
                h.runAfterDelay(
                    2, () -> {
                        check(
                            h,
                            h.getLevel().getBlockEntity(h.absolutePos(POS)) == restored,
                            "Restored owner not installed"
                        );
                        assertMultiOpen(h, restored);
                        equal(
                            h,
                            640,
                            restored.probe().energySeenOnOpen,
                            "FE restored after second open"
                        );
                        equal(
                            h,
                            51,
                            restored.probe().valueSeenOnOpen,
                            "Test resource restored after open"
                        );
                        check(
                            h,
                            restored.probe().modeSeenOnOpen == OUTPUT,
                            "FE mode restored after second open"
                        );
                        EnergyHandler fresh = requireCap(h, Direction.NORTH);
                        ProbeEndpoint freshToken = restored.probe().endpoint();
                        check(
                            h,
                            fresh != stale && freshToken != staleToken && freshToken.valid(),
                            "Replacement reused bindings"
                        );
                        assertRevoked(h, stale);
                        check(h, !staleToken.valid(), "Replacement resurrected old probe");
                        equal(h, 40, extract(fresh, 40), "Restored OUTPUT not usable");
                        restored.probe().value = 77;
                        equal(h, 600, restored.getStoredEnergy(), "Restored FE amount");
                        equal(h, 640, old.getStoredEnergy(), "Replacement mutated old FE");
                        equal(h, 51, old.probe().value, "Replacement mutated old test resource");
                        h.succeed();
                    }
                );
            }
        );
    }
}
