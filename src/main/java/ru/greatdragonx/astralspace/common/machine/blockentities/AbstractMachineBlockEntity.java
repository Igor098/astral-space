package ru.greatdragonx.astralspace.common.machine.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;

import java.util.*;
import java.util.function.Consumer;

public abstract class AbstractMachineBlockEntity extends BlockEntity {
    private MachineRuntimeState runtimeState = MachineRuntimeState.CLOSED;

    private boolean participantRegistrationClosed = false;
    private boolean lifecycleOperationInProgress = false;
    private boolean runtimeReopenBlocked = false;
    private boolean facingSynchronizationInProgress = false;

    private final MachineRuntimeContext runtimeContext;
    private final List<MachineRuntimeParticipant> runtimeParticipants = new ArrayList<>();

    protected AbstractMachineBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState
    )
    {
        super(type, pos, blockState);
        this.runtimeContext = new MachineRuntimeContext(
            this::hasServerContext,
            this::isMachineRuntimeOpen,
            this::isOwnerPresent,
            this::getBlockPos,
            this::getFacing,
            this::setChanged,
            this::invalidateCapabilities
        );
    }

    @Override
    public final void onLoad() {
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            super.onLoad();
            this.participantRegistrationClosed = true;
            this.validateRuntimeDependencies();

            if (!this.hasServerContext()) {
                return;
            }

            if (this.runtimeState == MachineRuntimeState.OPEN) {
                return;
            }

            if (this.runtimeReopenBlocked) {
                throw new IllegalStateException(
                    "Machine runtime cannot be reopened after failed cleanup");
            }

            Set<BlockPos> positions = new LinkedHashSet<>();
            Consumer<BlockPos> capabilityChanges = pos -> positions.add(pos.immutable());
            int startedParticipantCount = 0;

            this.runtimeState = MachineRuntimeState.OPENING;

            try {
                for (MachineRuntimeParticipant participant : this.runtimeParticipants) {
                    startedParticipantCount++;
                    participant.open(capabilityChanges);
                }

                this.runtimeState = MachineRuntimeState.OPEN;
                this.invalidateCapabilities(positions);
            } catch (RuntimeException | Error exception) {
                Throwable failure = this.closeRuntimeParticipants(
                    startedParticipantCount,
                    capabilityChanges,
                    exception
                );

                try {
                    this.invalidateCapabilities(positions);
                } catch (RuntimeException | Error cleanupException) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, cleanupException);
                }

                throwIfFailed(failure);
            }
        } finally {
            this.lifecycleOperationInProgress = false;
        }
    }

    @Override
    public final void setRemoved() {
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            Throwable failure = null;

            try {
                this.closeMachineRuntime();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            try {
                super.setRemoved();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            throwIfFailed(failure);
        } finally {
            this.lifecycleOperationInProgress = false;
        }
    }

    @Override
    public final void onChunkUnloaded() {
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            Throwable failure = null;

            try {
                this.closeMachineRuntime();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            try {
                super.onChunkUnloaded();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            throwIfFailed(failure);
        } finally {
            this.lifecycleOperationInProgress = false;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public final void setBlockState(
        @NonNull BlockState blockState
    )
    {
        Objects.requireNonNull(blockState, "blockState cannot be null");
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            Direction previousFacing = this.getFacing();
            super.setBlockState(blockState);
            Direction currentFacing = this.getFacing();

            if (previousFacing == currentFacing ||
                this.runtimeState == MachineRuntimeState.CLOSED)
            {
                return;
            }

            Set<BlockPos> positions = new LinkedHashSet<>();
            Consumer<BlockPos> capabilityChanges = pos -> positions.add(pos.immutable());
            this.facingSynchronizationInProgress = true;

            try {
                for (MachineRuntimeParticipant participant : this.runtimeParticipants) {
                    participant.onFacingChanged(previousFacing, currentFacing, capabilityChanges);
                }

                this.facingSynchronizationInProgress = false;
                this.invalidateCapabilities(positions);
            } catch (RuntimeException | Error exception) {
                Throwable failure = this.closeRuntimeParticipants(
                    this.runtimeParticipants.size(),
                    capabilityChanges,
                    exception
                );

                try {
                    this.invalidateCapabilities(positions);
                } catch (RuntimeException | Error cleanupException) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, cleanupException);
                }

                throwIfFailed(failure);
            }

        } finally {
            this.facingSynchronizationInProgress = false;
            this.lifecycleOperationInProgress = false;
        }
    }

    protected final @NonNull MachineRuntimeContext getRuntimeContext() {
        return this.runtimeContext;
    }

    protected final @NonNull MachineRuntimeState getMachineRuntimeState() {
        return this.runtimeState;
    }

    protected final @NonNull Direction getFacing() {
        BlockState state = this.getBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }

        return Direction.NORTH;
    }

    protected final boolean hasServerContext() {
        return this.level instanceof ServerLevel && !this.isRemoved();
    }

    protected final boolean isMachineRuntimeOpen() {
        return this.hasServerContext() &&
            this.runtimeState == MachineRuntimeState.OPEN &&
            !this.facingSynchronizationInProgress;
    }

    protected final void registerRuntimeParticipant(
        @NonNull MachineRuntimeParticipant participant
    )
    {
        Objects.requireNonNull(participant, "participant cannot be null");

        if (this.lifecycleOperationInProgress) {
            throw new IllegalStateException(
                "Cannot register runtime participant during lifecycle operation");
        }

        if (this.participantRegistrationClosed) {
            throw new IllegalStateException("Runtime participant registration is closed");
        }

        for (MachineRuntimeParticipant runtimeParticipant : this.runtimeParticipants) {
            if (participant == runtimeParticipant) {
                throw new IllegalStateException("Runtime participant is already registered");
            }
        }

        this.runtimeParticipants.add(participant);
    }

    protected void validateRuntimeDependencies() {
        // Implementation in child
    }

    private boolean isOwnerPresent() {
        if (!this.hasServerContext()) {
            return false;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }

        BlockPos pos = this.getBlockPos();
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;

        if (!serverLevel.getChunkSource().hasChunk(chunkX, chunkZ)) {
            return false;
        }

        BlockEntity blockEntity = serverLevel.getBlockEntity(pos);
        return blockEntity == this;
    }

    private void invalidateCapabilities(
        @NonNull Set<BlockPos> positions
    )
    {
        Objects.requireNonNull(positions, "positions cannot be null");

        if (positions.isEmpty()) {
            return;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }

        Throwable failure = null;

        for (BlockPos pos : positions) {
            try {
                int chunkX = pos.getX() >> 4;
                int chunkZ = pos.getZ() >> 4;

                if (serverLevel.getChunkSource().hasChunk(chunkX, chunkZ)) {
                    serverLevel.invalidateCapabilities(pos);
                }
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }
        }

        throwIfFailed(failure);
    }

    private void ensureNoLifecycleOperation() {
        if (this.lifecycleOperationInProgress) {
            throw new IllegalStateException(
                "Machine runtime lifecycle operation is already in progress");
        }
    }

    private void closeMachineRuntime() {
        if (this.runtimeState == MachineRuntimeState.CLOSED) {
            return;
        }

        Set<BlockPos> positions = new LinkedHashSet<>();
        Consumer<BlockPos> capabilityChanges = pos -> positions.add(pos.immutable());

        Throwable failure = this.closeRuntimeParticipants(
            this.runtimeParticipants.size(),
            capabilityChanges,
            null
        );

        try {
            this.invalidateCapabilities(positions);
        } catch (RuntimeException | Error exception) {
            this.runtimeReopenBlocked = true;
            failure = accumulateFailure(failure, exception);
        }

        throwIfFailed(failure);
    }

    private @Nullable Throwable closeRuntimeParticipants(
        int startedParticipantCount,
        @NonNull Consumer<BlockPos> capabilityChanges,
        @Nullable Throwable primaryFailure
    )
    {
        Objects.requireNonNull(capabilityChanges, "capabilityChanges cannot be null");

        if (startedParticipantCount < 0) {
            throw new IllegalArgumentException("startedParticipantCount cannot be negative");
        }

        if (startedParticipantCount > this.runtimeParticipants.size()) {
            throw new IllegalArgumentException(
                "startedParticipantCount cannot exceed registered participant count");
        }

        this.runtimeState = MachineRuntimeState.CLOSING;
        Throwable failure = primaryFailure;

        try {
            for (int i = startedParticipantCount - 1; i >= 0; i--) {
                try {
                    MachineRuntimeParticipant participant = this.runtimeParticipants.get(i);
                    participant.close(capabilityChanges);
                } catch (RuntimeException | Error exception) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, exception);
                }
            }
        } finally {
            this.runtimeState = MachineRuntimeState.CLOSED;
        }

        return failure;
    }

    private static @NonNull Throwable accumulateFailure(
        @Nullable Throwable primary,
        @NonNull Throwable failure
    )
    {
        if (primary == null) {
            return failure;
        }

        if (primary == failure) {
            return primary;
        }

        primary.addSuppressed(failure);
        return primary;
    }

    private static void throwIfFailed(
        @Nullable Throwable failure
    )
    {
        switch (failure) {
            case null -> {
            }
            case RuntimeException runtimeException -> throw runtimeException;
            case Error error -> throw error;
            default -> throw new IllegalStateException("Unexpected checked exception during machine runtime operation",
                failure
            );
        }
    }
}
