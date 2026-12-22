package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.FailingBlockPos;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;

import java.util.*;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static org.junit.jupiter.api.Assertions.*;

class PortExposureTrackerTest {
    private static final TestPortId A = new TestPortId("test.a");
    private static final TestPortId B = new TestPortId("test.b");
    private static final TestPortId C = new TestPortId("test.c");
    private static final TestPortId D = new TestPortId("test.d");
    private static final TestPortId E = new TestPortId("test.e");
    private static final TestPortId UNKNOWN = new TestPortId("test.unknown");

    private static final WorldPortPoint FIRST = point(10, NORTH);
    private static final WorldPortPoint SECOND = point(11, NORTH);
    private static final WorldPortPoint THIRD = point(12, NORTH);
    private static final WorldPortPoint FOURTH = point(13, NORTH);
    private static final WorldPortPoint FIFTH = point(14, NORTH);
    private static final WorldPortPoint MOVED = point(15, NORTH);

    // RPEXPOSE-01
    @Test
    void shouldValidateDeclarationsAndAcceptEmptyTracker() {
        assertAll(
            () -> assertThrows(NullPointerException.class, () ->
                new PortExposureTracker<TestPortId>(null)),
            () -> assertThrows(NullPointerException.class, () ->
                new PortExposureTracker<>(Arrays.asList(A, null))),
            () -> assertThrows(IllegalArgumentException.class, () ->
                new PortExposureTracker<>(List.of(A, new TestPortId(A.value()))))
        );

        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of());
        MachineResourceChanges changes = new MachineResourceChanges();

        assertTrue(tracker.getExposedPoint(A).isEmpty());
        assertThrows(NullPointerException.class, () -> tracker.getExposedPoint(null));
        tracker.synchronize(Map.of(), Set.of(), changes);
        tracker.close(changes);
        assertTrue(changes.isEmpty());
        assertThrows(IllegalArgumentException.class, () ->
            tracker.synchronize(Map.of(A, FIRST), Set.of(), changes));
        assertTrue(changes.isEmpty());
    }

    // RPEXPOSE-01, RPEXPOSE-02
    @Test
    void shouldCopyDeclaredIdsAndFullSnapshotWithoutDependingOnMapOrder() {
        List<TestPortId> ids = new ArrayList<>(List.of(A, B));
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(ids);
        ids.clear();
        ids.add(UNKNOWN);

        Map<TestPortId, WorldPortPoint> current = new LinkedHashMap<>();
        current.put(B, SECOND);
        current.put(A, FIRST);

        MachineResourceChanges changes = new MachineResourceChanges();
        tracker.synchronize(current, Set.of(), changes);
        assertChanges(changes, List.of(FIRST.worldPos(), SECOND.worldPos()),
            List.of(FIRST.worldPos(), SECOND.worldPos()));

        current.clear();
        current.put(A, THIRD);
        assertEquals(Optional.of(FIRST), tracker.getExposedPoint(A));
        assertEquals(Optional.of(SECOND), tracker.getExposedPoint(B));
        assertTrue(tracker.getExposedPoint(UNKNOWN).isEmpty());

        MachineResourceChanges next = new MachineResourceChanges();
        tracker.synchronize(current, Set.of(), next);
        assertChanges(next, List.of(FIRST.worldPos(), THIRD.worldPos(), SECOND.worldPos()),
            List.of(FIRST.worldPos(), THIRD.worldPos(), SECOND.worldPos()));
        assertEquals(Optional.of(THIRD), tracker.getExposedPoint(A));
        assertTrue(tracker.getExposedPoint(B).isEmpty());
    }

    // RPEXPOSE-01
    @Test
    void shouldRejectInvalidSnapshotBeforeChangingSnapshotOrAccumulator() {
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of(A, B));
        tracker.synchronize(Map.of(A, FIRST), Set.of(), new MachineResourceChanges());

        MachineResourceChanges changes = new MachineResourceChanges();
        changes.addCapabilityChange(FOURTH.worldPos());
        changes.addNeighborChange(FIFTH.worldPos());

        Map<TestPortId, WorldPortPoint> nullKey = new HashMap<>();
        nullKey.put(A, SECOND);
        nullKey.put(null, THIRD);
        Map<TestPortId, WorldPortPoint> nullValue = new HashMap<>();
        nullValue.put(A, SECOND);
        nullValue.put(B, null);

        assertAll(
            () -> assertThrows(NullPointerException.class, () ->
                tracker.synchronize(null, Set.of(), changes)),
            () -> assertThrows(NullPointerException.class, () ->
                tracker.synchronize(Map.of(A, SECOND), null, changes)),
            () -> assertThrows(NullPointerException.class, () ->
                tracker.synchronize(Map.of(A, SECOND), Set.of(), null)),
            () -> assertThrows(NullPointerException.class, () ->
                tracker.synchronize(nullKey, Set.of(), changes)),
            () -> assertThrows(NullPointerException.class, () ->
                tracker.synchronize(nullValue, Set.of(), changes)),
            () -> assertThrows(IllegalArgumentException.class, () ->
                tracker.synchronize(Map.of(A, SECOND, UNKNOWN, THIRD), Set.of(), changes)),
            () -> assertThrows(NullPointerException.class, () -> tracker.close(null))
        );

        assertEquals(Optional.of(FIRST), tracker.getExposedPoint(A));
        assertTrue(tracker.getExposedPoint(B).isEmpty());
        assertTrue(tracker.getExposedPoint(UNKNOWN).isEmpty());
        assertChanges(changes, List.of(FOURTH.worldPos()), List.of(FIFTH.worldPos()));
    }

    // RPEXPOSE-02
    @Test
    void shouldCollectAppearedDisappearedMovedAndTurnedPointsInDeclaredOrder() {
        PortExposureTracker<TestPortId> tracker =
            new PortExposureTracker<>(List.of(C, A, E, B, D));

        tracker.synchronize(
            Map.of(A, FIRST, B, SECOND, C, THIRD, D, FOURTH),
            Set.of(),
            new MachineResourceChanges()
        );

        Map<TestPortId, WorldPortPoint> current = new LinkedHashMap<>();
        current.put(D, point(13, NORTH));
        current.put(E, FIFTH);
        current.put(A, MOVED);
        current.put(C, point(12, EAST));

        MachineResourceChanges changes = new MachineResourceChanges();
        tracker.synchronize(current, Set.of(), changes);

        List<BlockPos> expected = List.of(
            THIRD.worldPos(), FIRST.worldPos(), MOVED.worldPos(),
            FIFTH.worldPos(), SECOND.worldPos()
        );
        assertChanges(changes, expected, expected);

        assertEquals(Optional.of(point(12, EAST)), tracker.getExposedPoint(C));
        assertEquals(Optional.of(MOVED), tracker.getExposedPoint(A));
        assertEquals(Optional.of(FIFTH), tracker.getExposedPoint(E));
        assertTrue(tracker.getExposedPoint(B).isEmpty());
        assertEquals(Optional.of(FOURTH), tracker.getExposedPoint(D));

        MachineResourceChanges noChanges = new MachineResourceChanges();
        tracker.synchronize(
            Map.of(D, point(13, NORTH), C, point(12, EAST), A, point(15, NORTH), E, point(14, NORTH)),
            Set.of(),
            noChanges
        );
        assertTrue(noChanges.isEmpty());
    }

    // RPEXPOSE-03
    @Test
    void shouldAppendAdditionalCapabilityPositionsAfterDiffAndPreserveAccumulatedChanges() {
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of(A, B));
        tracker.synchronize(Map.of(A, FIRST), Set.of(), new MachineResourceChanges());

        MachineResourceChanges changes = new MachineResourceChanges();
        changes.addCapabilityChange(FOURTH.worldPos());
        changes.addNeighborChange(FIFTH.worldPos());
        Set<BlockPos> additional = new LinkedHashSet<>(List.of(
            THIRD.worldPos(), FIRST.worldPos(), FIFTH.worldPos(), FOURTH.worldPos()
        ));

        tracker.synchronize(Map.of(A, SECOND), additional, changes);

        assertChanges(
            changes,
            List.of(FOURTH.worldPos(), FIRST.worldPos(), SECOND.worldPos(),
                THIRD.worldPos(), FIFTH.worldPos()),
            List.of(FIFTH.worldPos(), FIRST.worldPos(), SECOND.worldPos())
        );

        MachineResourceChanges extraOnly = new MachineResourceChanges();
        tracker.synchronize(Map.of(A, SECOND), Set.of(THIRD.worldPos()), extraOnly);
        assertChanges(extraOnly, List.of(THIRD.worldPos()), List.of());
    }

    // RPEXPOSE-04
    @Test
    void shouldKeepPreviousSnapshotAndAccumulatedChangesWhenAddingAdditionalPositionFails() {
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of(A, B));
        tracker.synchronize(Map.of(A, FIRST), Set.of(), new MachineResourceChanges());

        MachineResourceChanges changes = new MachineResourceChanges();
        changes.addNeighborChange(FOURTH.worldPos());
        Set<BlockPos> additional = new LinkedHashSet<>(Arrays.asList(THIRD.worldPos(), null));

        assertThrows(NullPointerException.class, () ->
            tracker.synchronize(Map.of(A, SECOND), additional, changes));

        assertChanges(
            changes,
            List.of(FIRST.worldPos(), SECOND.worldPos(), THIRD.worldPos()),
            List.of(FOURTH.worldPos(), FIRST.worldPos(), SECOND.worldPos())
        );
        assertEquals(Optional.of(FIRST), tracker.getExposedPoint(A));

        MachineResourceChanges retry = new MachineResourceChanges();
        tracker.synchronize(Map.of(A, SECOND), Set.of(), retry);
        assertChanges(retry, List.of(FIRST.worldPos(), SECOND.worldPos()),
            List.of(FIRST.worldPos(), SECOND.worldPos()));
        assertEquals(Optional.of(SECOND), tracker.getExposedPoint(A));
    }

    // RPEXPOSE-04
    @Test
    void shouldKeepPreviousSnapshotWhenAddingChangedPointFailsAndAllowRetry() {
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of(A, B));
        tracker.synchronize(Map.of(A, FIRST, B, THIRD), Set.of(), new MachineResourceChanges());
        FailingBlockPos position = new FailingBlockPos(SECOND.worldPos());
        WorldPortPoint nextPoint = new WorldPortPoint(position, NORTH);
        RuntimeException failure = new IllegalStateException("Point capture failed");
        position.setFailure(failure);

        MachineResourceChanges changes = new MachineResourceChanges();
        assertSame(failure, assertThrows(IllegalStateException.class, () ->
            tracker.synchronize(Map.of(A, nextPoint), Set.of(), changes)));

        assertChanges(changes, List.of(FIRST.worldPos()), List.of(FIRST.worldPos()));
        assertEquals(Optional.of(FIRST), tracker.getExposedPoint(A));
        assertEquals(Optional.of(THIRD), tracker.getExposedPoint(B));

        position.setFailure(null);
        MachineResourceChanges retry = new MachineResourceChanges();
        tracker.synchronize(Map.of(A, nextPoint), Set.of(), retry);

        assertChanges(retry, List.of(FIRST.worldPos(), SECOND.worldPos(), THIRD.worldPos()),
            List.of(FIRST.worldPos(), SECOND.worldPos(), THIRD.worldPos()));
        assertEquals(Optional.of(nextPoint), tracker.getExposedPoint(A));
        assertTrue(tracker.getExposedPoint(B).isEmpty());
    }

    // RPEXPOSE-05
    @Test
    void shouldClosePreviousSnapshotInOrderDeduplicatePositionsAndAllowReuse() {
        PortExposureTracker<TestPortId> tracker = new PortExposureTracker<>(List.of(B, A, C, D));
        Map<TestPortId, WorldPortPoint> snapshot =
            Map.of(A, FIRST, B, SECOND, C, new WorldPortPoint(FIRST.worldPos(), EAST));

        tracker.synchronize(snapshot, Set.of(), new MachineResourceChanges());

        MachineResourceChanges changes = new MachineResourceChanges();
        changes.addCapabilityChange(FOURTH.worldPos());
        changes.addNeighborChange(FIFTH.worldPos());
        tracker.close(changes);

        assertChanges(changes, List.of(FOURTH.worldPos(), SECOND.worldPos(), FIRST.worldPos()),
            List.of(FIFTH.worldPos(), SECOND.worldPos(), FIRST.worldPos()));
        for (TestPortId id : List.of(A, B, C, D)) {
            assertTrue(tracker.getExposedPoint(id).isEmpty());
        }

        MachineResourceChanges repeated = new MachineResourceChanges();
        tracker.close(repeated);
        assertTrue(repeated.isEmpty());

        MachineResourceChanges reopened = new MachineResourceChanges();
        tracker.synchronize(snapshot, Set.of(), reopened);
        assertChanges(reopened, List.of(SECOND.worldPos(), FIRST.worldPos()),
            List.of(SECOND.worldPos(), FIRST.worldPos()));
    }

    // RPEXPOSE-05
    @Test
    void shouldContinueCloseAfterFailuresPreservePrimaryAndClearSnapshot() {
        for (Throwable primary : List.of(
            new IllegalStateException("First runtime failure"),
            new AssertionError("First error")
        )) {
            Throwable secondary = primary instanceof RuntimeException
                ? new AssertionError("Later error")
                : new IllegalStateException("Later runtime failure");

            FailingBlockPos first = new FailingBlockPos(FIRST.worldPos());
            FailingBlockPos second = new FailingBlockPos(SECOND.worldPos());
            FailingBlockPos third = new FailingBlockPos(THIRD.worldPos());
            PortExposureTracker<TestPortId> tracker =
                new PortExposureTracker<>(List.of(A, B, C, D, E));

            tracker.synchronize(
                Map.of(
                    A, new WorldPortPoint(first, NORTH),
                    B, new WorldPortPoint(second, NORTH),
                    C, new WorldPortPoint(third, NORTH),
                    D, FOURTH,
                    E, FIFTH
                ),
                Set.of(),
                new MachineResourceChanges()
            );

            first.setFailure(primary);
            second.setFailure(primary);
            third.setFailure(secondary);
            MachineResourceChanges changes = new MachineResourceChanges();

            assertSame(primary, assertThrows(primary.getClass(), () -> tracker.close(changes)));
            assertArrayEquals(new Throwable[]{secondary}, primary.getSuppressed());
            assertChanges(changes, List.of(FOURTH.worldPos(), FIFTH.worldPos()),
                List.of(FOURTH.worldPos(), FIFTH.worldPos()));

            for (TestPortId id : List.of(A, B, C, D, E)) {
                assertTrue(tracker.getExposedPoint(id).isEmpty());
            }
            MachineResourceChanges repeated = new MachineResourceChanges();
            tracker.close(repeated);
            assertTrue(repeated.isEmpty());
        }
    }

    private static WorldPortPoint point(int x, Direction face) {
        return new WorldPortPoint(new BlockPos(x, 64, 20), face);
    }

    private static void assertChanges(
        MachineResourceChanges changes,
        List<BlockPos> capability,
        List<BlockPos> neighbor
    )
    {
        assertAll(
            () -> assertIterableEquals(capability, changes.getCapabilityChanges()),
            () -> assertIterableEquals(neighbor, changes.getNeighborChanges())
        );
    }

    private record TestPortId(@NonNull String value) implements PortId<TestMode> {}

    private enum TestMode implements PortMode {
        DISABLED;

        @Override
        public boolean allowsInsert() {
            return false;
        }

        @Override
        public boolean allowsExtract() {
            return false;
        }
    }
}
