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
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.machine.blockentities.AbstractMachineBlockEntity;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;
import ru.greatdragonx.astralspace.gametest.AstralSpaceGameTestMod;

import java.lang.ref.Reference;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState.*;

/**
 * Machine Core, independent of FE/Item/Fluid implementations.
 * Real ServerLevel, capability listeners and one actual registered BE fixture.
 * Fault injection uses detached BEs so automatic Minecraft callbacks do not crash the server.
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
}
