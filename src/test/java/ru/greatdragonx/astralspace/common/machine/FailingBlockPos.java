package ru.greatdragonx.astralspace.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Тестовая позиция, позволяющая имитировать сбой
 * при получении неизменяемого представления.
 */
public final class FailingBlockPos extends BlockPos {
    private @Nullable Throwable failure;

    public FailingBlockPos(@NonNull BlockPos position) {
        super(position.getX(), position.getY(), position.getZ());
    }

    public void setFailure(@Nullable Throwable failure) {
        this.failure = failure;
    }

    @Override
    public @NonNull BlockPos immutable() {
        if (this.failure instanceof RuntimeException exception) {
            throw exception;
        }

        if (this.failure instanceof Error error) {
            throw error;
        }

        return this;
    }

    @Override
    public @NonNull BlockPos offset(@NonNull Vec3i offset) {
        if (BlockPos.ZERO.equals(offset)) {
            return this;
        }

        return super.offset(offset);
    }
}
