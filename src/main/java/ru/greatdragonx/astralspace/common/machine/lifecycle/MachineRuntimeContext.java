package ru.greatdragonx.astralspace.common.machine.lifecycle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public record MachineRuntimeContext(
    @NonNull BooleanSupplier serverContext,
    @NonNull BooleanSupplier runtimeOpen,
    @NonNull BooleanSupplier ownerPresent,
    @NonNull Supplier<BlockPos> origin,
    @NonNull Supplier<Direction> facing,
    @NonNull Runnable markDirty,
    @NonNull Consumer<Set<BlockPos>> capabilityInvalidator
)
{
    public MachineRuntimeContext {
        Objects.requireNonNull(serverContext, "serverContext cannot be null");
        Objects.requireNonNull(runtimeOpen, "runtimeOpen cannot be null");
        Objects.requireNonNull(ownerPresent, "ownerPresent cannot be null");
        Objects.requireNonNull(origin, "origin cannot be null");
        Objects.requireNonNull(facing, "facing cannot be null");
        Objects.requireNonNull(markDirty, "markDirty cannot be null");
        Objects.requireNonNull(capabilityInvalidator, "capabilityInvalidator cannot be null");
    }
}
