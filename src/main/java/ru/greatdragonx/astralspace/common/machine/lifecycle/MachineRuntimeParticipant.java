package ru.greatdragonx.astralspace.common.machine.lifecycle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;

public interface MachineRuntimeParticipant {
    void open(@NonNull Consumer<BlockPos> capabilityChanges);

    void close(@NonNull Consumer<BlockPos> capabilityChanges);

    void onFacingChanged(
        @NonNull Direction previousFacing,
        @NonNull Direction currentFacing,
        @NonNull Consumer<BlockPos> capabilityChanges
    );
}
