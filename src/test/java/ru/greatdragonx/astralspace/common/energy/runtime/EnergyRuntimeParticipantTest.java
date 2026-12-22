package ru.greatdragonx.astralspace.common.energy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.component.EnergyComponent;
import ru.greatdragonx.astralspace.common.energy.port.*;
import ru.greatdragonx.astralspace.common.machine.FailingBlockPos;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.*;
import java.util.stream.Stream;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationNbtTestSupport.*;

class EnergyRuntimeParticipantTest {
    private static final long CAPACITY = 10_000L;
    private static final EnergyPortId BACK = new EnergyPortId("test.back");
    private static final EnergyPortId TOP = new EnergyPortId("test.top");
    private static final EnergyPortId UNKNOWN = new EnergyPortId("test.unknown");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final BlockPos BACK_POS = new BlockPos(100, 64, 201);
    private static final BlockPos ROTATED_BACK_POS = new BlockPos(99, 64, 200);
    private static final Set<EnergyPortMode> ALL_MODES = Set.of(INPUT, OUTPUT, DISABLED);
    private static final PortTopology<EnergyPortId> TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(BACK, new BlockPos(0, 0, 1), SOUTH),
        new PortPoint<>(TOP, BlockPos.ZERO, UP)
    ));
    private static final PortRules<EnergyPortId, EnergyPortMode> RULES = new PortRules<>(
        CONFIGURABLE, List.of(
        new PortRule<>(BACK, OUTPUT, ALL_MODES),
        new PortRule<>(TOP, INPUT, Set.of(INPUT, DISABLED))
    )
    );

    @Test
    void shouldConstructWithoutAccessingContextOrInvokingCallbacks() {
        Fixture f = new Fixture();
        assertSame(RULES, f.participant.getPortRules());
        assertSame(TOPOLOGY, f.participant.getPortTopology());
        assertSame(f.participant.getEnergyComponent(), f.participant.getEnergyComponent());
        assertSame(f.participant.getPortPolicy(), f.participant.getPortPolicy());
        assertEquals(CAPACITY, f.participant.getEnergyComponent().getCapacity());
        assertEquals(0L, f.participant.getEnergyComponent().getStoredEnergy());
        assertEquals(0, f.contextReads);
        assertTrue(f.events.isEmpty());
        assertFalse(f.participant.isRuntimeReady());
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));
    }

    @Test
    void shouldRejectInvalidCapacityAndMismatchedPortIds() {
        Fixture f = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> f.create(0L, RULES, TOPOLOGY));
        assertThrows(IllegalArgumentException.class, () -> f.create(-1L, RULES, TOPOLOGY));
        assertThrows(
            IllegalArgumentException.class,
            () -> f.create(CAPACITY, RULES, new PortTopology<>(List.of()))
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> f.create(
                CAPACITY,
                new PortRules<EnergyPortId, EnergyPortMode>(FIXED, List.of()),
                TOPOLOGY
            )
        );
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRejectConfigurablePortWithoutDisabledMode() {
        PortRules<EnergyPortId, EnergyPortMode> rules = new PortRules<>(
            CONFIGURABLE, List.of(
            new PortRule<>(BACK, INPUT, Set.of(INPUT, OUTPUT)),
            new PortRule<>(TOP, INPUT, Set.of(INPUT, DISABLED))
        )
        );
        assertThrows(IllegalArgumentException.class, () -> new Fixture(rules, TOPOLOGY));
    }

    @Test
    void shouldRejectNullConstructorDependencies() {
        Fixture f = new Fixture();
        assertAll(
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    null, CAPACITY, RULES, TOPOLOGY, () -> true, p -> true, (id, p) -> true, () -> {
                }, id -> {
                }, () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> f.create(CAPACITY, null, TOPOLOGY)
            ),
            () -> assertThrows(NullPointerException.class, () -> f.create(CAPACITY, RULES, null)),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context, CAPACITY, RULES, TOPOLOGY, null, p -> true, (id, p) -> true, () -> {
                }, id -> {
                }, () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context, CAPACITY, RULES, TOPOLOGY, () -> true, null, (id, p) -> true, () -> {
                }, id -> {
                }, () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context, CAPACITY, RULES, TOPOLOGY, () -> true, p -> true, null, () -> {
                }, id -> {
                }, () -> {
                }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context,
                    CAPACITY,
                    RULES,
                    TOPOLOGY,
                    () -> true,
                    p -> true,
                    (id, p) -> true,
                    null,
                    id -> {
                    },
                    () -> {
                    }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context,
                    CAPACITY,
                    RULES,
                    TOPOLOGY,
                    () -> true,
                    p -> true,
                    (id, p) -> true,
                    () -> {
                    },
                    null,
                    () -> {
                    }
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new EnergyRuntimeParticipant(
                    f.context,
                    CAPACITY,
                    RULES,
                    TOPOLOGY,
                    () -> true,
                    p -> true,
                    (id, p) -> true,
                    () -> {
                    },
                    id -> {
                    },
                    null
                )
            )
        );
        assertEquals(0, f.contextReads);
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRequireExactlyOneSuccessfulBindForDeclaredPorts() {
        Fixture f = new Fixture();
        f.serverContext = false;
        assertThrows(IllegalStateException.class, f.participant::validateRuntimeDependencies);
        assertThrows(NullPointerException.class, () -> f.participant.bindPortOperations(null));
        assertThrows(IllegalStateException.class, f.participant::validateRuntimeDependencies);

        f.bind();

        assertDoesNotThrow(f.participant::validateRuntimeDependencies);
        assertThrows(
            IllegalStateException.class,
            () -> f.participant.bindPortOperations(f.operations)
        );
        assertThrows(
            IllegalStateException.class,
            () -> f.participant.bindPortOperations(new ComponentOperations(f.participant.getEnergyComponent()))
        );
        assertFalse(f.participant.isRuntimeReady());
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        assertTrue(f.events.isEmpty());
        assertTrue(f.operations.calls.isEmpty());
    }

    @Test
    void shouldOpenAndCloseEmptyFixedContourWithoutBinding() {
        Fixture f = new Fixture(
            new PortRules<EnergyPortId, EnergyPortMode>(FIXED, List.of()),
            new PortTopology<>(List.of())
        );
        assertDoesNotThrow(f.participant::validateRuntimeDependencies);
        assertThrows(IllegalStateException.class, f::bind);
        f.open();
        assertTrue(f.participant.isRuntimeReady());
        assertNull(f.participant.getHandlerForSide(UP));
        assertTrue(f.lifecyclePositions.isEmpty());
        assertEquals(List.of(List.of()), f.transferSnapshots);
        f.close();
        assertFalse(f.participant.isRuntimeReady());
        assertEquals(List.of(List.of(), List.of()), f.transferSnapshots);
        assertFalse(f.save().contains("energy_ports"));
    }

    @Test
    void shouldSupportFixedInputAndOutputWithoutConfigurationChanges() {
        Fixture f = new Fixture(
            new PortRules<>(
                FIXED, List.of(
                new PortRule<>(BACK, OUTPUT, Set.of(OUTPUT)),
                new PortRule<>(TOP, INPUT, Set.of(INPUT))
            )
            ), TOPOLOGY
        );
        f.bind();
        f.open();
        assertNotNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
        assertFalse(f.participant.changePortMode(BACK, DISABLED));
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertFalse(f.save().contains("energy_ports"));

        CompoundTag ports = new CompoundTag();
        ports.putString(BACK.value(), "DISABLED");
        ports.putString(TOP.value(), "OUTPUT");
        CompoundTag root = new CompoundTag();
        root.put("energy_ports", versionedModes(ports));
        f.close();
        f.clearEvents();
        f.load(root);
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertTrue(f.events.isEmpty());

        root.put("energy_ports", versionedModes(2, ports));
        f.load(root);
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldPrepareInternalPortsBeforeOpeningExternalRuntime() {
        Fixture f = new Fixture();
        f.bind();
        f.participant.validateRuntimeDependencies();
        f.prepare();

        assertEquals(List.of(List.of(BACK)), f.transferSnapshots);
        assertEquals(List.of(BACK_POS, ORIGIN), f.lifecyclePositions);
        assertFalse(f.participant.isRuntimeReady());
        assertTrue(f.participant.getPortPolicy().allowsExtract(BACK));
        assertTrue(f.participant.getPortPolicy().allowsInsert(TOP));
        assertNull(f.handler(BACK));
        assertFalse(f.participant.changePortMode(BACK, DISABLED));
        assertTrue(f.invalidations.isEmpty());

        f.runtimeOpen = true;
        assertTrue(f.participant.isRuntimeReady());
        assertNotNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
    }

    @Test
    void shouldRequireServerContextAndOpenOwnerRuntimeForExternalAccess() {
        Fixture f = opened();
        EnergyHandler handler = f.handler(BACK);
        f.participant.getEnergyComponent().restoreStoredEnergy(600L);

        f.serverContext = false;
        assertFalse(f.participant.isRuntimeReady());
        assertNull(f.handler(BACK));
        assertInvalid(handler);

        f.serverContext = true;
        f.runtimeOpen = false;
        assertFalse(f.participant.isRuntimeReady());
        assertTrue(f.participant.getPortPolicy().allowsExtract(BACK));
        assertNull(f.handler(BACK));
        assertInvalid(handler);

        f.runtimeOpen = true;
        assertSame(handler, f.handler(BACK));
        assertEquals(600L, handler.getAmountAsLong());
    }

    @Test
    void shouldResolveWorldPointsAndRejectUnsupportedCapabilityQueries() {
        Fixture f = opened();
        assertEquals(
            Optional.of(new WorldPortPoint(BACK_POS, SOUTH)),
            f.participant.resolvePort(BACK)
        );
        assertEquals(Optional.empty(), f.participant.resolvePort(UNKNOWN));
        assertSame(f.handler(TOP), f.participant.getHandlerForSide(UP));
        assertNull(f.participant.getHandlerForSide(SOUTH));
        assertNull(f.participant.getHandlerAt(BACK_POS, NORTH));
        assertNull(f.participant.getHandlerAt(BACK_POS, null));
        assertNull(f.participant.getHandlerForSide(null));
        assertThrows(NullPointerException.class, () -> f.participant.getHandlerAt(null, UP));
        assertThrows(NullPointerException.class, () -> f.participant.resolvePort(null));
    }

    @Test
    void shouldUseSharedBufferAndLiveInputOutputPolicy() {
        Fixture f = opened();
        EnergyHandler input = f.handler(TOP);
        EnergyHandler output = f.handler(BACK);
        f.clearEvents();

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(600, input.insert(600, tx));
            assertEquals(0, input.extract(100, tx));
            assertEquals(0, output.insert(100, tx));
            assertEquals(200, output.extract(200, tx));
            assertEquals(400L, input.getAmountAsLong());
            assertEquals(400L, output.getAmountAsLong());
            assertTrue(f.events.isEmpty());
            tx.commit();
        }

        assertEquals(List.of("dirty", "energy"), f.events);
        assertEquals(List.of(TOP, BACK), f.operations.calls);
        assertEquals(400L, f.participant.getEnergyComponent().getStoredEnergy());
        assertEquals(CAPACITY, input.getCapacityAsLong());
        assertEquals(CAPACITY, output.getCapacityAsLong());
    }

    @Test
    void shouldKeepEndpointIdentityAcrossInputOutputChanges() {
        Fixture f = opened();
        EnergyHandler handler = f.handler(BACK);
        f.participant.getEnergyComponent().restoreStoredEnergy(500L);
        f.clearEvents();

        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertSame(handler, f.handler(BACK));
        assertEquals(
            List.of("dirty", "sync", "neighbors", "configuration:" + BACK.value()),
            f.events
        );
        assertTrue(f.invalidations.isEmpty());
        assertEquals(List.of(List.of(BACK_POS)), f.neighborChanges);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(100, handler.insert(100, tx));
            assertEquals(0, handler.extract(100, tx));
        }

        f.clearEvents();
        assertTrue(f.participant.changePortMode(BACK, OUTPUT));
        assertSame(handler, f.handler(BACK));
        assertEquals(
            List.of("dirty", "sync", "neighbors", "configuration:" + BACK.value()),
            f.events
        );
        assertTrue(f.invalidations.isEmpty());
        assertEquals(List.of(List.of(BACK_POS)), f.neighborChanges);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, handler.insert(100, tx));
            assertEquals(100, handler.extract(100, tx));
        }
    }

    @Test
    void shouldInvalidateExposureWithoutRevokingDisabledEndpoint() {
        Fixture f = opened();
        EnergyHandler handler = f.handler(BACK);
        f.participant.getEnergyComponent().restoreStoredEnergy(500L);
        f.clearEvents();

        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        assertNull(f.handler(BACK));
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(
            List.of(
                "dirty",
                "sync",
                "invalidate",
                "neighbors",
                "configuration:" + BACK.value()
            ),
            f.events
        );
        assertEquals(500L, handler.getAmountAsLong());
        assertEquals(CAPACITY, handler.getCapacityAsLong());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, handler.insert(100, tx));
            assertEquals(0, handler.extract(100, tx));
        }

        f.clearEvents();
        assertTrue(f.participant.changePortMode(BACK, OUTPUT));
        assertSame(handler, f.handler(BACK));
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertTrue(f.participant.getPortPolicy().allowsExtract(BACK));
    }

    @Test
    void shouldInvalidatePreviouslyUnqueriedPortWhenItBecomesEnabled() {
        Fixture f = new Fixture();
        CompoundTag root = new CompoundTag();
        CompoundTag ports = new CompoundTag();
        ports.putString(BACK.value(), "DISABLED");
        root.put("energy_ports", versionedModes(ports));
        f.load(root);
        f.bind();
        f.open();
        assertNull(f.handler(BACK));
        f.clearEvents();

        assertTrue(f.participant.changePortMode(BACK, OUTPUT));
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertNotNull(f.handler(BACK));
    }

    @Test
    void shouldIgnoreNoOpForbiddenAndUnknownModeChanges() {
        Fixture f = opened();
        f.clearEvents();
        assertFalse(f.participant.changePortMode(BACK, OUTPUT));
        assertFalse(f.participant.changePortMode(TOP, OUTPUT));
        assertFalse(f.participant.changePortMode(UNKNOWN, INPUT));
        assertThrows(NullPointerException.class, () -> f.participant.getPortMode(null));
        assertThrows(NullPointerException.class, () -> f.participant.changePortMode(null, INPUT));
        assertThrows(NullPointerException.class, () -> f.participant.changePortMode(BACK, null));
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());
        assertTrue(f.transferSnapshots.isEmpty());
    }

    @Test
    void shouldRecoverTemporaryPhysicalUnavailabilityWithoutReplacingEndpoint() {
        Fixture f = opened();
        EnergyHandler handler = f.handler(BACK);
        f.participant.getEnergyComponent().restoreStoredEnergy(500L);
        f.clearEvents();

        f.unavailable.add(BACK);
        f.participant.onPortAvailabilityChanged();
        assertNull(f.handler(BACK));
        assertEquals(500L, handler.getAmountAsLong());
        assertEquals(CAPACITY, handler.getCapacityAsLong());
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(List.of("sync", "invalidate", "neighbors"), f.events);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, handler.extract(100, tx));
        }

        f.clearEvents();
        f.unavailable.clear();
        f.participant.onPortAvailabilityChanged();
        assertSame(handler, f.handler(BACK));
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    @Test
    void shouldReconcileStructureReadinessForAllPortsInDeclarationOrder() {
        Fixture f = opened();
        EnergyHandler back = f.handler(BACK);
        EnergyHandler top = f.handler(TOP);
        f.clearEvents();
        f.structureReady = false;
        f.participant.onPortAvailabilityChanged();

        assertNull(f.handler(BACK));
        assertNull(f.handler(TOP));
        assertEquals(List.of(List.of(BACK_POS, ORIGIN)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(List.of(List.of()), f.transferSnapshots);

        f.clearEvents();
        f.structureReady = true;
        f.participant.onPortAvailabilityChanged();
        assertSame(back, f.handler(BACK));
        assertSame(top, f.handler(TOP));
        assertEquals(List.of(List.of(BACK_POS, ORIGIN)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    @Test
    void shouldRequireOwnerAndPhysicalEndpointPresenceForEveryOperation() {
        Fixture f = opened();
        EnergyHandler handler = f.handler(BACK);
        f.participant.getEnergyComponent().restoreStoredEnergy(600L);
        f.clearEvents();

        f.ownerPresent = false;
        assertInvalid(handler);
        f.ownerPresent = true;
        f.absent.add(BACK);
        assertInvalid(handler);
        f.absent.clear();
        assertEquals(600L, handler.getAmountAsLong());
        assertEquals(CAPACITY, handler.getCapacityAsLong());
        assertTrue(f.operations.calls.isEmpty());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRevokeEndpointOnExplicitReplacementAtSamePoint() {
        Fixture f = opened();
        EnergyHandler old = f.handler(BACK);
        EnergyHandler top = f.handler(TOP);
        f.clearEvents();

        f.participant.onPortEndpointChanged(BACK);
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertTrue(f.neighborChanges.isEmpty());
        assertEquals(List.of("sync", "invalidate"), f.events);
        assertInvalid(old);
        assertNotSame(old, f.handler(BACK));
        assertSame(top, f.handler(TOP));
        assertInvalid(old);
    }

    @Test
    void shouldInvalidateReplacementEvenWithoutPreviouslyCreatedBinding() {
        Fixture f = opened();
        f.clearEvents();
        f.participant.onPortEndpointChanged(BACK);
        assertEquals(List.of(List.of(BACK_POS)), f.invalidations);
        assertTrue(f.neighborChanges.isEmpty());
        assertNotNull(f.handler(BACK));
    }

    @Test
    void shouldIgnoreResourceEventsWhenRuntimeClosedOrPortUnknown() {
        Fixture f = new Fixture();
        f.participant.onPortAvailabilityChanged();
        f.participant.onPortEndpointChanged(BACK);
        assertTrue(f.events.isEmpty());
        f.bind();
        f.open();
        f.clearEvents();
        f.participant.onPortEndpointChanged(UNKNOWN);
        assertThrows(NullPointerException.class, () -> f.participant.onPortEndpointChanged(null));
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRevokeMovedBindingAndPreserveUnchangedBindingDuringRotation() {
        Fixture f = opened();
        EnergyHandler oldBack = f.handler(BACK);
        EnergyHandler top = f.handler(TOP);
        f.clearEvents();

        f.rotate(EAST);
        assertEquals(List.of(BACK_POS, ROTATED_BACK_POS), f.lifecyclePositions);
        assertEquals(List.of(List.of(BACK)), f.transferSnapshots);
        assertTrue(f.invalidations.isEmpty());
        assertInvalid(oldBack);
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        EnergyHandler rotatedBack = f.handler(BACK);
        assertNotSame(oldBack, rotatedBack);
        assertSame(top, f.handler(TOP));

        f.clearEvents();
        f.rotate(NORTH);
        assertEquals(List.of(ROTATED_BACK_POS, BACK_POS), f.lifecyclePositions);
        assertInvalid(oldBack);
        assertInvalid(rotatedBack);
        assertNotSame(oldBack, f.handler(BACK));
        assertSame(top, f.handler(TOP));
    }

    @Test
    void shouldRevokeMovedBindingEvenWhenPortDisabled() {
        Fixture f = opened();
        EnergyHandler old = f.handler(BACK);
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        assertEquals(CAPACITY, old.getCapacityAsLong());
        f.clearEvents();
        f.rotate(EAST);
        assertTrue(f.lifecyclePositions.isEmpty());
        f.rotate(NORTH);
        assertInvalid(old);
        assertTrue(f.participant.changePortMode(BACK, OUTPUT));
        assertNotSame(old, f.handler(BACK));
    }

    @Test
    void shouldInvalidateChangedFaceAtSameWorldPositionOnlyOnce() {
        Fixture f = new Fixture(
            new PortRules<>(
                FIXED,
                List.of(new PortRule<>(BACK, OUTPUT, Set.of(OUTPUT)))
            ),
            new PortTopology<>(List.of(new PortPoint<>(BACK, BlockPos.ZERO, SOUTH)))
        );
        f.bind();
        f.open();
        EnergyHandler old = f.handler(BACK);
        f.clearEvents();

        f.rotate(EAST);
        assertEquals(List.of(ORIGIN), f.lifecyclePositions);
        assertInvalid(old);
        assertNotSame(old, f.handler(BACK));
    }

    @Test
    void shouldDeduplicateChangedPositionsAcrossDifferentPorts() {
        Fixture f = new Fixture(
            RULES, new PortTopology<>(List.of(
            new PortPoint<>(BACK, BlockPos.ZERO, SOUTH),
            new PortPoint<>(TOP, BlockPos.ZERO, UP)
        ))
        );
        f.bind();
        f.open();
        assertEquals(List.of(ORIGIN), f.lifecyclePositions);
        f.clearEvents();
        f.structureReady = false;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(List.of(ORIGIN)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    @Test
    void shouldCloseAndReopenWithoutReplacingPersistentEnergyInfrastructure() {
        Fixture f = opened();
        EnergyComponent energy = f.participant.getEnergyComponent();
        PortPolicy<EnergyPortId, EnergyPortMode> policy = f.participant.getPortPolicy();
        EnergyHandler oldBack = f.handler(BACK);
        EnergyHandler oldTop = f.handler(TOP);
        energy.restoreStoredEnergy(600L);
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        f.clearEvents();

        f.close();
        assertFalse(f.participant.isRuntimeReady());
        assertEquals(List.of(BACK_POS, ORIGIN), f.lifecyclePositions);
        assertEquals(List.of(List.of()), f.transferSnapshots);
        assertTrue(f.invalidations.isEmpty());
        assertInvalid(oldBack);
        assertInvalid(oldTop);
        assertSame(energy, f.participant.getEnergyComponent());
        assertSame(policy, f.participant.getPortPolicy());
        assertEquals(600L, energy.getStoredEnergy());
        assertEquals(INPUT, f.participant.getPortMode(BACK));

        f.clearEvents();
        f.open();
        assertNotSame(oldBack, f.handler(BACK));
        assertNotSame(oldTop, f.handler(TOP));
        assertInvalid(oldBack);
        assertInvalid(oldTop);
        assertEquals(600L, f.handler(BACK).getAmountAsLong());
        assertEquals(List.of(BACK_POS, ORIGIN), f.lifecyclePositions);
        assertEquals(List.of(List.of()), f.transferSnapshots);
        assertThrows(IllegalStateException.class, f::bind);
    }

    @Test
    void shouldRevokeDisabledBindingsOnClose() {
        Fixture f = opened();
        EnergyHandler old = f.handler(BACK);
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        f.clearEvents();
        f.close();
        assertEquals(List.of(ORIGIN), f.lifecyclePositions);
        f.open();
        assertTrue(f.participant.changePortMode(BACK, OUTPUT));
        assertInvalid(old);
        assertNotSame(old, f.handler(BACK));
    }

    @Test
    void shouldCleanPartiallyPreparedParticipantAfterOpenFailure() {
        Fixture f = new Fixture();
        f.bind();
        RuntimeException failure = new IllegalStateException("transfer sync failed");
        f.syncFailure = failure;

        assertSame(failure, assertThrows(IllegalStateException.class, () -> f.prepare()));
        assertTrue(f.participant.getPortPolicy().allowsExtract(BACK));
        assertFalse(f.participant.isRuntimeReady());

        f.syncFailure = null;
        f.close();
        assertFalse(f.participant.getPortPolicy().allowsExtract(BACK));
        assertTrue(f.lifecyclePositions.isEmpty());
        assertEquals(List.of(List.of(BACK), List.of()), f.transferSnapshots);
    }

    @Test
    void shouldCollectAllCloseChangesAndRevokeBindingsEvenWhenTransferSyncFails() {
        Fixture f = opened();
        EnergyHandler oldBack = f.handler(BACK);
        EnergyHandler oldTop = f.handler(TOP);
        f.clearEvents();
        RuntimeException failure = new IllegalStateException("transfer sync failed");
        f.syncFailure = failure;
        f.runtimeOpen = false;
        MachineResourceChanges changes = new MachineResourceChanges();

        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> f.participant.close(changes))
        );

        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getNeighborChanges()));
        assertEquals(List.of(List.of()), f.transferSnapshots);
        assertInvalid(oldBack);
        assertInvalid(oldTop);
        assertFalse(f.participant.getPortPolicy().allowsExtract(BACK));
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());

        f.syncFailure = null;
        f.clearEvents();
        f.close();
        assertTrue(f.lifecyclePositions.isEmpty());
        // Direct participant test: the real machine coordinator blocks reopening after failed cleanup.
        f.open();
        assertInvalid(oldBack);
        assertInvalid(oldTop);
        assertNotSame(oldBack, f.handler(BACK));
        assertNotSame(oldTop, f.handler(TOP));
    }

    // RPEXPOSE-05
    @Test
    void shouldRevokeBindingsAndAggregateTransferFailureWhenExposureCloseFails() {
        Fixture f = new Fixture();
        FailingBlockPos origin = new FailingBlockPos(ORIGIN);
        f.origin = origin;
        f.bind();
        f.open();
        EnergyHandler oldBack = f.handler(BACK);
        EnergyHandler oldTop = f.handler(TOP);
        assertNotNull(oldBack);
        assertNotNull(oldTop);

        RuntimeException exposureFailure = new IllegalStateException("Exposure close failed");
        Error transferFailure = new AssertionError("Transfer sync failed");
        origin.setFailure(exposureFailure);
        f.syncFailure = transferFailure;
        f.clearEvents();
        f.runtimeOpen = false;
        MachineResourceChanges changes = new MachineResourceChanges();

        assertSame(exposureFailure,
            assertThrows(IllegalStateException.class, () -> f.participant.close(changes)));
        assertArrayEquals(new Throwable[]{transferFailure}, exposureFailure.getSuppressed());
        assertEquals(List.of(BACK_POS), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS), List.copyOf(changes.getNeighborChanges()));
        assertEquals(List.of(List.of()), f.transferSnapshots);
        assertInvalid(oldBack);
        assertInvalid(oldTop);
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());

        origin.setFailure(null);
        f.syncFailure = null;
        f.clearEvents();
        f.close();
        assertTrue(f.lifecyclePositions.isEmpty());
        // Direct participant test: the real machine coordinator blocks reopening after failed cleanup.
        f.open();
        assertNotNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
        assertNotSame(oldBack, f.handler(BACK));
        assertNotSame(oldTop, f.handler(TOP));
        assertInvalid(oldBack);
        assertInvalid(oldTop);
    }

    @Test
    void shouldPropagateTransferErrorAfterClosingAllBindings() {
        Fixture f = opened();
        EnergyHandler old = f.handler(BACK);
        AssertionError failure = new AssertionError("transfer sync error");
        f.syncFailure = failure;
        f.runtimeOpen = false;
        MachineResourceChanges changes = new MachineResourceChanges();

        assertSame(failure, assertThrows(AssertionError.class, () -> f.participant.close(changes)));

        assertEquals(0, failure.getSuppressed().length);
        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getNeighborChanges()));
        assertInvalid(old);
        assertFalse(f.participant.getPortPolicy().allowsExtract(BACK));
    }

    @Test
    void shouldNotifyEnergyChangesOnlyForCommittedChanges() {
        Fixture f = opened();
        EnergyHandler input = f.handler(TOP);
        f.clearEvents();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, input.insert(200, tx));
        }
        assertEquals(0L, f.participant.getEnergyComponent().getStoredEnergy());
        assertTrue(f.events.isEmpty());

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, input.insert(200, tx));
            assertTrue(f.events.isEmpty());
            tx.commit();
        }
        assertEquals(List.of("dirty", "energy"), f.events);
        assertEquals(200L, f.participant.getEnergyComponent().getStoredEnergy());
    }

    @Test
    void shouldSaveOnlyEnergyAndConfiguredModesAndRestoreSilently() {
        Fixture f = opened();
        f.participant.getEnergyComponent().restoreStoredEnergy(6_000L);
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertTrue(f.participant.changePortMode(TOP, DISABLED));
        assertNotNull(f.handler(BACK));
        f.clearEvents();

        CompoundTag root = f.save();
        assertEquals(2, root.size());
        CompoundTag energy = assertInstanceOf(CompoundTag.class, root.get("energy"));
        assertEquals(1, energy.size());
        assertEquals(
            6_000L,
            assertInstanceOf(LongTag.class, energy.get("stored_energy")).longValue()
        );
        CompoundTag ports = assertVersionedModes(root, "energy_ports");
        assertEquals(2, ports.size());
        assertEquals(StringTag.valueOf("INPUT"), ports.get(BACK.value()));
        assertEquals(StringTag.valueOf("DISABLED"), ports.get(TOP.value()));
        assertTrue(f.events.isEmpty());

        Fixture restored = new Fixture();
        restored.load(root);
        assertEquals(6_000L, restored.participant.getEnergyComponent().getStoredEnergy());
        assertEquals(INPUT, restored.participant.getPortMode(BACK));
        assertEquals(DISABLED, restored.participant.getPortMode(TOP));
        assertFalse(restored.participant.isRuntimeReady());
        assertNull(restored.handler(BACK));
        assertTrue(restored.events.isEmpty());
        assertTrue(restored.invalidations.isEmpty());
        assertTrue(restored.transferSnapshots.isEmpty());

        restored.bind();
        restored.open();
        assertNotNull(restored.handler(BACK));
        assertNull(restored.handler(TOP));
        assertEquals(List.of(BACK_POS), restored.lifecyclePositions);
    }

    @Test
    void shouldRestoreStrictLongEnergyWithClampingAndZeroFallback() {
        Fixture f = new Fixture();
        for (long value : new long[]{-1L, 123L, CAPACITY + 1L, Long.MAX_VALUE}) {
            CompoundTag root = new CompoundTag();
            CompoundTag energy = new CompoundTag();
            energy.putLong("stored_energy", value);
            root.put("energy", energy);
            f.load(root);
            assertEquals(
                Math.max(0L, Math.min(value, CAPACITY)),
                f.participant.getEnergyComponent().getStoredEnergy()
            );
        }

        CompoundTag root = new CompoundTag();
        CompoundTag energy = new CompoundTag();
        energy.putInt("stored_energy", 123);
        root.put("energy", energy);
        f.load(root);
        assertEquals(0L, f.participant.getEnergyComponent().getStoredEnergy());

        f.participant.getEnergyComponent().restoreStoredEnergy(600L);
        root.putString("energy", "invalid");
        f.load(root);
        assertEquals(0L, f.participant.getEnergyComponent().getStoredEnergy());

        f.participant.getEnergyComponent().restoreStoredEnergy(600L);
        f.load(new CompoundTag());
        assertEquals(0L, f.participant.getEnergyComponent().getStoredEnergy());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRestoreModesFromFreshDefaultsOnEveryLoad() {
        Fixture f = new Fixture();
        CompoundTag root = new CompoundTag();
        CompoundTag ports = new CompoundTag();
        ports.putString(BACK.value(), "INPUT");
        ports.putString(TOP.value(), "DISABLED");
        ports.putString(UNKNOWN.value(), "OUTPUT");
        root.put("energy_ports", versionedModes(ports));
        f.load(root);
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));

        CompoundTag partial = new CompoundTag();
        partial.putString(TOP.value(), "DISABLED");
        root.put("energy_ports", versionedModes(partial));
        f.load(root);
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));

        f.load(new CompoundTag());
        assertEquals(OUTPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldDisablePortsForInvalidStoredModeNamesTypesAndForbiddenModes() {
        Fixture f = new Fixture();
        for (var invalid : List.of(
            StringTag.valueOf("output"),
            StringTag.valueOf(" OUTPUT"),
            StringTag.valueOf("UNKNOWN"),
            IntTag.valueOf(2)
        )) {
            CompoundTag root = new CompoundTag();
            CompoundTag ports = new CompoundTag();
            ports.put(BACK.value(), invalid);
            ports.putString(TOP.value(), "OUTPUT");
            root.put("energy_ports", versionedModes(ports));

            f.load(root);
            assertEquals(DISABLED, f.participant.getPortMode(BACK));
            assertEquals(DISABLED, f.participant.getPortMode(TOP));
        }
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldDisableAllConfigurablePortsWhenSectionHasWrongType() {
        Fixture f = new Fixture();
        CompoundTag root = new CompoundTag();
        root.putString("energy_ports", "invalid");

        f.load(root);
        assertEquals(DISABLED, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        assertFalse(f.participant.isRuntimeReady());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRejectUnsupportedPortVersionWithoutRestoringModes() {
        Fixture f = new Fixture();
        CompoundTag ports = new CompoundTag();
        ports.putString(BACK.value(), "INPUT");
        ports.putString(TOP.value(), "DISABLED");
        CompoundTag root = new CompoundTag();
        root.put("energy_ports", versionedModes(ports));
        f.load(root);
        root.put("energy_ports", versionedModes(2, new CompoundTag()));

        assertThrows(IllegalStateException.class, () -> f.load(root));
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        assertTrue(f.events.isEmpty());
    }

    private static Fixture opened() {
        Fixture f = new Fixture();
        f.bind();
        f.open();
        return f;
    }

    private static void assertInvalid(EnergyHandler handler) {
        assertNotNull(handler);
        assertEquals(0L, handler.getAmountAsLong());
        assertEquals(0L, handler.getCapacityAsLong());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, handler.insert(10, tx));
            assertEquals(0, handler.extract(10, tx));
        }
    }

    private static final class Fixture {
        final EnergyRuntimeParticipant participant;
        final ComponentOperations operations;
        final List<String> events = new ArrayList<>();
        final List<BlockPos> lifecyclePositions = new ArrayList<>();
        final List<List<BlockPos>> invalidations = new ArrayList<>();
        final List<List<BlockPos>> neighborChanges = new ArrayList<>();
        final List<List<EnergyPortId>> transferSnapshots = new ArrayList<>();
        final Set<EnergyPortId> unavailable = new HashSet<>();
        final Set<EnergyPortId> absent = new HashSet<>();
        boolean serverContext = true;
        boolean runtimeOpen;
        boolean ownerPresent = true;
        boolean structureReady = true;
        BlockPos origin = ORIGIN;
        Direction facing = NORTH;
        int contextReads;
        Throwable syncFailure;

        final MachineRuntimeContext context = new MachineRuntimeContext(
            () -> {
                contextReads++;
                return serverContext;
            }, () -> {
            contextReads++;
            return runtimeOpen;
        }, () -> {
            contextReads++;
            return ownerPresent;
        }, () -> {
            contextReads++;
            return origin;
        }, () -> {
            contextReads++;
            return facing;
        }, () -> events.add("dirty"), changes -> {
            assertFalse(changes.isEmpty());
            if (!changes.getCapabilityChanges().isEmpty()) {
                invalidations.add(List.copyOf(changes.getCapabilityChanges()));
                events.add("invalidate");
            }
            if (!changes.getNeighborChanges().isEmpty()) {
                neighborChanges.add(List.copyOf(changes.getNeighborChanges()));
                events.add("neighbors");
            }
        }
        );

        Fixture() {
            this(RULES, TOPOLOGY);
        }

        Fixture(PortRules<EnergyPortId, EnergyPortMode> rules, PortTopology<EnergyPortId> topology) {
            participant = create(CAPACITY, rules, topology);
            operations = new ComponentOperations(participant.getEnergyComponent());
        }

        EnergyRuntimeParticipant create(
            long capacity,
            PortRules<EnergyPortId, EnergyPortMode> rules,
            PortTopology<EnergyPortId> topology
        )
        {
            return new EnergyRuntimeParticipant(
                context,
                capacity,
                rules,
                topology,
                () -> {
                    contextReads++;
                    return structureReady;
                },
                point -> {
                    contextReads++;
                    return !unavailable.contains(point.portId());
                },
                (id, point) -> {
                    contextReads++;
                    return !absent.contains(id);
                },
                () -> events.add("energy"),
                id -> events.add("configuration:" + id.value()),
                this::sync
            );
        }

        void sync() {
            events.add("sync");
            transferSnapshots.add(participant.getPortRules()
                .portIds()
                .stream()
                .filter(participant.getPortPolicy()::allowsExtract)
                .toList());
            if (syncFailure instanceof RuntimeException exception) {
                throw exception;
            }
            if (syncFailure instanceof Error error) {
                throw error;
            }
        }

        void bind() {
            participant.bindPortOperations(operations);
        }

        void open() {
            participant.validateRuntimeDependencies();
            runtimeOpen = false;
            prepare();
            runtimeOpen = true;
        }

        void prepare() {
            MachineResourceChanges changes = new MachineResourceChanges();
            participant.open(changes);
            recordLifecycleChanges(changes);
        }

        void close() {
            runtimeOpen = false;
            MachineResourceChanges changes = new MachineResourceChanges();
            participant.close(changes);
            recordLifecycleChanges(changes);
        }

        void rotate(Direction newFacing) {
            Direction previousFacing = facing;
            runtimeOpen = false;
            facing = newFacing;
            MachineResourceChanges changes = new MachineResourceChanges();
            participant.onFacingChanged(previousFacing, newFacing, changes);
            recordLifecycleChanges(changes);
            runtimeOpen = true;
        }

        void recordLifecycleChanges(MachineResourceChanges changes) {
            List<BlockPos> positions = List.copyOf(changes.getCapabilityChanges());
            assertEquals(positions, List.copyOf(changes.getNeighborChanges()));
            lifecyclePositions.addAll(positions);
        }

        EnergyHandler handler(EnergyPortId id) {
            WorldPortPoint point = participant.resolvePort(id).orElseThrow();
            return participant.getHandlerAt(point.worldPos(), point.outwardFace());
        }

        void clearEvents() {
            events.clear();
            lifecyclePositions.clear();
            invalidations.clear();
            neighborChanges.clear();
            transferSnapshots.clear();
            operations.calls.clear();
        }

        CompoundTag save() {
            TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
            participant.save(output);
            return output.buildResult();
        }

        void load(CompoundTag root) {
            participant.load(TagValueInput.create(
                ProblemReporter.DISCARDING,
                HolderLookup.Provider.create(Stream.empty()),
                root
            ));
        }
    }

    private static final class ComponentOperations implements EnergyPortOperations {
        private final EnergyComponent energy;
        final List<EnergyPortId> calls = new ArrayList<>();

        ComponentOperations(EnergyComponent energy) {
            this.energy = energy;
        }

        @Override
        public long getStoredEnergy() {
            return energy.getStoredEnergy();
        }

        @Override
        public long getCapacity() {
            return energy.getCapacity();
        }

        @Override
        public int insert(
            @NonNull EnergyPortId portId,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            calls.add(portId);
            return energy.insertEnergy(amount, transaction);
        }

        @Override
        public int extract(
            @NonNull EnergyPortId portId,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            calls.add(portId);
            return energy.extractEnergy(amount, transaction);
        }
    }
}
