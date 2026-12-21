package ru.greatdragonx.astralspace.common.fluid.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.*;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;

class FluidPortTopologyTest {
    private static final FluidPortId A = new FluidPortId("test.a");
    private static final FluidPortId B = new FluidPortId("test.b");
    private static final FluidPortId C = new FluidPortId("test.c");
    private static final FluidPortId UNKNOWN = new FluidPortId("test.unknown");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final Direction[] FACINGS = {NORTH, EAST, SOUTH, WEST};

    @Test
    void shouldAcceptEmptyTopology() {
        PortTopology<FluidPortId> topology = topology();

        assertAll(
            () -> assertTrue(topology.points().isEmpty()),
            () -> assertTrue(topology.portIds().isEmpty())
        );
    }

    @Test
    void shouldRejectNullPointsListAndElement() {
        List<PortPoint<FluidPortId>> points = new ArrayList<>();
        points.add(point(A, BlockPos.ZERO, SOUTH));
        points.add(null);

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> new PortTopology<>(null)),
            () -> assertThrows(NullPointerException.class, () -> new PortTopology<>(points))
        );
    }

    @Test
    void shouldDefensivelyCopyPointsAndPreserveDeclarationOrder() {
        PortPoint<FluidPortId> c = point(C, BlockPos.ZERO, UP);
        PortPoint<FluidPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<FluidPortId> b = point(B, BlockPos.ZERO, EAST);
        List<PortPoint<FluidPortId>> source = new ArrayList<>(List.of(c, a, b));
        PortTopology<FluidPortId> topology = new PortTopology<>(source);

        source.clear();
        source.add(point(A, new BlockPos(1, 2, 3), WEST));

        assertAll(
            () -> assertEquals(List.of(c, a, b), topology.points()),
            () -> assertEquals(List.of(C, A, B), topology.portIds())
        );
    }

    @Test
    void shouldExposeUnmodifiablePointsAndPortIds() {
        PortPoint<FluidPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortTopology<FluidPortId> topology = topology(a);
        List<PortPoint<FluidPortId>> points = topology.points();
        List<FluidPortId> ids = topology.portIds();

        assertAll(
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> points.add(point(B, BlockPos.ZERO, EAST))
            ),
            () -> assertThrows(UnsupportedOperationException.class, () -> points.remove(a)),
            () -> assertThrows(UnsupportedOperationException.class, points::clear),
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.add(B)),
            () -> assertThrows(UnsupportedOperationException.class, () -> ids.remove(A)),
            () -> assertThrows(UnsupportedOperationException.class, ids::clear)
        );
    }

    @Test
    void shouldCompareTopologiesByOrderedPointValues() {
        PortTopology<FluidPortId> first = topology(
            point(A, BlockPos.ZERO, SOUTH),
            point(B, BlockPos.ZERO, EAST)
        );
        PortTopology<FluidPortId> equal = topology(
            point(new FluidPortId(A.value()), new BlockPos(0, 0, 0), SOUTH),
            point(B, BlockPos.ZERO, EAST)
        );
        PortTopology<FluidPortId> reordered = topology(first.points().get(1), first.points().get(0));

        assertAll(
            () -> assertEquals(first, equal),
            () -> assertEquals(first.hashCode(), equal.hashCode()),
            () -> assertNotEquals(first, reordered)
        );
    }

    @Test
    void shouldAcceptDifferentFacesAtSamePosition() {
        PortPoint<FluidPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<FluidPortId> b = point(B, BlockPos.ZERO, EAST);

        assertEquals(List.of(a, b), topology(a, b).points());
    }

    @Test
    void shouldAcceptSameFaceAtDifferentPositions() {
        PortPoint<FluidPortId> a = point(A, new BlockPos(-1, 0, 1), SOUTH);
        PortPoint<FluidPortId> b = point(B, new BlockPos(1, 0, 1), SOUTH);

        assertEquals(List.of(a, b), topology(a, b).points());
    }

    @Test
    void shouldRejectRepeatedPointAndDuplicateIdAtDifferentPhysicalPoints() {
        PortPoint<FluidPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<FluidPortId> duplicate = point(new FluidPortId(A.value()), new BlockPos(1, 2, 3), EAST);

        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> topology(a, a)),
            () -> assertThrows(IllegalArgumentException.class, () -> topology(a, duplicate))
        );
    }

    @Test
    void shouldRejectDuplicatePhysicalPointWithDifferentIdsAfterOtherValidPoints() {
        PortPoint<FluidPortId> a = point(A, new BlockPos(2, 3, 4), UP);
        PortPoint<FluidPortId> b = point(B, new BlockPos(2, 3, 4), EAST);
        PortPoint<FluidPortId> c = point(C, new BlockPos(2, 3, 4), UP);

        assertThrows(IllegalArgumentException.class, () -> topology(a, b, c));
    }

    @Test
    void shouldRotateAllTwentyFourFacingAndOutwardFaceCombinations() {
        Direction[] localFaces = {NORTH, EAST, SOUTH, WEST, UP, DOWN};
        Direction[][] expectedFaces =
            {{NORTH, EAST, SOUTH, WEST, UP, DOWN}, {EAST, SOUTH, WEST, NORTH, UP, DOWN}, {SOUTH, WEST, NORTH, EAST, UP, DOWN}, {WEST, NORTH, EAST, SOUTH, UP, DOWN}};
        BlockPos offset = new BlockPos(-3, -2, 4);
        BlockPos origin = new BlockPos(-100, 40, -200);
        BlockPos[] expectedPositions = {new BlockPos(-103, 38, -196), new BlockPos(
            -104,
            38,
            -203
        ), new BlockPos(-97, 38, -204), new BlockPos(-96, 38, -197)};

        for (int i = 0; i < FACINGS.length; i++) {
            for (int j = 0; j < localFaces.length; j++) {
                PortTopology<FluidPortId> topology = topology(point(A, offset, localFaces[j]));
                String context = "Facing: " + FACINGS[i] + ", local face: " + localFaces[j];

                assertEquals(
                    Optional.of(new WorldPortPoint(expectedPositions[i], expectedFaces[i][j])),
                    topology.resolvePort(A, origin, FACINGS[i]),
                    context
                );
                assertEquals(
                    Optional.of(A),
                    topology.findPort(
                        expectedPositions[i],
                        expectedFaces[i][j],
                        origin,
                        FACINGS[i]
                    ),
                    context
                );
            }
        }
    }

    @Test
    void shouldPreserveZeroAndPureVerticalOffsetsForAllFacings() {
        PortTopology<FluidPortId> topology = topology(
            point(A, BlockPos.ZERO, UP),
            point(B, new BlockPos(0, -5, 0), DOWN)
        );

        for (Direction facing : FACINGS) {
            assertResolved(topology, A, ORIGIN, facing, ORIGIN, UP);
            assertResolved(topology, B, ORIGIN, facing, new BlockPos(100, 59, 200), DOWN);
        }
    }

    @Test
    void shouldResolveTwoPortsWithSameLocalFaceIndependently() {
        PortTopology<FluidPortId> topology = twoOutputs();

        assertAll(
            () -> assertResolved(topology, A, ORIGIN, NORTH, new BlockPos(99, 64, 201), SOUTH),
            () -> assertResolved(topology, B, ORIGIN, NORTH, new BlockPos(101, 64, 201), SOUTH),
            () -> assertResolved(topology, A, ORIGIN, EAST, new BlockPos(99, 64, 199), WEST),
            () -> assertResolved(topology, B, ORIGIN, EAST, new BlockPos(99, 64, 201), WEST),
            () -> assertResolved(topology, A, ORIGIN, SOUTH, new BlockPos(101, 64, 199), NORTH),
            () -> assertResolved(topology, B, ORIGIN, SOUTH, new BlockPos(99, 64, 199), NORTH),
            () -> assertResolved(topology, A, ORIGIN, WEST, new BlockPos(101, 64, 201), EAST),
            () -> assertResolved(topology, B, ORIGIN, WEST, new BlockPos(101, 64, 199), EAST)
        );
    }

    @Test
    void shouldUseRequestedOriginAndFacingWithoutChangingTopology() {
        PortTopology<FluidPortId> topology = twoOutputs();
        List<PortPoint<FluidPortId>> original = List.copyOf(topology.points());
        BlockPos otherOrigin = new BlockPos(-10, 30, -20);
        FluidPortId equalA = new FluidPortId(A.value());

        assertNotSame(A, equalA);
        assertResolved(topology, equalA, ORIGIN, NORTH, new BlockPos(99, 64, 201), SOUTH);
        assertResolved(topology, B, ORIGIN, NORTH, new BlockPos(101, 64, 201), SOUTH);
        assertResolved(topology, equalA, otherOrigin, EAST, new BlockPos(-11, 30, -21), WEST);
        assertResolved(topology, B, otherOrigin, EAST, new BlockPos(-11, 30, -19), WEST);
        assertEquals(
            Optional.empty(),
            topology.findPort(new BlockPos(99, 64, 201), SOUTH, otherOrigin, EAST)
        );
        assertResolved(topology, equalA, ORIGIN, NORTH, new BlockPos(99, 64, 201), SOUTH);
        assertEquals(original, topology.points());
        assertEquals(List.of(A, B), topology.portIds());
    }

    @Test
    void shouldNotAliasMutableOriginEvenForZeroOffset() {
        BlockPos.MutableBlockPos origin = new BlockPos.MutableBlockPos(100, 64, 200);
        PortTopology<FluidPortId> topology = topology(point(A, BlockPos.ZERO, SOUTH));
        WorldPortPoint resolved = topology.resolvePort(A, origin, NORTH).orElseThrow();

        origin.set(10, 20, 30);

        assertAll(
            () -> assertEquals(ORIGIN, resolved.worldPos()),
            () -> assertFalse(resolved.worldPos() instanceof BlockPos.MutableBlockPos),
            () -> assertResolved(topology, A, origin, NORTH, new BlockPos(10, 20, 30), SOUTH)
        );
    }

    @Test
    void shouldRoundTripEveryPortAcrossAllFacingsAndMultipleOrigins() {
        PortTopology<FluidPortId> topology = topology(
            point(A, new BlockPos(-1, 0, 1), SOUTH),
            point(B, new BlockPos(1, 0, 1), SOUTH),
            point(C, new BlockPos(-1, 0, 1), UP),
            point(new FluidPortId("test.d"), new BlockPos(2, -3, 4), DOWN)
        );

        for (BlockPos origin : List.of(ORIGIN, new BlockPos(-50, 30, -80))) {
            for (Direction facing : FACINGS) {
                Set<WorldPortPoint> resolvedPoints = new HashSet<>();
                for (FluidPortId id : topology.portIds()) {
                    WorldPortPoint resolved = topology.resolvePort(id, origin, facing)
                        .orElseThrow();
                    assertTrue(resolvedPoints.add(resolved));
                    assertEquals(
                        Optional.of(id),
                        topology.findPort(
                            resolved.worldPos(),
                            resolved.outwardFace(),
                            origin,
                            facing
                        )
                    );
                }
            }
        }
    }

    @Test
    void shouldDistinguishDifferentFacesAtSameWorldPosition() {
        PortTopology<FluidPortId> topology = topology(
            point(A, new BlockPos(2, 1, 3), SOUTH),
            point(B, new BlockPos(2, 1, 3), EAST),
            point(C, new BlockPos(2, 1, 3), UP)
        );
        BlockPos worldPos = new BlockPos(97, 65, 202);

        assertAll(
            () -> assertEquals(Optional.of(A), topology.findPort(worldPos, WEST, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(B), topology.findPort(worldPos, SOUTH, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(C), topology.findPort(worldPos, UP, ORIGIN, EAST)),
            () -> assertEquals(Optional.empty(), topology.findPort(worldPos, NORTH, ORIGIN, EAST))
        );
    }

    @Test
    void shouldReturnEmptyWhenOnlyPositionOrOnlyFaceMatches() {
        PortTopology<FluidPortId> topology = twoOutputs();

        assertAll(
            () -> assertEquals(
                Optional.empty(),
                topology.findPort(new BlockPos(99, 64, 199), EAST, ORIGIN, EAST)
            ),
            () -> assertEquals(Optional.empty(), topology.findPort(ORIGIN, WEST, ORIGIN, EAST))
        );
    }

    @Test
    void shouldNotTreatNeighborPositionAsPortPosition() {
        PortTopology<FluidPortId> topology = topology(point(A, BlockPos.ZERO, SOUTH));

        assertEquals(
            Optional.empty(),
            topology.findPort(new BlockPos(100, 64, 201), SOUTH, ORIGIN, NORTH)
        );
    }

    @Test
    void shouldReturnEmptyForUnknownIdAndEmptyTopology() {
        assertAll(
            () -> assertEquals(Optional.empty(), twoOutputs().resolvePort(UNKNOWN, ORIGIN, NORTH)),
            () -> assertEquals(Optional.empty(), topology().resolvePort(A, ORIGIN, NORTH)),
            () -> assertEquals(Optional.empty(), topology().findPort(ORIGIN, UP, ORIGIN, NORTH))
        );
    }

    @Test
    void shouldRejectNullResolveArgumentsBeforeSearching() {
        for (PortTopology<FluidPortId> topology : List.of(topology(), twoOutputs())) {
            assertAll(
                () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.resolvePort(null, ORIGIN, NORTH)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.resolvePort(UNKNOWN, null, NORTH)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.resolvePort(UNKNOWN, ORIGIN, null)
                )
            );
        }
    }

    @Test
    void shouldRejectNullFindArgumentsBeforeSearching() {
        for (PortTopology<FluidPortId> topology : List.of(topology(), twoOutputs())) {
            assertAll(
                () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.findPort(null, SOUTH, ORIGIN, NORTH)
                ), () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.findPort(ORIGIN, null, ORIGIN, NORTH)
                ), () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.findPort(ORIGIN, SOUTH, null, NORTH)
                ), () -> assertThrows(
                    NullPointerException.class,
                    () -> topology.findPort(ORIGIN, SOUTH, ORIGIN, null)
                )
            );
        }
    }

    @Test
    void shouldRejectVerticalFacingBeforeSearchingEvenWithVerticalOutwardFace() {
        for (PortTopology<FluidPortId> topology : List.of(
            topology(),
            twoOutputs(),
            topology(point(A, BlockPos.ZERO, UP))
        )) {
            for (Direction facing : List.of(UP, DOWN)) {
                assertAll(
                    () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> topology.resolvePort(A, ORIGIN, facing)
                    ), () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> topology.resolvePort(UNKNOWN, ORIGIN, facing)
                    ), () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> topology.findPort(ORIGIN, UP, ORIGIN, facing)
                    ), () -> assertThrows(
                        IllegalArgumentException.class,
                        () -> topology.findPort(ORIGIN, DOWN, ORIGIN, facing)
                    )
                );
            }
        }
    }

    @Test
    void shouldAllowEnergyAndFluidPortsAtSameWorldPointWithIndependentIds() {
        FluidPortId fluidId = new FluidPortId("test.shared");
        EnergyPortId energyId = new EnergyPortId("test.shared");
        BlockPos offset = new BlockPos(-2, 1, 3);
        PortTopology<FluidPortId> fluid = topology(point(fluidId, offset, SOUTH));
        PortTopology<EnergyPortId> energy = new PortTopology<>(List.of(new PortPoint<>(
            energyId,
            offset,
            SOUTH
        )));
        BlockPos expected = new BlockPos(97, 65, 198);
        WorldPortPoint worldPoint = new WorldPortPoint(expected, WEST);

        assertAll(
            () -> assertEquals(Optional.of(worldPoint), fluid.resolvePort(fluidId, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(worldPoint), energy.resolvePort(energyId, ORIGIN, EAST)),
            () -> assertNotEquals(fluidId, energyId),
            () -> assertEquals(Optional.of(fluidId), fluid.findPort(expected, WEST, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(energyId), energy.findPort(expected, WEST, ORIGIN, EAST))
        );
    }

    private static PortPoint<FluidPortId> point(FluidPortId id, BlockPos offset, Direction face) {
        return new PortPoint<>(id, offset, face);
    }

    @SafeVarargs
    private static PortTopology<FluidPortId> topology(PortPoint<FluidPortId>... points) {
        return new PortTopology<>(List.of(points));
    }

    private static PortTopology<FluidPortId> twoOutputs() {
        return topology(
            point(A, new BlockPos(-1, 0, 1), SOUTH),
            point(B, new BlockPos(1, 0, 1), SOUTH)
        );
    }

    private static void assertResolved(
        PortTopology<FluidPortId> topology,
        FluidPortId id,
        BlockPos origin,
        Direction facing,
        BlockPos expectedPosition,
        Direction expectedFace
    )
    {
        assertAll(
            () -> assertEquals(
                Optional.of(new WorldPortPoint(expectedPosition, expectedFace)),
                topology.resolvePort(id, origin, facing)
            ),
            () -> assertEquals(
                Optional.of(id),
                topology.findPort(expectedPosition, expectedFace, origin, facing)
            )
        );
    }
}
