package ru.greatdragonx.astralspace.common.machine.lifecycle;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MachineResourceChangesTest {
    @Test
    void shouldBeEmptyInitially() {
        MachineResourceChanges changes = new MachineResourceChanges();

        assertAll(
            () -> assertTrue(changes.isEmpty()),
            () -> assertTrue(changes.getCapabilityChanges().isEmpty()),
            () -> assertTrue(changes.getNeighborChanges().isEmpty())
        );
    }

    @Test
    void shouldRegisterCapabilityChangeOnly() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos pos = new BlockPos(1, 64, 2);

        changes.addCapabilityChange(pos);

        assertAll(
            () -> assertFalse(changes.isEmpty()),
            () -> assertEquals(Set.of(pos), changes.getCapabilityChanges()),
            () -> assertTrue(changes.getNeighborChanges().isEmpty())
        );
    }

    @Test
    void shouldRegisterNeighborChangeOnly() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos pos = new BlockPos(-1, 64, 2);

        changes.addNeighborChange(pos);

        assertAll(
            () -> assertFalse(changes.isEmpty()),
            () -> assertEquals(Set.of(pos), changes.getNeighborChanges()),
            () -> assertTrue(changes.getCapabilityChanges().isEmpty())
        );
    }

    @Test
    void shouldKeepChangeTypesIndependent() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos capabilityOnly = new BlockPos(1, 64, 1);
        BlockPos neighborOnly = new BlockPos(2, 64, 2);
        BlockPos shared = new BlockPos(3, 64, 3);

        changes.addCapabilityChange(capabilityOnly);
        changes.addNeighborChange(neighborOnly);
        changes.addCapabilityChange(shared);
        changes.addNeighborChange(shared);

        assertAll(
            () -> assertEquals(
                Set.of(capabilityOnly, shared),
                changes.getCapabilityChanges()
            ),
            () -> assertEquals(Set.of(neighborOnly, shared), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldDeduplicatePositionsByValue() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos first = new BlockPos(4, 70, -5);
        BlockPos equal = new BlockPos(4, 70, -5);

        changes.addCapabilityChange(first);
        changes.addCapabilityChange(equal);
        changes.addNeighborChange(first);
        changes.addNeighborChange(equal);

        assertAll(
            () -> assertEquals(Set.of(first), changes.getCapabilityChanges()),
            () -> assertEquals(Set.of(first), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldPreserveIndependentInsertionOrderIncludingAfterGrowth() {
        MachineResourceChanges changes = new MachineResourceChanges();
        List<BlockPos> positions = List.of(
            new BlockPos(8, 64, -3),
            new BlockPos(-4, 20, 7),
            new BlockPos(0, -20, 0),
            new BlockPos(17, 100, 19),
            new BlockPos(-32, 63, 2),
            new BlockPos(2, 64, -90),
            new BlockPos(3, 12, 4),
            new BlockPos(9, 80, 5),
            new BlockPos(0, 0, 0)
        );

        positions.forEach(changes::addCapabilityChange);
        positions.reversed().forEach(changes::addNeighborChange);
        changes.addCapabilityChange(positions.get(0));
        changes.addNeighborChange(positions.get(positions.size() - 1));

        assertAll(
            () -> assertIterableEquals(positions, changes.getCapabilityChanges()),
            () -> assertIterableEquals(positions.reversed(), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldCaptureImmutablePositionsFromMutableInput() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 64, 2);
        BlockPos first = new BlockPos(1, 64, 2);
        BlockPos second = new BlockPos(-3, 70, 5);

        changes.addCapabilityChange(mutable);
        changes.addNeighborChange(mutable);
        mutable.set(-3, 70, 5);
        changes.addCapabilityChange(mutable);
        changes.addNeighborChange(mutable);
        mutable.set(99, 99, 99);

        assertAll(
            () -> assertIterableEquals(List.of(first, second), changes.getCapabilityChanges()),
            () -> assertIterableEquals(List.of(first, second), changes.getNeighborChanges()),
            () -> assertTrue(changes.getCapabilityChanges().contains(first)),
            () -> assertTrue(changes.getNeighborChanges().contains(second)),
            () -> assertFalse(changes.getCapabilityChanges().contains(mutable)),
            () -> assertFalse(changes.getNeighborChanges().contains(mutable))
        );
    }

    @Test
    void shouldExposeUnmodifiableSnapshots() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos first = new BlockPos(1, 64, 1);
        BlockPos second = new BlockPos(2, 64, 2);
        changes.addCapabilityChange(first);
        changes.addNeighborChange(first);

        for (Set<BlockPos> snapshot : List.of(
            changes.getCapabilityChanges(),
            changes.getNeighborChanges()
        )) {
            assertAll(
                () -> assertThrows(UnsupportedOperationException.class, () -> snapshot.add(second)),
                () -> assertThrows(
                    UnsupportedOperationException.class,
                    () -> snapshot.remove(first)
                ),
                () -> assertThrows(UnsupportedOperationException.class, snapshot::clear),
                () -> assertThrows(
                    UnsupportedOperationException.class, () -> {
                        var iterator = snapshot.iterator();
                        iterator.next();
                        iterator.remove();
                    }
                ),
                () -> assertEquals(Set.of(first), snapshot)
            );
        }

        assertAll(
            () -> assertEquals(Set.of(first), changes.getCapabilityChanges()),
            () -> assertEquals(Set.of(first), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldKeepPreviouslyObtainedSnapshotsIndependent() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos first = new BlockPos(1, 64, 1);
        BlockPos second = new BlockPos(2, 64, 2);
        Set<BlockPos> emptyCapabilities = changes.getCapabilityChanges();
        Set<BlockPos> emptyNeighbors = changes.getNeighborChanges();

        changes.addCapabilityChange(first);
        changes.addNeighborChange(second);
        Set<BlockPos> oldCapabilities = changes.getCapabilityChanges();
        Set<BlockPos> oldNeighbors = changes.getNeighborChanges();

        changes.addCapabilityChange(second);
        changes.addNeighborChange(first);

        assertAll(
            () -> assertTrue(emptyCapabilities.isEmpty()),
            () -> assertTrue(emptyNeighbors.isEmpty()),
            () -> assertIterableEquals(List.of(first), oldCapabilities),
            () -> assertIterableEquals(List.of(second), oldNeighbors),
            () -> assertIterableEquals(List.of(first, second), changes.getCapabilityChanges()),
            () -> assertIterableEquals(List.of(second, first), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldRejectNullWithoutChangingAccumulatedPositions() {
        MachineResourceChanges changes = new MachineResourceChanges();
        BlockPos first = new BlockPos(1, 64, 1);
        BlockPos second = new BlockPos(2, 64, 2);
        changes.addCapabilityChange(first);
        changes.addNeighborChange(second);

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> changes.addCapabilityChange(null)),
            () -> assertThrows(NullPointerException.class, () -> changes.addNeighborChange(null)),
            () -> assertEquals(Set.of(first), changes.getCapabilityChanges()),
            () -> assertEquals(Set.of(second), changes.getNeighborChanges())
        );
    }

    @Test
    void shouldKeepSeparateAccumulatorsIndependent() {
        MachineResourceChanges first = new MachineResourceChanges();
        MachineResourceChanges second = new MachineResourceChanges();
        BlockPos a = new BlockPos(1, 64, 1);
        BlockPos b = new BlockPos(2, 64, 2);

        first.addCapabilityChange(a);
        first.addNeighborChange(b);
        assertTrue(second.isEmpty());

        second.addCapabilityChange(b);
        second.addNeighborChange(a);

        assertAll(
            () -> assertEquals(Set.of(a), first.getCapabilityChanges()),
            () -> assertEquals(Set.of(b), first.getNeighborChanges()),
            () -> assertEquals(Set.of(b), second.getCapabilityChanges()),
            () -> assertEquals(Set.of(a), second.getNeighborChanges())
        );
    }
}
