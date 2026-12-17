package ru.greatdragonx.astralspace.common.machine.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Worldless Machine Core tests. Real server lifecycle, owner identity,
 * participant ordering and capability invalidation require GameTests.
 * No private runtime state is accessed or modified by these tests.
 */
class AbstractMachineBlockEntityTest {
    private static final BlockPos POSITION = new BlockPos(10, 64, -20);

    private static final class TestMachine extends AbstractMachineBlockEntity {
        private int validationCalls;
        private int dirtyCalls;
        private Runnable validation = () -> {
        };

        private TestMachine() {
            this(BlockEntityType.FURNACE, Blocks.FURNACE.defaultBlockState());
        }

        private TestMachine(BlockEntityType<?> type, BlockState state) {
            super(type, POSITION, state);
        }

        @Override
        protected void validateRuntimeDependencies() {
            validationCalls++;
            validation.run();
        }

        @Override
        public void setChanged() {
            dirtyCalls++;
            super.setChanged();
        }
    }

    private static class RecordingParticipant implements MachineRuntimeParticipant {
        private final List<String> events = new ArrayList<>();

        @Override
        public void open(@NonNull MachineResourceChanges changes) {
            events.add("open");
        }

        @Override
        public void close(@NonNull MachineResourceChanges changes) {
            events.add("close");
        }

        @Override
        public void onFacingChanged(
            @NonNull Direction previousFacing,
            @NonNull Direction currentFacing,
            @NonNull MachineResourceChanges changes
        )
        {
            events.add("facing");
        }
    }

    private static final class EqualParticipant extends RecordingParticipant {
        @Override
        public boolean equals(Object other) {
            return other instanceof EqualParticipant;
        }

        @Override
        public int hashCode() {
            return 1;
        }
    }

    private static void assertClosed(TestMachine machine) {
        assertSame(MachineRuntimeState.CLOSED, machine.getMachineRuntimeState());
        assertFalse(machine.isMachineRuntimeOpen());
        assertFalse(machine.getRuntimeContext().runtimeOpen().getAsBoolean());
    }

    private static BlockState facing(TestMachine machine, Direction direction) {
        return machine.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
    }

    @Test
    void mU01_initialRuntimeIsClosed() {
        assertSame(MachineRuntimeState.CLOSED, new TestMachine().getMachineRuntimeState());
    }

    @Test
    void mU02_externalAccessIsClosedBeforeLoad() {
        TestMachine machine = new TestMachine();
        assertClosed(machine);
        assertFalse(machine.hasServerContext());
        assertFalse(machine.getRuntimeContext().ownerPresent().getAsBoolean());
    }

    @Test
    void mU04_registrationDoesNotOpenParticipant() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        assertTrue(participant.events.isEmpty());
        assertClosed(machine);
        assertEquals(0, machine.validationCalls);
        assertEquals(0, machine.dirtyCalls);
    }

    @Test
    void mU06_rejectsNullParticipant() {
        TestMachine machine = new TestMachine();
        assertThrows(NullPointerException.class, () -> machine.registerRuntimeParticipant(null));
        assertDoesNotThrow(() -> machine.registerRuntimeParticipant(new RecordingParticipant()));
        assertClosed(machine);
    }

    @Test
    void mU07_rejectsSameInstance() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        assertThrows(
            IllegalStateException.class,
            () -> machine.registerRuntimeParticipant(participant)
        );
        assertTrue(participant.events.isEmpty());
    }

    @Test
    void mU07_acceptsDistinctButEqualInstances() {
        TestMachine machine = new TestMachine();
        EqualParticipant first = new EqualParticipant();
        EqualParticipant second = new EqualParticipant();
        assertNotSame(first, second);
        assertEquals(first, second);
        machine.registerRuntimeParticipant(first);
        assertDoesNotThrow(() -> machine.registerRuntimeParticipant(second));
        assertThrows(IllegalStateException.class, () -> machine.registerRuntimeParticipant(second));
    }

    @Test
    void mU08_registrationClosesAfterWorldlessLoad() {
        TestMachine machine = new TestMachine();
        machine.onLoad();
        assertThrows(
            IllegalStateException.class,
            () -> machine.registerRuntimeParticipant(new RecordingParticipant())
        );
        assertClosed(machine);
    }

    @Test
    void mU08_registrationStaysClosedAfterFailedValidation() {
        TestMachine machine = new TestMachine();
        RuntimeException failure = new IllegalStateException("test validation failure");
        machine.validation = () -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalStateException.class, machine::onLoad));
        assertThrows(
            IllegalStateException.class,
            () -> machine.registerRuntimeParticipant(new RecordingParticipant())
        );
        assertClosed(machine);
    }

    @Test
    void mU09_instancesHaveIndependentRegistrationAndContext() {
        TestMachine first = new TestMachine();
        TestMachine second = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        first.registerRuntimeParticipant(participant);
        assertDoesNotThrow(() -> second.registerRuntimeParticipant(participant));
        first.onLoad();
        assertThrows(
            IllegalStateException.class,
            () -> first.registerRuntimeParticipant(new RecordingParticipant())
        );
        assertDoesNotThrow(() -> second.registerRuntimeParticipant(new RecordingParticipant()));
        assertNotSame(first.getRuntimeContext(), second.getRuntimeContext());
        assertEquals(0, second.validationCalls);
        assertClosed(first);
        assertClosed(second);
    }

    @Test
    void mU10_constructionAndRegistrationAreQuietWithoutWorld() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        assertNull(machine.getLevel());
        assertEquals(0, machine.validationCalls);
        assertEquals(0, machine.dirtyCalls);
        assertTrue(participant.events.isEmpty());
        assertClosed(machine);
    }

    @Test
    void mL01_validatesDependenciesEvenWithoutServerContext() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        machine.validation = () -> {
            assertFalse(machine.hasServerContext());
            assertClosed(machine);
            assertTrue(participant.events.isEmpty());
        };
        machine.onLoad();
        machine.onLoad();
        assertEquals(2, machine.validationCalls);
        assertTrue(participant.events.isEmpty());
        assertClosed(machine);
    }

    @Test
    void mE01_mE14_failedValidationPropagatesWithoutOpeningAndAllowsRetry() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        IllegalStateException failure = new IllegalStateException("test validation failure");
        machine.validation = () -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalStateException.class, machine::onLoad));
        assertClosed(machine);
        assertTrue(participant.events.isEmpty());
        machine.validation = () -> {
        };
        assertDoesNotThrow(machine::onLoad);
        assertEquals(2, machine.validationCalls);
        assertClosed(machine);
        assertTrue(participant.events.isEmpty());
    }

    @Test
    void mR_reentrantLifecycleCallsFromValidationAreRejected() {
        TestMachine machine = new TestMachine();
        BlockState original = machine.getBlockState();
        machine.validation = () -> {
            assertThrows(IllegalStateException.class, machine::onLoad);
            assertThrows(IllegalStateException.class, machine::setRemoved);
            assertThrows(IllegalStateException.class, machine::onChunkUnloaded);
            assertThrows(
                IllegalStateException.class,
                () -> machine.setBlockState(facing(machine, Direction.EAST))
            );
            assertThrows(
                IllegalStateException.class,
                () -> machine.registerRuntimeParticipant(new RecordingParticipant())
            );
            assertSame(original, machine.getBlockState());
            assertFalse(machine.isRemoved());
        };
        machine.onLoad();
        assertClosed(machine);
        assertDoesNotThrow(() -> machine.setBlockState(facing(machine, Direction.WEST)));
    }

    @Test
    void mL11_closedRuntimeDoesNotCloseUnopenedParticipants() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        machine.onLoad();
        machine.onChunkUnloaded();
        machine.onChunkUnloaded();
        machine.setRemoved();
        machine.setRemoved();
        assertTrue(machine.isRemoved());
        assertTrue(participant.events.isEmpty());
        assertClosed(machine);
    }

    @Test
    void mF01_returnsAllFourHorizontalDirections() {
        TestMachine machine = new TestMachine();
        for (Direction direction : List.of(
            Direction.NORTH,
            Direction.EAST,
            Direction.SOUTH,
            Direction.WEST
        )) {
            BlockState state = facing(machine, direction);
            machine.setBlockState(state);
            assertSame(state, machine.getBlockState());
            assertSame(direction, machine.getFacing());
        }
    }

    @Test
    void mF02_defaultsToNorthWithoutHorizontalFacingProperty() {
        BlockState state = Blocks.BARREL.defaultBlockState().setValue(
            BlockStateProperties.FACING,
            Direction.UP
        );
        assertFalse(state.hasProperty(BlockStateProperties.HORIZONTAL_FACING));
        TestMachine machine = new TestMachine(BlockEntityType.BARREL, state);
        assertSame(Direction.NORTH, machine.getFacing());
    }

    @Test
    void mF04_rotationWhileClosedDoesNotNotifyParticipants() {
        TestMachine machine = new TestMachine();
        RecordingParticipant participant = new RecordingParticipant();
        machine.registerRuntimeParticipant(participant);
        machine.setBlockState(facing(machine, Direction.NORTH));
        machine.setBlockState(facing(machine, Direction.EAST));
        machine.onLoad();
        assertSame(Direction.EAST, machine.getFacing());
        assertTrue(participant.events.isEmpty());
        assertClosed(machine);
    }

    @Test
    void rejectsNullBlockStateWithoutChangingState() {
        TestMachine machine = new TestMachine();
        BlockState original = machine.getBlockState();
        assertThrows(NullPointerException.class, () -> machine.setBlockState(null));
        assertSame(original, machine.getBlockState());
        assertClosed(machine);
        assertDoesNotThrow(() -> machine.setBlockState(facing(machine, Direction.SOUTH)));
    }

    @Test
    void mctx03_contextIsStableAndIndependent() {
        TestMachine machine = new TestMachine();
        MachineRuntimeContext context = machine.getRuntimeContext();
        machine.registerRuntimeParticipant(new RecordingParticipant());
        machine.onLoad();
        machine.onChunkUnloaded();
        assertSame(context, machine.getRuntimeContext());
        assertNotSame(context, new TestMachine().getRuntimeContext());
    }

    @Test
    void mctx04_contextReadsCurrentOrientationAndOrigin() {
        TestMachine machine = new TestMachine();
        MachineRuntimeContext context = machine.getRuntimeContext();
        for (Direction direction : List.of(
            Direction.NORTH,
            Direction.EAST,
            Direction.SOUTH,
            Direction.WEST
        )) {
            machine.setBlockState(facing(machine, direction));
            assertSame(direction, context.facing().get());
            assertEquals(POSITION, context.origin().get());
            assertFalse(context.serverContext().getAsBoolean());
            assertFalse(context.runtimeOpen().getAsBoolean());
        }
    }

    @Test
    void mctx05_ownerIsAbsentWithoutWorld() {
        TestMachine machine = new TestMachine();
        assertFalse(machine.getRuntimeContext().ownerPresent().getAsBoolean());
        machine.onLoad();
        assertFalse(machine.getRuntimeContext().ownerPresent().getAsBoolean());
        machine.setRemoved();
        assertFalse(machine.getRuntimeContext().ownerPresent().getAsBoolean());
    }

    @Test
    void mctx06_markDirtyDelegatesToOwner() {
        TestMachine machine = new TestMachine();
        assertEquals(0, machine.dirtyCalls);
        machine.getRuntimeContext().markDirty().run();
        machine.getRuntimeContext().markDirty().run();
        assertEquals(2, machine.dirtyCalls);
    }

    @Test
    void mC01_mC10_invalidationWithoutWorldIsQuiet() {
        TestMachine machine = new TestMachine();
        Consumer<MachineResourceChanges> publisher = machine.getRuntimeContext().resourceChangesPublisher();
        assertDoesNotThrow(() -> publisher.accept(new MachineResourceChanges()));

        MachineResourceChanges changes = new MachineResourceChanges();
        changes.addCapabilityChange(POSITION);
        changes.addCapabilityChange(POSITION.east());
        changes.addNeighborChange(POSITION);
        changes.addNeighborChange(POSITION.east());
        assertDoesNotThrow(() -> publisher.accept(changes));
        assertEquals(0, machine.dirtyCalls);
        assertClosed(machine);
    }
}
