package ru.greatdragonx.astralspace.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.*;

/**
 * ITOP-01: independent contract of the shared world port point.
 * These five tests are moved from EnergyPortTopologyTest.
 */
class WorldPortPointTest {
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);

    @Test
    void shouldCreateWorldPortPointForEveryDirection() {
        for (Direction face : Direction.values()) {
            WorldPortPoint point = new WorldPortPoint(ORIGIN, face);
            assertEquals(ORIGIN, point.worldPos());
            assertEquals(face, point.outwardFace());
        }
    }

    @Test
    void shouldRejectNullWorldPortPointPosition() {
        assertThrows(NullPointerException.class, () -> new WorldPortPoint(null, SOUTH));
    }

    @Test
    void shouldRejectNullWorldPortPointFace() {
        assertThrows(NullPointerException.class, () -> new WorldPortPoint(ORIGIN, null));
    }

    @Test
    void shouldDefensivelyCopyMutableWorldPortPointPosition() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(100, 64, 200);
        WorldPortPoint point = new WorldPortPoint(pos, SOUTH);
        int originalHash = point.hashCode();
        Set<WorldPortPoint> points = new HashSet<>(Set.of(point));

        pos.set(2, 3, 4);

        assertAll(
            () -> assertEquals(ORIGIN, point.worldPos()),
            () -> assertNotSame(pos, point.worldPos()),
            () -> assertFalse(point.worldPos() instanceof BlockPos.MutableBlockPos),
            () -> assertEquals(originalHash, point.hashCode()),
            () -> assertTrue(points.contains(point)),
            () -> assertTrue(points.contains(new WorldPortPoint(ORIGIN, SOUTH)))
        );
    }

    @Test
    void shouldCompareWorldPortPointsByPositionAndFace() {
        WorldPortPoint a = new WorldPortPoint(ORIGIN, SOUTH);
        WorldPortPoint equal = new WorldPortPoint(new BlockPos(100, 64, 200), SOUTH);

        assertAll(
            () -> assertEquals(a, equal),
            () -> assertEquals(a.hashCode(), equal.hashCode()),
            () -> assertNotEquals(a, new WorldPortPoint(ORIGIN, NORTH)),
            () -> assertNotEquals(a, new WorldPortPoint(new BlockPos(100, 65, 200), SOUTH))
        );
    }
}
