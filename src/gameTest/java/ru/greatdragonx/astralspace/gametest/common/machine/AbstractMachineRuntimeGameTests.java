package ru.greatdragonx.astralspace.gametest.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.machine.blockentities.AbstractMachineBlockEntity;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;
import ru.greatdragonx.astralspace.gametest.AstralSpaceGameTestMod;

import java.lang.ref.Reference;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState.*;

/**
 * Machine Core, independent of FE/Item/Fluid implementations.
 * Real ServerLevel, capability listeners and registered BE fixtures.
 * Neighbor observations use vanilla callbacks on an installed observer block.
 * Fault injection uses explicit lifecycle calls so automatic Minecraft callbacks do not crash the server.
 * Unload/reopen scenarios exercise callbacks, not disk IO or actual chunk unload.
 */
public final class AbstractMachineRuntimeGameTests {
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final BlockPos P1 = new BlockPos(0, 1, 0);
    private static final BlockPos P2 = new BlockPos(1, 1, 0);
    private static final BlockPos P3 = new BlockPos(2, 1, 0);
    private static final BooleanProperty MARKER = BooleanProperty.create("marker");
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(
        AstralSpaceGameTestMod.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredBlock<MachineBlock> BLOCK = BLOCKS.registerBlock(
        "runtime_machine",
        MachineBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<Machine>> TYPE = TYPES.register("runtime_machine_entity",
        () -> new BlockEntityType<>(Machine::new, false, BLOCK.get())
    );
    private static final DeferredBlock<NeighborObserverBlock> OBSERVER_BLOCK = BLOCKS.registerBlock(
        "runtime_neighbor_observer",
        NeighborObserverBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<NeighborObserver>> OBSERVER_TYPE = TYPES.register(
        "runtime_neighbor_observer_entity",
        () -> new BlockEntityType<>(NeighborObserver::new, false, OBSERVER_BLOCK.get())
    );
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS =
        DeferredRegister.create(BuiltInRegistries.TEST_FUNCTION, AstralSpace.MOD_ID);

    private record Entry(
        Identifier id, DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> function
    ) {}

    private static final List<Entry> TESTS = new ArrayList<>();

    static {
        add("mc01_real_lifecycle_owner", AbstractMachineRuntimeGameTests::realLifecycle);
        add("mc02_open_close_order", AbstractMachineRuntimeGameTests::openCloseOrder);
        add("mc03_empty_runtime", AbstractMachineRuntimeGameTests::emptyRuntime);
        add("mc04_dependencies_failure", AbstractMachineRuntimeGameTests::dependenciesFailure);
        add("mc05_partial_open_cleanup", AbstractMachineRuntimeGameTests::partialOpen);
        add("mc06_close_failures", AbstractMachineRuntimeGameTests::closeFailures);
        add("mc07_self_suppression", AbstractMachineRuntimeGameTests::selfSuppression);
        add("mc08_open_close_reentry", AbstractMachineRuntimeGameTests::openCloseReentry);
        add("mc09_rotation_reentry", AbstractMachineRuntimeGameTests::rotationReentry);
        add("mc10_collect_order_immutable", AbstractMachineRuntimeGameTests::collectPositions);
        add("mc11_close_publication", AbstractMachineRuntimeGameTests::closePublication);
        add(
            "mc12_ordinary_closed_invalidation",
            AbstractMachineRuntimeGameTests::closedPublication
        );
        add("mc13_unloaded_positions", AbstractMachineRuntimeGameTests::unloadedPositions);
        add("mc14_publication_failures", AbstractMachineRuntimeGameTests::publicationFailures);
        add(
            "mc15_open_publication_failure",
            AbstractMachineRuntimeGameTests::openPublicationFailure
        );
        add(
            "mc16_cleanup_publication_failure",
            AbstractMachineRuntimeGameTests::cleanupPublicationFailure
        );
        add("mc17_rotation_noop_closed", AbstractMachineRuntimeGameTests::rotationNoop);
        add("mc18_rotation_order", AbstractMachineRuntimeGameTests::rotationOrder);
        add("mc19_rotation_failure", AbstractMachineRuntimeGameTests::rotationFailure);
        add(
            "mc20_rotation_publication_failure",
            AbstractMachineRuntimeGameTests::rotationPublicationFailure
        );
        add(
            "mc21_rotation_cleanup_failure",
            AbstractMachineRuntimeGameTests::rotationCleanupFailure
        );
        add("mc22_real_capability_cache", AbstractMachineRuntimeGameTests::realCache);
        add(
            "mc23_removed_after_failed_close",
            AbstractMachineRuntimeGameTests::removedAfterFailedClose
        );
        add("mc24_neighbor_on_load", AbstractMachineRuntimeGameTests::neighborOnLoad);
        add("mc25_neighbor_publication_order", AbstractMachineRuntimeGameTests::neighborPublicationOrder);
        add("mc26_independent_publications", AbstractMachineRuntimeGameTests::independentPublications);
        add("mc27_deduplicate_neighbors", AbstractMachineRuntimeGameTests::deduplicateNeighbors);
        add("mc28_rotation_neighbors", AbstractMachineRuntimeGameTests::rotationNeighbors);
        add("mc29_quiet_repeated_lifecycle", AbstractMachineRuntimeGameTests::quietRepeatedLifecycle);
        add("mc30_quiet_close_neighbors", AbstractMachineRuntimeGameTests::quietCloseNeighbors);
        add("mc31_quiet_rollback_neighbors", AbstractMachineRuntimeGameTests::quietRollbackNeighbors);
        add("mc32_invalidation_prevents_neighbors", AbstractMachineRuntimeGameTests::invalidationPreventsNeighbors);
        add("mc33_neighbor_failure_keeps_runtime", AbstractMachineRuntimeGameTests::neighborFailureKeepsRuntime);
        add("mc34_stop_neighbors_after_owner_removal", AbstractMachineRuntimeGameTests::stopNeighborsAfterOwnerRemoval);
    }

    private AbstractMachineRuntimeGameTests() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
        TEST_FUNCTIONS.register(bus);
        bus.addListener(AbstractMachineRuntimeGameTests::registerGameTests);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, path);
    }

    private static void add(String name, Consumer<GameTestHelper> body) {
        String path = "machine_runtime/" + name;
        TESTS.add(new Entry(id(path), TEST_FUNCTIONS.register(path, () -> body)));
    }

    private static void registerGameTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition> environment = event.registerEnvironment(
            id("machine_runtime/environment"), new TestEnvironmentDefinition.AllOf(List.of()));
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
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(MARKER, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.@NonNull Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING, MARKER);
        }

        @Override
        public @NonNull BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state)
        {
            return new Machine(pos, state, 3);
        }
    }

    private static final class NeighborObserverBlock extends Block implements EntityBlock {
        NeighborObserverBlock(Properties properties) {super(properties);}

        @Override
        public @NonNull BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state) {
            return new NeighborObserver(pos, state);
        }

        @Override
        protected void neighborChanged(
            @NonNull BlockState state,
            @NonNull Level level,
            @NonNull BlockPos pos,
            @NonNull Block neighborBlock,
            @Nullable Orientation orientation,
            boolean movedByPiston
        )
        {
            if (neighborBlock != Blocks.STONE && neighborBlock != Blocks.DIRT) return;
            if (level.getBlockEntity(pos) instanceof NeighborObserver observer) {
                observer.action.accept(neighborBlock);
            }
        }
    }

    private static final class NeighborObserver extends BlockEntity {
        Consumer<Block> action = source -> {};

        NeighborObserver(BlockPos pos, BlockState state) {
            super(OBSERVER_TYPE.get(), pos, state);
        }

        void disarm() {action = source -> {};}
    }

    private static final class Machine extends AbstractMachineBlockEntity {
        final List<String> events = new ArrayList<>();
        final List<Participant> participants = new ArrayList<>();
        final List<Object> retainedListeners = new ArrayList<>();
        boolean listenersActive = true;
        Runnable validate = () -> {
        };
        int validations;

        Machine(BlockPos pos, BlockState state) {this(pos, state, 3);}

        Machine(BlockPos pos, BlockState state, int count) {
            super(TYPE.get(), pos, state);
            for (int i = 0; i < count; i++) {
                Participant p = new Participant(this, String.valueOf(i));
                participants.add(p);
                registerRuntimeParticipant(p);
            }
            // MC24 opts into one remote port before the automatic onLoad.
            if (count > 0 && state.getValue(MARKER)) {
                participants.getFirst().opening = changes -> addBoth(changes, pos.offset(-1, 0, -1));
            }
        }

        MachineRuntimeContext context() {return getRuntimeContext();}

        MachineRuntimeState state() {return getMachineRuntimeState();}

        boolean ready() {return isMachineRuntimeOpen();}

        Direction facing() {return getFacing();}

        void registerExtra() {registerRuntimeParticipant(new Participant(this, "extra"));}

        void rotate(Direction direction) {
            setBlockState(getBlockState().setValue(
                BlockStateProperties.HORIZONTAL_FACING,
                direction
            ));
        }

        void publish(Set<BlockPos> positions) {
            MachineResourceChanges changes = new MachineResourceChanges();
            positions.forEach(changes::addCapabilityChange);
            context().resourceChangesPublisher().accept(changes);
        }

        @Override
        protected void validateRuntimeDependencies() {
            super.validateRuntimeDependencies();
            validations++;
            validate.run();
        }
    }

    @FunctionalInterface
    private interface RotateAction {
        void run(Direction previous, Direction current, MachineResourceChanges changes);
    }

    private static final class Participant implements MachineRuntimeParticipant {
        final Machine owner;
        final String id;
        Consumer<MachineResourceChanges> opening = c -> {
        };
        Consumer<MachineResourceChanges> closing = c -> {
        };
        RotateAction rotating = (a, b, c) -> {
        };

        Participant(Machine owner, String id) {
            this.owner = owner;
            this.id = id;
        }

        @Override
        public void open(@NonNull MachineResourceChanges changes) {
            require(owner.state() == OPENING && !owner.ready(), "Open gate/state");
            owner.events.add("open" + id);
            opening.accept(changes);
        }

        @Override
        public void close(@NonNull MachineResourceChanges changes) {
            require(owner.state() == CLOSING && !owner.ready(), "Close gate/state");
            owner.events.add("close" + id);
            closing.accept(changes);
        }

        @Override
        public void onFacingChanged(
            @NonNull Direction previous,
            @NonNull Direction current,
            @NonNull MachineResourceChanges changes
        )
        {
            require(owner.state() == OPEN && !owner.ready(), "Rotation gate/state");
            require(owner.facing() == current, "BlockState must already be updated");
            owner.events.add("rotate" + id);
            rotating.run(previous, current, changes);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void same(Object expected, Object actual, String message) {
        require(expected == actual, message + ": expected=" + expected + ", actual=" + actual);
    }

    private static void equal(Object expected, Object actual, String message) {
        require(
            java.util.Objects.equals(expected, actual),
            message + ": expected=" + expected + ", actual=" + actual
        );
    }

    private static void events(Machine g, String... expected) {
        equal(List.of(expected), g.events, "Event order");
    }

    private static void closed(Machine g) {
        same(CLOSED, g.state(), "Runtime state");
        require(!g.ready(), "Closed machine exposes runtime");
    }

    private static void opened(Machine g) {
        same(OPEN, g.state(), "Runtime state");
        require(g.ready(), "Open machine does not expose runtime");
    }

    private static Throwable capture(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException | Error failure) {
            return failure;
        }
        throw new AssertionError("Expected failure");
    }

    private static void illegal(Runnable action) {
        require(capture(action) instanceof IllegalStateException, "Expected IllegalStateException");
    }

    private static RuntimeException failure(String id) {return new IllegalStateException(id);}

    private static void suppressed(Throwable primary, Throwable... expected) {
        equal(
            Arrays.asList(expected),
            Arrays.asList(primary.getSuppressed()),
            "Suppressed exceptions"
        );
    }

    private static Machine detached(GameTestHelper h) {return detached(h, 3);}

    private static Machine detached(GameTestHelper h, int count) {
        Machine g = new Machine(h.absolutePos(POS), BLOCK.get().defaultBlockState(), count);
        g.setLevel(h.getLevel());
        return g;
    }

    private static Machine ready(GameTestHelper h) {
        Machine g = detached(h);
        g.onLoad();
        opened(g);
        g.events.clear();
        return g;
    }

    private static BlockPos at(GameTestHelper h, BlockPos relative)
    {return h.absolutePos(relative);}

    private static Set<BlockPos> ordered(BlockPos... positions) {
        return new LinkedHashSet<>(List.of(positions));
    }

    private static boolean loaded(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    // Raw listeners count every publication, unlike BlockCapabilityCache's one-shot notifications.
    // They never query the world from inside the callback. Strong references are retained until assertions finish.
    private static void listen(GameTestHelper h, Machine g, BlockPos pos, Runnable action) {
        ICapabilityInvalidationListener listener = () -> {
            if (!g.listenersActive) return false;
            action.run();
            return true;
        };
        g.retainedListeners.add(listener);
        h.getLevel().registerCapabilityListener(pos, listener);
    }

    private static void finish(GameTestHelper h, Machine g) {
        // Disable injected callbacks before world teardown.
        g.listenersActive = false;
        Reference.reachabilityFence(g.retainedListeners);
        h.succeed();
    }

    // M-U03/05/09, M-L02..13, MCTX03..05: actual installed BE and automatic onLoad.
    private static void realLifecycle(GameTestHelper h) {
        h.setBlock(POS, BLOCK.get().defaultBlockState());
        Machine g = h.getBlockEntity(POS, Machine.class);
        h.runAfterDelay(
            2, () -> {
                opened(g);
                events(g, "open0", "open1", "open2");
                require(g.context().ownerPresent().getAsBoolean(), "Installed owner not present");
                Machine other = detached(h);
                require(
                    !other.context().ownerPresent().getAsBoolean(),
                    "Wrong BE accepted at same coordinates"
                );
                require(other.context() != g.context(), "Shared context");
                g.events.clear();
                h.setBlock(
                    POS,
                    g.getBlockState()
                        .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                );
                same(g, h.getBlockEntity(POS, Machine.class), "Rotation replaced BE");
                events(g, "rotate0", "rotate1", "rotate2");
                g.events.clear();
                h.setBlock(POS, Blocks.AIR.defaultBlockState());
                closed(g);
                events(g, "close2", "close1", "close0");
                require(!g.context().ownerPresent().getAsBoolean(), "Removed owner present");
                h.setBlock(POS, BLOCK.get().defaultBlockState());
                Machine replacement = h.getBlockEntity(POS, Machine.class);
                require(replacement != g, "Replacement reused BE");
                h.runAfterDelay(
                    2, () -> {
                        opened(replacement);
                        require(
                            replacement.context().ownerPresent().getAsBoolean(),
                            "Replacement absent"
                        );
                        require(!g.context().ownerPresent().getAsBoolean(), "Old owner revived");
                        h.succeed();
                    }
                );
            }
        );
    }

    private static void openCloseOrder(GameTestHelper h) {
        Machine g = detached(h);
        closed(g);
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2");
        g.onLoad();
        events(g, "open0", "open1", "open2");
        illegal(g::registerExtra);
        g.onChunkUnloaded();
        closed(g);
        events(g, "open0", "open1", "open2", "close2", "close1", "close0");
        g.onChunkUnloaded();
        events(g, "open0", "open1", "open2", "close2", "close1", "close0");
        g.events.clear();
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2");
        g.setRemoved();
        closed(g);
        require(g.isRemoved(), "super.setRemoved not executed");
        events(g, "open0", "open1", "open2", "close2", "close1", "close0");
        finish(h, g);
    }

    private static void emptyRuntime(GameTestHelper h) {
        Machine g = detached(h, 0);
        g.onLoad();
        opened(g);
        g.rotate(Direction.WEST);
        opened(g);
        g.onChunkUnloaded();
        closed(g);
        g.onLoad();
        opened(g);
        g.setRemoved();
        closed(g);
        events(g);
        finish(h, g);
    }

    private static void dependenciesFailure(GameTestHelper h) {
        Machine g = detached(h);
        RuntimeException first = failure("validate");
        g.validate = () -> {
            throw first;
        };
        same(first, capture(g::onLoad), "Validation error identity");
        closed(g);
        events(g);
        illegal(g::registerExtra);
        g.validate = () -> {
        };
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2");
        finish(h, g);
    }

    // M-E02..07, M-E11, M-E14: first/middle/last failure and successful retry.
    private static void partialOpen(GameTestHelper h) {
        for (int index = 0; index < 3; index++) {
            Machine g = detached(h);
            RuntimeException first = failure("open" + index);
            g.participants.get(index).opening = c -> {
                throw first;
            };
            same(first, capture(g::onLoad), "Primary open error");
            List<String> expected = new ArrayList<>();
            for (int i = 0; i <= index; i++) expected.add("open" + i);
            for (int i = index; i >= 0; i--) expected.add("close" + i);
            equal(expected, g.events, "Partial-open cleanup order");
            closed(g);
            illegal(g::registerExtra);
            g.events.clear();
            g.participants.get(index).opening = c -> {
            };
            g.onLoad();
            opened(g);
            events(g, "open0", "open1", "open2");
        }
        h.succeed();
    }

    private static void closeFailures(GameTestHelper h) {
        Machine g = ready(h);
        RuntimeException first = failure("close2");
        Error second = new AssertionError("close1");
        g.participants.get(2).closing = c -> {
            throw first;
        };
        g.participants.get(1).closing = c -> {
            throw second;
        };
        same(first, capture(g::onChunkUnloaded), "Close primary");
        suppressed(first, second);
        events(g, "close2", "close1", "close0");
        closed(g);
        g.onChunkUnloaded();
        events(g, "close2", "close1", "close0");
        illegal(g::onLoad);
        Machine other = detached(h);
        other.onLoad();
        opened(other);
        finish(h, g);
    }

    private static void selfSuppression(GameTestHelper h) {
        Machine g = detached(h);
        RuntimeException first = failure("same object");
        Error second = new AssertionError("cleanup");
        g.participants.get(1).opening = c -> {
            throw first;
        };
        g.participants.get(1).closing = c -> {
            throw first;
        };
        g.participants.get(0).closing = c -> {
            throw second;
        };
        same(first, capture(g::onLoad), "Self-suppression primary");
        suppressed(first, second);
        closed(g);
        events(g, "open0", "open1", "close1", "close0");
        illegal(g::onLoad);
        finish(h, g);
    }

    // M-R01..06/08: reject synchronous nested operations, including otherwise no-op calls.
    private static void openCloseReentry(GameTestHelper h) {
        Machine g = detached(h);
        Consumer<MachineResourceChanges> probe = c -> {
            illegal(g::onLoad);
            illegal(g::setRemoved);
            illegal(g::onChunkUnloaded);
            illegal(() -> g.rotate(Direction.NORTH));
            illegal(g::registerExtra);
        };
        g.participants.getFirst().opening = probe;
        g.participants.getLast().closing = probe;
        g.onLoad();
        opened(g);
        g.onChunkUnloaded();
        closed(g);
        events(g, "open0", "open1", "open2", "close2", "close1", "close0");
        g.onLoad();
        opened(g);
        finish(h, g);
    }

    private static void rotationReentry(GameTestHelper h) {
        Machine g = ready(h);
        g.participants.getFirst().rotating = (a, b, c) -> {
            illegal(() -> g.rotate(Direction.WEST));
            illegal(g::onLoad);
            illegal(g::setRemoved);
            illegal(g::onChunkUnloaded);
            illegal(g::registerExtra);
        };
        g.rotate(Direction.EAST);
        opened(g);
        same(Direction.EAST, g.facing(), "Nested rotation altered facing");
        events(g, "rotate0", "rotate1", "rotate2");
        finish(h, g);
    }

    // M-C02..07: duplicates, deterministic order and immutable capture.
    private static void collectPositions(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1), b = at(h, P2), c = at(h, P3);
        for (BlockPos p : List.of(a, b, c)) require(loaded(h, p), "Test position unloaded");
        listen(
            h, g, a, () -> {
                opened(g);
                g.events.add("pubA");
            }
        );
        listen(
            h, g, b, () -> {
                opened(g);
                g.events.add("pubB");
            }
        );
        listen(
            h, g, c, () -> {
                opened(g);
                g.events.add("pubC");
            }
        );
        g.participants.get(0).opening = out -> {
            BlockPos.MutableBlockPos mutable = a.mutable();
            out.addCapabilityChange(mutable);
            out.addCapabilityChange(a);
            mutable.set(b.getX(), b.getY(), b.getZ());
            out.addCapabilityChange(mutable);
            mutable.set(c.getX(), c.getY(), c.getZ());
        };
        g.participants.get(1).opening = out -> {
            out.addCapabilityChange(b);
            out.addCapabilityChange(c);
        };
        g.participants.get(2).opening = out -> out.addCapabilityChange(a);
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2", "pubA", "pubB", "pubC");
        finish(h, g);
    }

    private static void closePublication(GameTestHelper h) {
        Machine g = ready(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        listen(
            h, g, a, () -> {
                closed(g);
                g.events.add("pubA");
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        g.participants.get(2).closing = out -> {
            out.addCapabilityChange(a);
            out.addCapabilityChange(b);
        };
        g.participants.get(0).closing = out -> out.addCapabilityChange(a);
        g.onChunkUnloaded();
        closed(g);
        events(g, "close2", "close1", "close0", "pubA", "pubB");
        g.onChunkUnloaded();
        events(g, "close2", "close1", "close0", "pubA", "pubB");
        finish(h, g);
    }

    private static void closedPublication(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1);
        listen(
            h, g, a, () -> {
                closed(g);
                g.events.add("pubA");
            }
        );
        g.publish(Set.of());
        events(g);
        g.publish(Set.of(a));
        events(g, "pubA");
        g.publish(Set.of(a));
        events(g, "pubA", "pubA");
        finish(h, g);
    }

    private static void unloadedPositions(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1), far = a.offset(32768, 0, 0);
        require(!loaded(h, far), "Remote test chunk already loaded");
        listen(
            h, g, far, () -> {
                throw new AssertionError("Unloaded position published");
            }
        );
        listen(h, g, a, () -> g.events.add("pubA"));
        g.publish(ordered(far, a));
        events(g, "pubA");
        require(!loaded(h, far), "Remote chunk force-loaded");
        Machine absent = new Machine(far, BLOCK.get().defaultBlockState(), 0);
        absent.setLevel(h.getLevel());
        require(!absent.context().ownerPresent().getAsBoolean(), "Unloaded owner reported present");
        require(!loaded(h, far), "Owner check force-loaded chunk");
        h.runAfterDelay(
            1, () -> {
                require(!loaded(h, far), "Remote chunk loaded later");
                finish(h, g);
            }
        );
    }

    private static void publicationFailures(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1), b = at(h, P2), c = at(h, P3);
        RuntimeException first = failure("pubA");
        Error second = new AssertionError("pubB");
        listen(
            h, g, a, () -> {
                g.events.add("pubA");
                throw first;
            }
        );
        listen(
            h, g, b, () -> {
                g.events.add("pubB");
                throw second;
            }
        );
        listen(h, g, c, () -> g.events.add("pubC"));
        same(first, capture(() -> g.publish(ordered(a, b, c))), "Publication primary");
        suppressed(first, second);
        events(g, "pubA", "pubB", "pubC");
        closed(g);
        // Listener throws same object at distinct positions: must not self-suppress.
        g.events.clear();
        // Separate test uses a new exception to avoid modifying the previous suppression list.
        BlockPos d = at(h, new BlockPos(0, 1, 2)), e = at(h, new BlockPos(1, 1, 2));
        RuntimeException shared = failure("shared");
        listen(
            h, g, d, () -> {
                throw shared;
            }
        );
        listen(
            h, g, e, () -> {
                throw shared;
            }
        );
        same(shared, capture(() -> g.publish(ordered(d, e))), "Publication self-suppression");
        suppressed(shared);
        finish(h, g);
    }

    private static void openPublicationFailure(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        RuntimeException first = failure("open publication");
        listen(
            h, g, a, () -> {
                g.events.add("pubA");
                if (g.state() == OPEN) throw first;
                closed(g);
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        g.participants.get(0).opening = out -> out.addCapabilityChange(a);
        g.participants.get(2).closing = out -> out.addCapabilityChange(b);
        same(first, capture(g::onLoad), "Open publication primary");
        closed(g);
        events(g, "open0", "open1", "open2", "pubA", "close2", "close1", "close0", "pubA", "pubB");
        g.events.clear();
        g.participants.get(0).opening = out -> {
        };
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2");
        finish(h, g);
    }

    private static void cleanupPublicationFailure(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        RuntimeException first = failure("open");
        RuntimeException cleanup = failure("cleanup publication");
        listen(
            h, g, a, () -> {
                closed(g);
                g.events.add("pubA");
                throw cleanup;
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        g.participants.get(0).opening = out -> {
            out.addCapabilityChange(a);
            throw first;
        };
        g.participants.get(0).closing = out -> out.addCapabilityChange(b);
        same(first, capture(g::onLoad), "Open primary");
        suppressed(first, cleanup);
        events(g, "open0", "close0", "pubA", "pubB");
        closed(g);
        illegal(g::onLoad);
        finish(h, g);
    }

    private static void rotationNoop(GameTestHelper h) {
        Machine g = detached(h);
        g.rotate(Direction.WEST);
        closed(g);
        events(g);
        same(Direction.WEST, g.facing(), "Closed rotation facing");
        g.participants.get(0).opening = out -> same(
            Direction.WEST,
            g.facing(),
            "Reopen uses facing"
        );
        g.onLoad();
        opened(g);
        g.events.clear();
        g.setBlockState(g.getBlockState().setValue(MARKER, true));
        g.rotate(Direction.WEST);
        opened(g);
        events(g);
        finish(h, g);
    }

    private static void rotationOrder(GameTestHelper h) {
        Machine g = ready(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        for (Participant p : g.participants)
            p.rotating = (old, now, out) -> {
                same(Direction.NORTH, old, "Previous facing");
                same(Direction.EAST, now, "Current facing");
                out.addCapabilityChange(a);
                out.addCapabilityChange(b);
            };
        listen(
            h, g, a, () -> {
                opened(g);
                g.events.add("pubA");
            }
        );
        listen(
            h, g, b, () -> {
                opened(g);
                g.events.add("pubB");
            }
        );
        g.rotate(Direction.EAST);
        opened(g);
        events(g, "rotate0", "rotate1", "rotate2", "pubA", "pubB");
        finish(h, g);
    }

    private static void rotationFailure(GameTestHelper h) {
        Machine g = ready(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        Error first = new AssertionError("rotate1");
        g.participants.get(0).rotating = (old, now, out) -> out.addCapabilityChange(a);
        g.participants.get(1).rotating = (old, now, out) -> {
            out.addCapabilityChange(b);
            throw first;
        };
        g.participants.get(2).closing = out -> out.addCapabilityChange(a);
        listen(
            h, g, a, () -> {
                closed(g);
                g.events.add("pubA");
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        same(first, capture(() -> g.rotate(Direction.EAST)), "Rotation primary");
        closed(g);
        events(g, "rotate0", "rotate1", "close2", "close1", "close0", "pubA", "pubB");
        same(Direction.EAST, g.facing(), "Rotation rolled back BlockState");
        g.events.clear();
        g.onLoad();
        opened(g);
        events(g, "open0", "open1", "open2");
        finish(h, g);
    }

    private static void rotationPublicationFailure(GameTestHelper h) {
        Machine g = ready(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        RuntimeException first = failure("rotation publication");
        g.participants.get(0).rotating = (old, now, out) -> out.addCapabilityChange(a);
        g.participants.get(0).closing = out -> out.addCapabilityChange(b);
        listen(
            h, g, a, () -> {
                g.events.add("pubA");
                if (g.state() == OPEN) {
                    opened(g);
                    throw first;
                }
                closed(g);
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        same(first, capture(() -> g.rotate(Direction.SOUTH)), "Rotation publication primary");
        closed(g);
        events(
            g,
            "rotate0",
            "rotate1",
            "rotate2",
            "pubA",
            "close2",
            "close1",
            "close0",
            "pubA",
            "pubB"
        );
        same(Direction.SOUTH, g.facing(), "Facing after publication failure");
        g.onLoad();
        opened(g);
        finish(h, g);
    }

    private static void rotationCleanupFailure(GameTestHelper h) {
        Machine g = ready(h);
        BlockPos a = at(h, P1), b = at(h, P2);
        RuntimeException first = failure("rotation"), cleanup = failure("close"), pub = failure(
            "publication");
        g.participants.get(0).rotating = (old, now, out) -> {
            out.addCapabilityChange(a);
            throw first;
        };
        g.participants.get(2).closing = out -> {
            out.addCapabilityChange(b);
            throw cleanup;
        };
        listen(
            h, g, a, () -> {
                closed(g);
                g.events.add("pubA");
                throw pub;
            }
        );
        listen(
            h, g, b, () -> {
                closed(g);
                g.events.add("pubB");
            }
        );
        same(first, capture(() -> g.rotate(Direction.WEST)), "Rotation primary");
        suppressed(first, cleanup, pub);
        closed(g);
        illegal(g::onLoad);
        same(Direction.WEST, g.facing(), "Facing after cleanup failure");
        events(g, "rotate0", "close2", "close1", "close0", "pubA", "pubB");
        finish(h, g);
    }

    private static void realCache(GameTestHelper h) {
        Machine g = detached(h);
        BlockPos a = at(h, P1);
        var cache = BlockCapabilityCache.create(
            Capabilities.Energy.BLOCK,
            h.getLevel(),
            a,
            Direction.NORTH,
            () -> g.listenersActive,
            () -> g.events.add("cache")
        );
        g.retainedListeners.add(cache);
        // A cached null is also a real NeoForge capability-cache entry; no FE implementation required.
        cache.getCapability();
        g.publish(Set.of(a));
        events(g, "cache");
        cache.getCapability();
        g.publish(Set.of(a));
        events(g, "cache", "cache");
        finish(h, g);
    }

    private static void removedAfterFailedClose(GameTestHelper h) {
        Machine g = ready(h);
        RuntimeException first = failure("close");
        g.participants.get(2).closing = out -> {
            throw first;
        };
        same(first, capture(g::setRemoved), "Removal primary");
        require(g.isRemoved(), "super.setRemoved skipped after failed close");
        closed(g);
        events(g, "close2", "close1", "close0");
        g.setRemoved();
        events(g, "close2", "close1", "close0");
        finish(h, g);
    }

    // MC24: automatic onLoad, not a manually invoked callback. The remote
    // stone source is not the placed machine, so vanilla placement cannot
    // satisfy the assertion by sending its own neighbor notification.
    private static void neighborOnLoad(GameTestHelper h) {
        NeighborObserver observer = prepareObserver(h);
        List<Boolean> openStates = new ArrayList<>();
        observer.action = source -> {
            if (source != Blocks.STONE) return;
            BlockEntity entity = h.getLevel().getBlockEntity(at(h, POS));
            openStates.add(entity instanceof Machine g && g.ready() &&
                g.context().ownerPresent().getAsBoolean() &&
                g.events.equals(List.of("open0", "open1", "open2")));
        };
        h.setBlock(POS, BLOCK.get().defaultBlockState().setValue(MARKER, true));
        h.runAfterDelay(2, () -> {
            observer.disarm();
            Machine g = h.getBlockEntity(POS, Machine.class);
            opened(g);
            equal(List.of(true), openStates, "Automatic open neighbor notification");
            finish(h, g);
        });
    }

    private static void neighborPublicationOrder(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            listen(h, g, a, () -> g.events.add("capA"));
            listen(h, g, b, () -> g.events.add("capB"));
            observer.action = source -> {
                opened(g);
                g.events.add(source == Blocks.STONE ? "neighborA" : "neighborB");
            };
            MachineResourceChanges changes = new MachineResourceChanges();
            changes.addCapabilityChange(a);
            changes.addCapabilityChange(b);
            changes.addNeighborChange(a);
            changes.addNeighborChange(b);
            publish(g, changes);
            events(g, "capA", "capB", "neighborA", "neighborB");
        });
    }

    private static void independentPublications(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            listen(h, g, a, () -> g.events.add("capA"));
            listen(h, g, b, () -> g.events.add("capB"));
            observer.action = source -> g.events.add(source == Blocks.STONE ? "neighborA" : "neighborB");
            MachineResourceChanges changes = new MachineResourceChanges();
            changes.addCapabilityChange(a);
            publish(g, changes);
            events(g, "capA");
            changes = new MachineResourceChanges();
            changes.addNeighborChange(b);
            publish(g, changes);
            events(g, "capA", "neighborB");
            changes = new MachineResourceChanges();
            changes.addCapabilityChange(b);
            changes.addNeighborChange(a);
            publish(g, changes);
            events(g, "capA", "neighborB", "capB", "neighborA");
        });
    }

    private static void deduplicateNeighbors(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            listen(h, g, a, () -> g.events.add("capA"));
            listen(h, g, b, () -> g.events.add("capB"));
            observer.action = source -> g.events.add(source == Blocks.STONE ? "neighborA" : "neighborB");
            g.participants.get(0).rotating = (old, now, out) -> {
                BlockPos.MutableBlockPos mutable = a.mutable();
                out.addNeighborChange(mutable);
                out.addCapabilityChange(mutable);
                mutable.set(b.getX(), b.getY(), b.getZ());
                out.addNeighborChange(mutable);
                out.addCapabilityChange(mutable);
                mutable.set(g.getBlockPos().getX(), g.getBlockPos().getY(), g.getBlockPos().getZ());
            };
            g.participants.get(1).rotating = (old, now, out) -> {
                out.addNeighborChange(a);
                out.addCapabilityChange(b);
            };
            g.participants.get(2).rotating = (old, now, out) -> {
                out.addNeighborChange(b);
                out.addCapabilityChange(a);
            };
            g.rotate(Direction.EAST);
            events(g, "rotate0", "rotate1", "rotate2", "capA", "capB", "neighborA", "neighborB");
        });
    }

    private static void rotationNeighbors(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            g.participants.get(0).rotating = (old, now, out) -> {
                same(Direction.NORTH, old, "Old facing");
                same(Direction.EAST, now, "New facing");
                out.addNeighborChange(a);
                out.addNeighborChange(b);
            };
            observer.action = source -> {
                opened(g);
                same(Direction.EAST, g.facing(), "Facing visible to neighbor");
                // A no-op lifecycle call is permitted only after releasing the guard.
                g.onLoad();
                g.events.add(source == Blocks.STONE ? "old" : "new");
            };
            h.setBlock(POS, g.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
            same(g, h.getBlockEntity(POS, Machine.class), "Rotation replaced owner");
            events(g, "rotate0", "rotate1", "rotate2", "old", "new");
        });
    }

    private static void quietRepeatedLifecycle(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1);
            listen(h, g, a, () -> g.events.add("capA"));
            observer.action = source -> g.events.add("neighbor");
            g.participants.get(0).opening = out -> addBoth(out, a);
            g.participants.get(0).rotating = (old, now, out) -> addBoth(out, a);
            g.onLoad();
            g.rotate(g.facing());
            g.setBlockState(g.getBlockState().setValue(MARKER, true));
            publish(g, new MachineResourceChanges());
            events(g);
            opened(g);
        });
    }

    private static void quietCloseNeighbors(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1);
            listen(h, g, a, () -> { closed(g); g.events.add("capA"); });
            observer.action = source -> g.events.add("neighbor");
            g.participants.get(2).closing = out -> addBoth(out, a);
            g.onChunkUnloaded();
            closed(g);
            events(g, "close2", "close1", "close0", "capA");
            g.onChunkUnloaded();
            events(g, "close2", "close1", "close0", "capA");
            g.onLoad();
            opened(g);
            g.events.clear();
            g.setRemoved();
            closed(g);
            require(g.isRemoved(), "Removal did not complete");
            events(g, "close2", "close1", "close0", "capA");
        });
    }

    private static void quietRollbackNeighbors(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            listen(h, g, a, () -> { closed(g); g.events.add("capA"); });
            listen(h, g, b, () -> { closed(g); g.events.add("capB"); });
            observer.action = source -> g.events.add("neighbor");
            RuntimeException rotation = failure("rotation");
            g.participants.get(0).rotating = (old, now, out) -> {
                addBoth(out, a);
                throw rotation;
            };
            g.participants.get(2).closing = out -> addBoth(out, b);
            same(rotation, capture(() -> g.rotate(Direction.EAST)), "Rotation failure");
            closed(g);
            events(g, "rotate0", "close2", "close1", "close0", "capA", "capB");
            g.events.clear();
            RuntimeException opening = failure("opening");
            g.participants.get(0).opening = out -> {
                addBoth(out, a);
                throw opening;
            };
            g.participants.get(0).closing = out -> addBoth(out, b);
            same(opening, capture(g::onLoad), "Open failure");
            closed(g);
            events(g, "open0", "close0", "capA", "capB");
        });
    }

    private static void invalidationPreventsNeighbors(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            RuntimeException first = failure("invalidation");
            listen(h, g, a, () -> {
                g.events.add("capA");
                if (g.ready()) throw first;
            });
            listen(h, g, b, () -> g.events.add("capB"));
            observer.action = source -> g.events.add("neighbor");
            MachineResourceChanges changes = new MachineResourceChanges();
            addBoth(changes, a);
            addBoth(changes, b);
            same(first, capture(() -> publish(g, changes)), "Ordinary invalidation failure");
            opened(g);
            events(g, "capA", "capB");
            g.events.clear();
            g.participants.get(0).rotating = (old, now, out) -> addBoth(out, a);
            g.participants.get(2).closing = out -> addBoth(out, b);
            same(first, capture(() -> g.rotate(Direction.EAST)), "Lifecycle invalidation failure");
            closed(g);
            events(g, "rotate0", "rotate1", "rotate2", "capA", "close2", "close1", "close0", "capA", "capB");
        });
    }

    private static void neighborFailureKeepsRuntime(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            RuntimeException first = failure("neighbor failure");
            observer.action = source -> {
                opened(g);
                if (source == Blocks.STONE) {
                    g.events.add("neighborA");
                    throw first;
                }
                g.events.add("neighborB");
            };
            g.onChunkUnloaded();
            closed(g);
            g.events.clear();
            g.participants.get(0).opening = out -> {
                out.addNeighborChange(a);
                out.addNeighborChange(b);
            };
            Throwable thrown = capture(g::onLoad);
            require(hasCause(thrown, first), "Neighbor failure lost: " + thrown);
            opened(g);
            events(g, "open0", "open1", "open2", "neighborA", "neighborB");
            g.events.clear();
            g.participants.get(0).rotating = (old, now, out) -> {
                out.addNeighborChange(a);
                out.addNeighborChange(b);
            };
            thrown = capture(() -> g.rotate(Direction.EAST));
            require(hasCause(thrown, first), "Rotation neighbor failure lost: " + thrown);
            opened(g);
            same(Direction.EAST, g.facing(), "Facing rolled back");
            events(g, "rotate0", "rotate1", "rotate2", "neighborA", "neighborB");
            g.onLoad();
            g.rotate(Direction.EAST);
            events(g, "rotate0", "rotate1", "rotate2", "neighborA", "neighborB");
        });
    }

    private static void stopNeighborsAfterOwnerRemoval(GameTestHelper h) {
        withObserver(h, (g, observer) -> {
            BlockPos a = at(h, P1), b = at(h, P3);
            observer.action = source -> {
                if (source == Blocks.STONE) {
                    g.events.add("neighborA");
                    h.setBlock(POS, Blocks.AIR.defaultBlockState());
                } else {
                    g.events.add("neighborB");
                }
            };
            MachineResourceChanges changes = new MachineResourceChanges();
            changes.addNeighborChange(a);
            changes.addNeighborChange(b);
            // An OPEN detached instance at the same coordinates is not the owner.
            Machine other = ready(h);
            require(!other.context().ownerPresent().getAsBoolean(), "Detached owner accepted");
            publish(other, changes);
            events(g);
            opened(g);
            publish(g, changes);
            closed(g);
            require(!g.context().ownerPresent().getAsBoolean(), "Owner still present");
            events(g, "neighborA", "close2", "close1", "close0");
        });
    }

    private static void addBoth(MachineResourceChanges changes, BlockPos pos) {
        changes.addCapabilityChange(pos);
        changes.addNeighborChange(pos);
    }

    private static void publish(Machine g, MachineResourceChanges changes) {
        g.context().resourceChangesPublisher().accept(changes);
    }

    private static boolean hasCause(Throwable thrown, Throwable expected) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = thrown; cause != null && visited.add(cause); cause = cause.getCause()) {
            if (cause == expected) return true;
        }
        return false;
    }

    // Two distinct source blocks flank a single observer. The machine is
    // adjacent to the observer but its own vanilla updates are filtered out.
    private static NeighborObserver prepareObserver(GameTestHelper h) {
        h.setBlock(P1, Blocks.STONE.defaultBlockState());
        h.setBlock(P3, Blocks.DIRT.defaultBlockState());
        h.setBlock(P2, OBSERVER_BLOCK.get().defaultBlockState());
        return h.getBlockEntity(P2, NeighborObserver.class);
    }

    private static void withObserver(GameTestHelper h, BiConsumer<Machine, NeighborObserver> body) {
        NeighborObserver observer = prepareObserver(h);
        h.setBlock(POS, BLOCK.get().defaultBlockState());
        h.runAfterDelay(2, () -> {
            Machine g = h.getBlockEntity(POS, Machine.class);
            opened(g);
            require(g.context().ownerPresent().getAsBoolean(), "Owner not installed");
            g.events.clear();
            try {
                body.accept(g, observer);
            } finally {
                observer.disarm();
                g.listenersActive = false;
            }
            finish(h, g);
        });
    }
}
