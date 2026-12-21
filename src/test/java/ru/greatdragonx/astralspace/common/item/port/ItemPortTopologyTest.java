package ru.greatdragonx.astralspace.common.item.port;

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

class ItemPortTopologyTest {
    private static final ItemPortId A = new ItemPortId("test.a");
    private static final ItemPortId B = new ItemPortId("test.b");
    private static final ItemPortId C = new ItemPortId("test.c");
    private static final ItemPortId UNKNOWN = new ItemPortId("test.unknown");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final Direction[] FACINGS = {NORTH, EAST, SOUTH, WEST};

    // ITOP-04
    @Test
    void shouldAcceptEmptyTopology() {
        PortTopology<ItemPortId> topology = topology();

        assertAll(
            () -> assertTrue(topology.points().isEmpty()),
            () -> assertTrue(topology.portIds().isEmpty())
        );
    }

    @Test
    void shouldRejectNullPointsListAndElement() {
        List<PortPoint<ItemPortId>> points = new ArrayList<>();
        points.add(point(A, BlockPos.ZERO, SOUTH));
        points.add(null);

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> new PortTopology<>(null)),
            () -> assertThrows(NullPointerException.class, () -> new PortTopology<>(points))
        );
    }

    @Test
    void shouldDefensivelyCopyPointsAndPreserveDeclarationOrder() {
        PortPoint<ItemPortId> c = point(C, BlockPos.ZERO, UP);
        PortPoint<ItemPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<ItemPortId> b = point(B, BlockPos.ZERO, EAST);
        List<PortPoint<ItemPortId>> source = new ArrayList<>(List.of(c, a, b));
        PortTopology<ItemPortId> topology = new PortTopology<>(source);

        source.clear();
        source.add(point(A, new BlockPos(1, 2, 3), WEST));

        assertAll(
            () -> assertEquals(List.of(c, a, b), topology.points()),
            () -> assertEquals(List.of(C, A, B), topology.portIds())
        );
    }

    @Test
    void shouldExposeUnmodifiablePointsAndPortIds() {
        PortPoint<ItemPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortTopology<ItemPortId> topology = topology(a);
        List<PortPoint<ItemPortId>> points = topology.points();
        List<ItemPortId> ids = topology.portIds();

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
        PortTopology<ItemPortId> first = topology(
            point(A, BlockPos.ZERO, SOUTH),
            point(B, BlockPos.ZERO, EAST)
        );
        PortTopology<ItemPortId> equal = topology(
            point(new ItemPortId(A.value()), new BlockPos(0, 0, 0), SOUTH),
            point(B, BlockPos.ZERO, EAST)
        );
        PortTopology<ItemPortId> reordered = topology(first.points().get(1), first.points().get(0));

        assertAll(
            () -> assertEquals(first, equal),
            () -> assertEquals(first.hashCode(), equal.hashCode()),
            () -> assertNotEquals(first, reordered)
        );
    }

    // ITOP-05
    @Test
    void shouldAcceptDifferentFacesAtSamePosition() {
        PortPoint<ItemPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<ItemPortId> b = point(B, BlockPos.ZERO, EAST);

        assertEquals(List.of(a, b), topology(a, b).points());
    }

    @Test
    void shouldAcceptSameFaceAtDifferentPositions() {
        PortPoint<ItemPortId> a = point(A, new BlockPos(-1, 0, 1), SOUTH);
        PortPoint<ItemPortId> b = point(B, new BlockPos(1, 0, 1), SOUTH);

        assertEquals(List.of(a, b), topology(a, b).points());
    }

    @Test
    void shouldRejectRepeatedPointAndDuplicateIdAtDifferentPhysicalPoints() {
        PortPoint<ItemPortId> a = point(A, BlockPos.ZERO, SOUTH);
        PortPoint<ItemPortId> duplicate = point(new ItemPortId(A.value()), new BlockPos(1, 2, 3), EAST);

        assertAll(
            () -> assertThrows(IllegalArgumentException.class, () -> topology(a, a)),
            () -> assertThrows(IllegalArgumentException.class, () -> topology(a, duplicate))
        );
    }

    @Test
    void shouldRejectDuplicatePhysicalPointWithDifferentIdsAfterOtherValidPoints() {
        PortPoint<ItemPortId> a = point(A, new BlockPos(2, 3, 4), UP);
        PortPoint<ItemPortId> b = point(B, new BlockPos(2, 3, 4), EAST);
        PortPoint<ItemPortId> c = point(C, new BlockPos(2, 3, 4), UP);

        assertThrows(IllegalArgumentException.class, () -> topology(a, b, c));
    }

    // ITOP-06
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
                PortTopology<ItemPortId> topology = topology(point(A, offset, localFaces[j]));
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
        PortTopology<ItemPortId> topology = topology(
            point(A, BlockPos.ZERO, UP),
            point(B, new BlockPos(0, -5, 0), DOWN)
        );

        for (Direction facing : FACINGS) {
            assertResolved(topology, A, ORIGIN, facing, ORIGIN, UP);
            assertResolved(topology, B, ORIGIN, facing, new BlockPos(100, 59, 200), DOWN);
        }
    }

    // ITOP-07
    @Test
    void shouldResolveTwoPortsWithSameLocalFaceIndependently() {
        PortTopology<ItemPortId> topology = twoOutputs();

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
        PortTopology<ItemPortId> topology = twoOutputs();
        List<PortPoint<ItemPortId>> original = List.copyOf(topology.points());
        BlockPos otherOrigin = new BlockPos(-10, 30, -20);
        ItemPortId equalA = new ItemPortId(A.value());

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
        PortTopology<ItemPortId> topology = topology(point(A, BlockPos.ZERO, SOUTH));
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
        PortTopology<ItemPortId> topology = topology(
            point(A, new BlockPos(-1, 0, 1), SOUTH),
            point(B, new BlockPos(1, 0, 1), SOUTH),
            point(C, new BlockPos(-1, 0, 1), UP),
            point(new ItemPortId("test.d"), new BlockPos(2, -3, 4), DOWN)
        );

        for (BlockPos origin : List.of(ORIGIN, new BlockPos(-50, 30, -80))) {
            for (Direction facing : FACINGS) {
                Set<WorldPortPoint> resolvedPoints = new HashSet<>();
                for (ItemPortId id : topology.portIds()) {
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

    // ITOP-08
    @Test
    void shouldDistinguishDifferentFacesAtSameWorldPosition() {
        PortTopology<ItemPortId> topology = topology(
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
        PortTopology<ItemPortId> topology = twoOutputs();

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
        PortTopology<ItemPortId> topology = topology(point(A, BlockPos.ZERO, SOUTH));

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

    // ITOP-09
    @Test
    void shouldRejectNullResolveArgumentsBeforeSearching() {
        for (PortTopology<ItemPortId> topology : List.of(topology(), twoOutputs())) {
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
        for (PortTopology<ItemPortId> topology : List.of(topology(), twoOutputs())) {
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
        for (PortTopology<ItemPortId> topology : List.of(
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

    // ITOP-02: только геометрия; независимость настроек проверяется интеграционно.
    @Test
    void shouldAllowEnergyAndItemPortsAtSameWorldPointWithIndependentIds() {
        ItemPortId itemId = new ItemPortId("test.shared");
        EnergyPortId energyId = new EnergyPortId("test.shared");
        BlockPos offset = new BlockPos(-2, 1, 3);
        PortTopology<ItemPortId> item = topology(point(itemId, offset, SOUTH));
        PortTopology<EnergyPortId> energy = new PortTopology<>(List.of(new PortPoint<>(
            energyId,
            offset,
            SOUTH
        )));
        BlockPos expected = new BlockPos(97, 65, 198);
        WorldPortPoint worldPoint = new WorldPortPoint(expected, WEST);

        assertAll(
            () -> assertEquals(Optional.of(worldPoint), item.resolvePort(itemId, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(worldPoint), energy.resolvePort(energyId, ORIGIN, EAST)),
            () -> assertNotEquals(itemId, energyId),
            () -> assertEquals(Optional.of(itemId), item.findPort(expected, WEST, ORIGIN, EAST)),
            () -> assertEquals(Optional.of(energyId), energy.findPort(expected, WEST, ORIGIN, EAST))
        );
    }

    private static PortPoint<ItemPortId> point(ItemPortId id, BlockPos offset, Direction face) {
        return new PortPoint<>(id, offset, face);
    }

    @SafeVarargs
    private static PortTopology<ItemPortId> topology(PortPoint<ItemPortId>... points) {
        return new PortTopology<>(List.of(points));
    }

    private static PortTopology<ItemPortId> twoOutputs() {
        return topology(
            point(A, new BlockPos(-1, 0, 1), SOUTH),
            point(B, new BlockPos(1, 0, 1), SOUTH)
        );
    }

    private static void assertResolved(
        PortTopology<ItemPortId> topology,
        ItemPortId id,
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
