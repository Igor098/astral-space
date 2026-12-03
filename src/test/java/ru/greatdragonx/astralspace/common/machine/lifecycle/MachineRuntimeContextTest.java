package ru.greatdragonx.astralspace.common.machine.lifecycle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class MachineRuntimeContextTest {
    // MCTX-01
    @Test
    void shouldRejectNullDependencies() {
        BooleanSupplier serverContext = () -> true;
        BooleanSupplier runtimeOpen = () -> false;
        BooleanSupplier ownerPresent = () -> true;
        Supplier<BlockPos> origin = () -> BlockPos.ZERO;
        Supplier<Direction> facing = () -> Direction.NORTH;
        Runnable markDirty = () -> {
        };
        Consumer<Set<BlockPos>> capabilityInvalidator = positions -> {
        };

        assertAll(
            () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    null,
                    runtimeOpen,
                    ownerPresent,
                    origin,
                    facing,
                    markDirty,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    serverContext,
                    null,
                    ownerPresent,
                    origin,
                    facing,
                    markDirty,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    serverContext,
                    runtimeOpen,
                    null,
                    origin,
                    facing,
                    markDirty,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    serverContext,
                    runtimeOpen,
                    ownerPresent,
                    null,
                    facing,
                    markDirty,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    serverContext,
                    runtimeOpen,
                    ownerPresent,
                    origin,
                    null,
                    markDirty,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class, () -> new MachineRuntimeContext(
                    serverContext,
                    runtimeOpen,
                    ownerPresent,
                    origin,
                    facing,
                    null,
                    capabilityInvalidator
                )
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new MachineRuntimeContext(
                    serverContext,
                    runtimeOpen,
                    ownerPresent,
                    origin,
                    facing,
                    markDirty,
                    null
                )
            )
        );
    }

    // MCTX-02
    @Test
    void shouldStoreDependenciesWithoutInvokingThem() {
        BooleanSupplier serverContext = () -> fail("Unexpected serverContext invocation");
        BooleanSupplier runtimeOpen = () -> fail("Unexpected runtimeOpen invocation");
        BooleanSupplier ownerPresent = () -> fail("Unexpected ownerPresent invocation");
        Supplier<BlockPos> origin = () -> fail("Unexpected origin invocation");
        Supplier<Direction> facing = () -> fail("Unexpected facing invocation");
        Runnable markDirty = () -> fail("Unexpected markDirty invocation");
        Consumer<Set<BlockPos>> capabilityInvalidator = positions -> fail(
            "Unexpected capabilityInvalidator invocation");

        MachineRuntimeContext context = new MachineRuntimeContext(
            serverContext,
            runtimeOpen,
            ownerPresent,
            origin,
            facing,
            markDirty,
            capabilityInvalidator
        );

        assertAll(
            () -> assertSame(serverContext, context.serverContext()),
            () -> assertSame(runtimeOpen, context.runtimeOpen()),
            () -> assertSame(ownerPresent, context.ownerPresent()),
            () -> assertSame(origin, context.origin()),
            () -> assertSame(facing, context.facing()),
            () -> assertSame(markDirty, context.markDirty()),
            () -> assertSame(capabilityInvalidator, context.capabilityInvalidator())
        );
    }
}
