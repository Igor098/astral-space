package ru.greatdragonx.astralspace.common.fluid.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FluidPortPointTest {
    private static final FluidPortId PORT = new FluidPortId("test.port");
    private static final FluidPortId OTHER_PORT = new FluidPortId("test.other");

    @Test
    void shouldCreatePointWithProvidedValues() {
        BlockPos offset = new BlockPos(-2, 3, -4);
        FluidPortPoint point = new FluidPortPoint(PORT, offset, Direction.SOUTH);

        assertAll(
            () -> assertEquals(PORT, point.portId()),
            () -> assertEquals(offset, point.localOffset()),
            () -> assertEquals(Direction.SOUTH, point.localOutwardFace())
        );
    }

    @Test
    void shouldAcceptZeroOffsetForSingleBlockMachine() {
        FluidPortPoint point = new FluidPortPoint(PORT, BlockPos.ZERO, Direction.SOUTH);

        assertEquals(BlockPos.ZERO, point.localOffset());
    }

    @Test
    void shouldAcceptNegativeCoordinatesAndNonZeroVerticalOffset() {
        BlockPos offset = new BlockPos(-2, -3, -4);
        FluidPortPoint point = new FluidPortPoint(PORT, offset, Direction.DOWN);

        assertEquals(offset, point.localOffset());
    }

    @Test
    void shouldAcceptAllSixOutwardFaces() {
        for (Direction face : Direction.values()) {
            FluidPortPoint point = new FluidPortPoint(PORT, BlockPos.ZERO, face);

            assertEquals(face, point.localOutwardFace(), "Face: " + face);
        }
    }

    @Test
    void shouldRejectNullPortId() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortPoint(null, BlockPos.ZERO, Direction.SOUTH)
        );
    }

    @Test
    void shouldRejectNullLocalOffset() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortPoint(PORT, null, Direction.SOUTH)
        );
    }

    @Test
    void shouldRejectNullLocalOutwardFace() {
        assertThrows(
            NullPointerException.class,
            () -> new FluidPortPoint(PORT, BlockPos.ZERO, null)
        );
    }

    @Test
    void shouldDefensivelyCopyMutableBlockPos() {
        BlockPos.MutableBlockPos offset = new BlockPos.MutableBlockPos(1, 0, 2);
        FluidPortPoint point = new FluidPortPoint(PORT, offset, Direction.SOUTH);

        offset.set(6, 3, -4);

        assertAll(
            () -> assertEquals(new BlockPos(1, 0, 2), point.localOffset()),
            () -> assertNotSame(offset, point.localOffset()),
            () -> assertFalse(point.localOffset() instanceof BlockPos.MutableBlockPos)
        );
    }

    @Test
    void shouldPreserveHashAndSetMembershipAfterOriginalOffsetChanges() {
        BlockPos.MutableBlockPos offset = new BlockPos.MutableBlockPos(-1, 0, 2);
        FluidPortPoint point = new FluidPortPoint(PORT, offset, Direction.SOUTH);
        FluidPortPoint expected = new FluidPortPoint(
            new FluidPortId(PORT.value()),
            new BlockPos(-1, 0, 2),
            Direction.SOUTH
        );
        Set<FluidPortPoint> points = new HashSet<>(Set.of(point));
        int originalHash = point.hashCode();

        offset.set(5, 1, -7);

        assertAll(
            () -> assertEquals(expected, point),
            () -> assertEquals(originalHash, point.hashCode()),
            () -> assertTrue(points.contains(expected))
        );
    }

    @Test
    void shouldComparePointsByAllThreeValues() {
        FluidPortPoint point = new FluidPortPoint(PORT, BlockPos.ZERO, Direction.SOUTH);
        FluidPortPoint equal = new FluidPortPoint(
            new FluidPortId(PORT.value()),
            new BlockPos(0, 0, 0),
            Direction.SOUTH
        );

        assertAll(
            () -> assertEquals(point, equal),
            () -> assertEquals(point.hashCode(), equal.hashCode()),
            () -> assertNotEquals(
                point,
                new FluidPortPoint(OTHER_PORT, BlockPos.ZERO, Direction.SOUTH)
            ),
            () -> assertNotEquals(
                point,
                new FluidPortPoint(PORT, new BlockPos(1, 0, 0), Direction.SOUTH)
            ),
            () -> assertNotEquals(point, new FluidPortPoint(PORT, BlockPos.ZERO, Direction.EAST))
        );
    }
}
