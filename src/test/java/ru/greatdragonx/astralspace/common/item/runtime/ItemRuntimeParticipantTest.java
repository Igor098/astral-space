package ru.greatdragonx.astralspace.common.item.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.port.*;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.machine.FailingBlockPos;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;
import ru.greatdragonx.astralspace.common.machine.port.ResourceEndpointHandler;

import java.util.*;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class ItemRuntimeParticipantTest {
    private static final ItemPortId BACK = new ItemPortId("test.back");
    private static final ItemPortId TOP = new ItemPortId("test.top");
    private static final ItemPortId BOTTOM = new ItemPortId("test.bottom");
    private static final ItemPortId UNKNOWN = new ItemPortId("test.unknown");
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId RESULT = new ItemSlotId("result");
    private static final ItemSlotId UNUSED = new ItemSlotId("unused");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final BlockPos BACK_POS = new BlockPos(100, 64, 201);
    private static final BlockPos ROTATED_BACK_POS = new BlockPos(99, 64, 200);
    private static final Set<ItemPortMode> FUEL_MODES = Set.of(INPUT, SERVICE, DISABLED);
    private static final PortRules<ItemPortId, ItemPortMode> RULES = new PortRules<>(
        CONFIGURABLE, List.of(
        new PortRule<>(BACK, INPUT, FUEL_MODES),
        new PortRule<>(TOP, INPUT, Set.of(INPUT, DISABLED)),
        new PortRule<>(BOTTOM, OUTPUT, Set.of(OUTPUT, DISABLED))
    )
    );
    private static final PortTopology<ItemPortId> TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(BACK, new BlockPos(0, 0, 1), SOUTH),
        new PortPoint<>(TOP, BlockPos.ZERO, UP),
        new PortPoint<>(BOTTOM, BlockPos.ZERO, DOWN)
    ));
    private static final Map<ItemPortId, ItemPortRoute> ROUTES = Map.of(
        BACK,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of(FUEL)),
        TOP,
        new ItemPortRoute(List.of(FUEL), List.of(), List.of()),
        BOTTOM,
        new ItemPortRoute(List.of(), List.of(RESULT), List.of())
    );
    private static final Set<BlockPos> ALL_POSITIONS = Set.of(BACK_POS, ORIGIN);

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    // IRP-01, IRP-04, IRP-07
    @Test
    void shouldConstructWithoutAccessingContextOrInvokingDependencies() {
        Fixture f = new Fixture();
        assertSame(f.participant.getStorage(), f.participant.getStorage());
        assertEquals(3, f.participant.getStorage().size());
        assertEquals(OptionalInt.of(1), f.participant.getStorage().findSlotIndex(FUEL));
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertEquals(OUTPUT, f.participant.getPortMode(BOTTOM));
        assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));
        assertEquals(0, f.reads);
        assertEquals(0, f.filterCalls);
        assertTrue(f.events.isEmpty());
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        assertFalse(f.participant.changePortMode(BACK, SERVICE));
        assertEquals(0, f.reads);
    }

    // IRP-01
    @Test
    void shouldRejectEveryNullConstructorDependencyWithoutInvokingCallbacks() {
        Fixture f = new Fixture();
        var definitions = f.definitions();
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemRuntimeParticipant(
                    null,
                    definitions,
                    RULES,
                    TOPOLOGY,
                    ROUTES,
                    f::structureReady,
                    f::available,
                    f::present,
                    f::configured
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> f.create(null, RULES, TOPOLOGY, ROUTES)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> f.create(definitions, null, TOPOLOGY, ROUTES)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> f.create(definitions, RULES, null, ROUTES)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> f.create(definitions, RULES, TOPOLOGY, null)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemRuntimeParticipant(
                    f.context,
                    definitions,
                    RULES,
                    TOPOLOGY,
                    ROUTES,
                    null,
                    f::available,
                    f::present,
                    f::configured
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemRuntimeParticipant(
                    f.context,
                    definitions,
                    RULES,
                    TOPOLOGY,
                    ROUTES,
                    f::structureReady,
                    null,
                    f::present,
                    f::configured
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemRuntimeParticipant(
                    f.context,
                    definitions,
                    RULES,
                    TOPOLOGY,
                    ROUTES,
                    f::structureReady,
                    f::available,
                    null,
                    f::configured
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemRuntimeParticipant(
                    f.context,
                    definitions,
                    RULES,
                    TOPOLOGY,
                    ROUTES,
                    f::structureReady,
                    f::available,
                    f::present,
                    null
                )
            )
        );
        assertEquals(0, f.reads);
        assertEquals(0, f.filterCalls);
        assertTrue(f.events.isEmpty());
    }

    // IRP-01, IRP-02
    @Test
    void shouldRejectMismatchedRuleRouteAndTopologyIds() {
        Fixture f = new Fixture();
        var definitions = f.definitions();
        var missingPoint = new PortTopology<>(TOPOLOGY.points().subList(0, 2));
        var extraPoint = new ArrayList<>(TOPOLOGY.points());
        extraPoint.add(new PortPoint<>(UNKNOWN, BlockPos.ZERO, NORTH));
        var missingRoute = new HashMap<>(ROUTES);
        missingRoute.remove(TOP);
        var extraRoute = new HashMap<>(ROUTES);
        extraRoute.put(UNKNOWN, ROUTES.get(TOP));
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(definitions, RULES, missingPoint, ROUTES)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(definitions, RULES, new PortTopology<>(extraPoint), ROUTES)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(definitions, RULES, TOPOLOGY, missingRoute)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(definitions, RULES, TOPOLOGY, extraRoute)
            )
        );
        assertEquals(0, f.reads);
        assertTrue(f.events.isEmpty());
    }

    // IRP-02
    @Test
    void shouldRequireDisabledModeForEveryConfigurablePort() {
        Fixture f = new Fixture();
        var rules = new PortRules<>(
            CONFIGURABLE, List.of(
            new PortRule<>(BACK, INPUT, Set.of(INPUT, SERVICE)),
            new PortRule<>(TOP, INPUT, Set.of(INPUT, DISABLED)),
            new PortRule<>(BOTTOM, OUTPUT, Set.of(OUTPUT, DISABLED))
        )
        );
        assertThrows(
            IllegalArgumentException.class,
            () -> f.create(f.definitions(), rules, TOPOLOGY, ROUTES)
        );
    }

    // IRP-01, IRP-02
    @Test
    void shouldRejectInvalidStorageDefinitionsAndRoutes() {
        Fixture f = new Fixture();
        var definitions = f.definitions();
        var duplicate = new ArrayList<>(definitions);
        duplicate.add(definitions.getFirst());
        var invalidRoute = new HashMap<>(ROUTES);
        invalidRoute.put(BACK, new ItemPortRoute(List.of(RESULT), List.of(), List.of(RESULT)));
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(List.of(), RULES, TOPOLOGY, ROUTES)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(duplicate, RULES, TOPOLOGY, ROUTES)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> f.create(definitions, RULES, TOPOLOGY, invalidRoute)
            )
        );
        assertEquals(0, f.filterCalls);
        assertEquals(0, f.reads);
    }

    // IRP-01: declaration order of rules and topology is independent.
    @Test
    void shouldUseSharedSlotDefinitionsAndCopyConstructorInputs() {
        Fixture f = new Fixture();
        var definitions = new ArrayList<>(f.definitions());
        var routes = new HashMap<>(ROUTES);
        var points = new ArrayList<>(TOPOLOGY.points());
        Collections.reverse(points);
        f.participant = f.create(definitions, RULES, new PortTopology<>(points), routes);
        definitions.clear();
        routes.clear();
        f.open();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        var bottom = f.handler(BOTTOM);
        assertEquals(1, back.size());
        assertEquals(1, top.size());
        assertEquals(1, bottom.size());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, back.insert(0, coal(), 5, tx));
            assertEquals(5L, top.getAmountAsLong(0));
            assertEquals(5L, f.participant.getStorage().getAmountAsLong(1));
            assertEquals(0L, bottom.getAmountAsLong(0));
            assertEquals(0L, f.participant.getStorage().getAmountAsLong(2));
            tx.commit();
        }
    }

    // IRP-03, IRP-07
    @Test
    void shouldSupportFixedPortsWithoutModeChanges() {
        var rules = new PortRules<>(FIXED, List.of(new PortRule<>(TOP, INPUT, Set.of(INPUT))));
        var topology = new PortTopology<>(List.of(new PortPoint<>(TOP, BlockPos.ZERO, UP)));
        Fixture f = new Fixture(rules, topology, Map.of(TOP, ROUTES.get(TOP)));
        f.open();
        f.clearEvents();
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertNotNull(f.handler(TOP));
        assertFalse(f.participant.changePortMode(TOP, DISABLED));
        assertFalse(f.participant.changePortMode(TOP, INPUT));
        assertTrue(f.events.isEmpty());
    }

    // IRP-03
    @Test
    void shouldSupportEmptyPortSetsWithNonemptyStorage() {
        for (var type : PortRules.ConfigurationType.values()) {
            Fixture f = new Fixture(
                new PortRules<ItemPortId, ItemPortMode>(type, List.of()),
                new PortTopology<>(List.of()),
                Map.of()
            );
            f.open();
            assertTrue(f.lifecyclePositions.isEmpty());
            assertEquals(3, f.participant.getStorage().size());
            assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));
            assertNull(f.participant.getHandlerForSide(UP));
            assertFalse(f.participant.changePortMode(UNKNOWN, INPUT));
            f.participant.onPortAvailabilityChanged();
            f.close();
            assertTrue(f.lifecyclePositions.isEmpty());
            assertTrue(f.events.isEmpty());
        }
    }

    // IRP-05
    @Test
    void shouldKeepParticipantsIndependentWithSharedRulesAndTopology() {
        Fixture a = opened();
        Fixture b = opened();
        assertNotSame(a.participant.getStorage(), b.participant.getStorage());
        assertNotSame(a.handler(BACK), b.handler(BACK));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, a.handler(BACK).insert(0, coal(), 4, tx));
            tx.commit();
        }
        assertTrue(a.participant.changePortMode(BACK, SERVICE));
        assertEquals(INPUT, b.participant.getPortMode(BACK));
        assertEquals(0L, b.handler(BACK).getAmountAsLong(0));
        var bHandler = b.handler(BACK);
        a.close();
        assertSame(bHandler, b.handler(BACK));
        assertEquals(1, bHandler.size());
    }

    // IRP-06, IRP-18, IRP-25: simulated owner gate, not a GameTest.
    @Test
    void shouldPrepareSnapshotBeforeOpeningExternalGate() {
        Fixture f = new Fixture();
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        f.duringAvailabilityCheck = () -> {
            assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
            assertFalse(f.participant.changePortMode(BACK, SERVICE));
        };
        MachineResourceChanges changes = new MachineResourceChanges();
        f.participant.open(changes);
        f.recordLifecycleChanges(changes);
        f.duringAvailabilityCheck = () -> {
        };
        assertEquals(List.of(BACK_POS, ORIGIN), f.lifecyclePositions);
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.events.isEmpty());
        assertTrue(f.physicalReads > 0);
        f.runtimeOpen = true;
        assertNotNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
    }

    // IRP-06
    @Test
    void shouldRejectExternalAccessWithoutServerContextOrPreparedState() {
        Fixture f = new Fixture();
        f.runtimeOpen = true;
        assertNull(f.handler(BACK));
        assertFalse(f.participant.changePortMode(BACK, SERVICE));
        f.serverContext = false;
        f.open();
        assertTrue(f.lifecyclePositions.isEmpty());
        assertEquals(0, f.physicalReads);
        assertNull(f.handler(BACK));
        assertFalse(f.participant.changePortMode(BACK, SERVICE));
        f.close();
        f.serverContext = true;
        f.open();
        assertNotNull(f.handler(BACK));
    }

    // IRP-06, IRP-08
    @Test
    void shouldShortCircuitStructureAndPhysicalAvailabilityDuringPreparation() {
        Fixture f = new Fixture();
        f.structureReady = false;
        f.open();
        assertTrue(f.lifecyclePositions.isEmpty());
        assertEquals(0, f.physicalReads);
        assertNull(f.handler(BACK));
        assertEquals(0, f.physicalReads);
        f.structureReady = true;
        f.unavailable.add(BACK);
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(Set.of(ORIGIN)), f.invalidations);
        assertNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
        assertNotNull(f.handler(BOTTOM));
    }

    // IRP-07
    @Test
    void shouldValidateModeChangeBeforeRuntimeAndRejectUnknownForbiddenOrRepeatedMode() {
        Fixture f = new Fixture();
        assertThrows(NullPointerException.class, () -> f.participant.getPortMode(null));
        assertThrows(NullPointerException.class, () -> f.participant.changePortMode(null, INPUT));
        assertThrows(NullPointerException.class, () -> f.participant.changePortMode(BACK, null));
        assertFalse(f.participant.changePortMode(BACK, SERVICE));
        f.open();
        f.clearEvents();
        assertFalse(f.participant.changePortMode(UNKNOWN, INPUT));
        assertFalse(f.participant.changePortMode(BACK, OUTPUT));
        assertFalse(f.participant.changePortMode(BACK, INPUT));
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());
        f.runtimeOpen = false;
        assertFalse(f.participant.changePortMode(BACK, SERVICE));
        assertEquals(INPUT, f.participant.getPortMode(BACK));
    }

    // IRP-07: availability is not a permission to configure.
    @Test
    void shouldAllowSupportedModeChangesWhilePortIsUnavailable() {
        Fixture f = opened();
        f.unavailable.add(BACK);
        f.participant.onPortAvailabilityChanged();
        f.clearEvents();
        assertTrue(f.participant.changePortMode(BACK, SERVICE));
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertNull(f.handler(BACK));
        assertEquals(List.of("dirty", "configuration:" + BACK.value()), f.events);
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());
    }

    // IRP-08, IRP-09, IRP-10
    @Test
    void shouldProvideOnlyPhysicalHandlersForExactWorldPointsAndReuseBindings() {
        Fixture f = opened();
        f.clearEvents();
        assertThrows(NullPointerException.class, () -> f.participant.getHandlerAt(null, SOUTH));
        assertNull(f.participant.getHandlerForSide(null));
        assertNull(f.participant.getHandlerForSide(SOUTH));
        assertNull(f.participant.getHandlerAt(BACK_POS, NORTH));
        assertNull(f.participant.getHandlerAt(BACK_POS.relative(SOUTH), SOUTH));
        ResourceHandler<ItemResource> back = f.handler(BACK);
        assertInstanceOf(ResourceEndpointHandler.class, back);
        ResourceHandler<ItemResource> top = f.participant.getHandlerForSide(UP);
        assertInstanceOf(ResourceEndpointHandler.class, top);
        assertSame(top, f.handler(TOP));
        assertSame(back, f.handler(BACK));
        assertNotSame(back, top);
        assertNotSame(back, f.participant.getStorage());
        assertEquals(1, back.size());
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
    }

    // IRP-11, IRP-12
    @Test
    void shouldDenyHeldEndpointWhileOwnerOrEndpointIsAbsentAndRestoreSameBinding() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.participant.getStorage().set(1, coal(), 4);
        f.clearEvents();
        f.ownerPresent = false;
        int endpointReads = f.endpointReads;
        assertInvalid(back);
        assertEquals(endpointReads, f.endpointReads);
        f.ownerPresent = true;
        f.absent.add(BACK);
        assertInvalid(back);
        f.absent.clear();
        assertSame(back, f.handler(BACK));
        assertEquals(4L, back.getAmountAsLong(0));
        assertTrue(f.events.isEmpty());
    }

    // IRP-06, IRP-11, IRP-12
    @Test
    void shouldDenyHeldEndpointWhileRuntimeGateOrServerContextIsUnavailable() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.runtimeOpen = false;
        int endpointReads = f.endpointReads;
        assertInvalid(back);
        assertEquals(endpointReads, f.endpointReads);
        f.runtimeOpen = true;
        f.serverContext = false;
        assertInvalid(back);
        assertEquals(endpointReads, f.endpointReads);
        f.serverContext = true;
        assertSame(back, f.handler(BACK));
        assertEquals(1, back.size());
    }

    // IRP-11: stale geometry denies access even before a lifecycle notification.
    @Test
    void shouldCheckCurrentGeometryBeforePhysicalMembership() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.origin = new BlockPos(12, 50, 20);
        int endpointReads = f.endpointReads;
        assertInvalid(back);
        assertEquals(endpointReads, f.endpointReads);
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        var replacement = f.handler(BACK);
        assertNotNull(replacement);
        assertNotSame(back, replacement);
        assertEquals(1, replacement.size());
        f.origin = ORIGIN;
        assertInvalid(back);
        assertInvalid(replacement);
    }

    // IRP-13, IRP-14
    @Test
    void shouldRetainReadsAndIndicesOnDisabledButPhysicallyValidEndpoint() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.participant.getStorage().set(1, namedCoal(), 6);
        f.clearEvents();
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        assertNull(f.handler(BACK));
        assertEquals(1, back.size());
        assertEquals(namedCoal(), back.getResource(0));
        assertEquals(6L, back.getAmountAsLong(0));
        assertEquals(8L, back.getCapacityAsLong(0, namedCoal()));
        assertTrue(back.isValid(0, namedCoal()));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, back.insert(0, namedCoal(), 2, tx));
            assertEquals(0, back.extract(0, namedCoal(), 2, tx));
            tx.commit();
        }
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertSame(back, f.handler(BACK));
        assertEquals(List.of(Set.of(BACK_POS), Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    // IRP-14, IRP-24
    @Test
    void shouldRetainBindingWhenSwitchingBetweenInputAndServiceWithoutInvalidation() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.participant.getStorage().set(1, coal(), 4);
        f.clearEvents();
        assertTrue(f.participant.changePortMode(BACK, SERVICE));
        assertSame(back, f.handler(BACK));
        assertTrue(f.invalidations.isEmpty());
        assertEquals(List.of(Set.of(BACK_POS)), f.neighborChanges);
        assertEquals(List.of("dirty", "neighbors", "configuration:" + BACK.value()), f.events);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, back.insert(0, coal(), 1, tx));
            assertEquals(2, back.extract(0, coal(), 2, tx));
            tx.commit();
        }
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertSame(back, f.handler(BACK));
        assertTrue(f.invalidations.isEmpty());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, back.extract(0, coal(), 1, tx));
            assertEquals(1, back.insert(0, coal(), 1, tx));
            tx.commit();
        }
        assertEquals(3L, back.getAmountAsLong(0));
        assertEquals(List.of(Set.of(BACK_POS), Set.of(BACK_POS)), f.neighborChanges);
    }

    // IRP-15, IRP-25
    @Test
    void shouldReconcileAvailabilityWithoutRevokingBindingsOrChangingConfiguration() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.clearEvents();
        f.unavailable.add(BACK);
        f.participant.onPortAvailabilityChanged();
        assertNull(f.handler(BACK));
        assertEquals(1, back.size());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, back.insert(0, coal(), 1, tx));
        }
        f.participant.onPortAvailabilityChanged();
        f.unavailable.clear();
        f.participant.onPortAvailabilityChanged();
        assertSame(back, f.handler(BACK));
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(List.of(Set.of(BACK_POS), Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(List.of("invalidate", "neighbors", "invalidate", "neighbors"), f.events);
    }

    // IRP-15, IRP-25
    @Test
    void shouldDeduplicateSharedPositionsWhenStructureChangesWithoutHandlerRequests() {
        Fixture f = opened();
        f.clearEvents();
        f.structureReady = false;
        f.participant.onPortAvailabilityChanged();
        f.structureReady = true;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(ALL_POSITIONS, ALL_POSITIONS), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(List.of("invalidate", "neighbors", "invalidate", "neighbors"), f.events);
    }

    // IRP-16
    @Test
    void shouldRevokeEndpointOnExplicitReplacementEvenAtSameWorldPoint() {
        Fixture f = opened();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        f.clearEvents();
        f.participant.onPortEndpointChanged(BACK);
        assertInvalid(back);
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertTrue(f.neighborChanges.isEmpty());
        assertEquals(List.of("invalidate"), f.events);
        var replacement = f.handler(BACK);
        assertNotNull(replacement);
        assertNotSame(back, replacement);
        assertSame(top, f.handler(TOP));
        assertInvalid(back);
    }

    // IRP-16
    @Test
    void shouldRevokeDisabledEndpointWithoutInvalidatingUnexposedPoint() {
        Fixture f = opened();
        var back = f.handler(BACK);
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        f.clearEvents();
        f.participant.onPortEndpointChanged(BACK);
        assertInvalid(back);
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.events.isEmpty());
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertNotSame(back, f.handler(BACK));
        assertInvalid(back);
    }

    // IRP-16, IRP-25: snapshot is independent of endpoint allocation.
    @Test
    void shouldInvalidateExplicitlyReplacedExposedPointWithoutExistingBinding() {
        Fixture f = opened();
        f.clearEvents();
        f.participant.onPortEndpointChanged(BACK);
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertTrue(f.neighborChanges.isEmpty());
        assertNotNull(f.handler(BACK));
    }

    // IRP-15, IRP-16
    @Test
    void shouldIgnoreOrdinaryEventsWithoutReadyRuntimeAndUnknownEndpointIds() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.clearEvents();
        f.participant.onPortEndpointChanged(UNKNOWN);
        f.runtimeOpen = false;
        f.participant.onPortAvailabilityChanged();
        f.participant.onPortEndpointChanged(BACK);
        assertThrows(NullPointerException.class, () -> f.participant.onPortEndpointChanged(null));
        assertTrue(f.events.isEmpty());
        f.runtimeOpen = true;
        assertSame(back, f.handler(BACK));
    }

    // IRP-17, IRP-20, IRP-25
    @Test
    void shouldRevokeMovedBindingsAndPreserveUnchangedVerticalBindingsDuringRotation() {
        Fixture f = opened();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        var bottom = f.handler(BOTTOM);
        var storage = f.participant.getStorage();
        storage.set(1, coal(), 4);
        assertTrue(f.participant.changePortMode(BACK, SERVICE));
        f.clearEvents();
        f.rotate(EAST);
        assertEquals(List.of(BACK_POS, ROTATED_BACK_POS), f.lifecyclePositions);
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.events.isEmpty());
        assertInvalid(back);
        assertNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        assertSame(top, f.handler(TOP));
        assertSame(bottom, f.handler(BOTTOM));
        var rotated = f.participant.getHandlerAt(ROTATED_BACK_POS, WEST);
        assertNotNull(rotated);
        assertNotSame(back, rotated);
        assertEquals(4L, rotated.getAmountAsLong(0));
        assertSame(storage, f.participant.getStorage());
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        f.rotate(NORTH);
        assertInvalid(back);
        assertInvalid(rotated);
        assertNotSame(back, f.handler(BACK));
        assertSame(top, f.handler(TOP));
        assertSame(bottom, f.handler(BOTTOM));
    }

    // IRP-17
    @Test
    void shouldRevokeMovedBindingEvenWhenPortIsDisabledDuringRotation() {
        Fixture f = opened();
        var back = f.handler(BACK);
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        f.clearEvents();
        f.rotate(EAST);
        assertTrue(f.lifecyclePositions.isEmpty());
        assertInvalid(back);
        f.rotate(NORTH);
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertNotSame(back, f.handler(BACK));
        assertInvalid(back);
    }

    // IRP-06, IRP-17
    @Test
    void shouldKeepExternalGateClosedWhileReconcilingRotation() {
        Fixture f = opened();
        var top = f.handler(TOP);
        f.runtimeOpen = false;
        f.facing = EAST;
        int previousReads = f.physicalReads;
        f.duringAvailabilityCheck = () -> {
            assertNull(f.participant.getHandlerAt(ROTATED_BACK_POS, WEST));
            assertInvalid(top);
            assertFalse(f.participant.changePortMode(BACK, SERVICE));
        };
        MachineResourceChanges changes = new MachineResourceChanges();
        f.participant.onFacingChanged(NORTH, EAST, changes);
        assertTrue(f.physicalReads > previousReads);
        assertEquals(List.of(BACK_POS, ROTATED_BACK_POS), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS, ROTATED_BACK_POS), List.copyOf(changes.getNeighborChanges()));
        f.duringAvailabilityCheck = () -> {
        };
        f.runtimeOpen = true;
        assertSame(top, f.handler(TOP));
        assertNotNull(f.handler(BACK));
    }

    // IRP-19, IRP-20, IRP-25
    @Test
    void shouldCloseAndReopenWithoutRestoringOldBindingsOrLosingStorageAndModes() {
        Fixture f = opened();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        var storage = f.participant.getStorage();
        storage.set(1, namedCoal(), 5);
        assertTrue(f.participant.changePortMode(BACK, SERVICE));
        f.clearEvents();
        f.close();
        assertEquals(ALL_POSITIONS, new HashSet<>(f.lifecyclePositions));
        assertInvalid(back);
        assertInvalid(top);
        assertNull(f.handler(BACK));
        assertSame(storage, f.participant.getStorage());
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(5L, storage.getAmountAsLong(1));
        assertTrue(f.invalidations.isEmpty());
        f.clearEvents();
        f.close();
        assertTrue(f.lifecyclePositions.isEmpty());
        f.open();
        assertEquals(List.of(BACK_POS, ORIGIN), f.lifecyclePositions);
        var fresh = f.handler(BACK);
        assertNotSame(back, fresh);
        assertEquals(namedCoal(), fresh.getResource(0));
        assertEquals(5L, fresh.getAmountAsLong(0));
        assertInvalid(back);
        assertInvalid(top);
        assertTrue(f.events.isEmpty());
    }

    // IRP-19, IRP-20
    @Test
    void shouldCollectAllCloseChangesAndRevokeEveryBinding() {
        Fixture f = opened();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        var bottom = f.handler(BOTTOM);
        f.clearEvents();
        f.runtimeOpen = false;
        MachineResourceChanges changes = new MachineResourceChanges();

        f.participant.close(changes);

        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS, ORIGIN), List.copyOf(changes.getNeighborChanges()));
        assertInvalid(back);
        assertInvalid(top);
        assertInvalid(bottom);
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());
        f.close();
        assertTrue(f.lifecyclePositions.isEmpty());
        f.open();
        assertNotSame(back, f.handler(BACK));
        assertNotSame(top, f.handler(TOP));
        assertNotSame(bottom, f.handler(BOTTOM));
        assertInvalid(back);
        assertInvalid(top);
        assertInvalid(bottom);
    }

    // RPEXPOSE-05
    @Test
    void shouldRevokeEveryBindingEvenWhenExposureCloseFails() {
        Fixture f = new Fixture();
        FailingBlockPos origin = new FailingBlockPos(ORIGIN);
        f.origin = origin;
        f.open();
        var back = f.handler(BACK);
        var top = f.handler(TOP);
        var bottom = f.handler(BOTTOM);
        assertNotNull(back);
        assertNotNull(top);
        assertNotNull(bottom);

        RuntimeException failure = new IllegalStateException("Exposure close failed");
        origin.setFailure(failure);
        f.clearEvents();
        f.runtimeOpen = false;
        MachineResourceChanges changes = new MachineResourceChanges();

        assertSame(failure,
            assertThrows(IllegalStateException.class, () -> f.participant.close(changes)));
        assertEquals(0, failure.getSuppressed().length);
        assertEquals(List.of(BACK_POS), List.copyOf(changes.getCapabilityChanges()));
        assertEquals(List.of(BACK_POS), List.copyOf(changes.getNeighborChanges()));
        assertInvalid(back);
        assertInvalid(top);
        assertInvalid(bottom);
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
        assertTrue(f.neighborChanges.isEmpty());

        origin.setFailure(null);
        f.close();
        assertTrue(f.lifecyclePositions.isEmpty());
        // Direct participant test: the real machine coordinator blocks reopening after failed cleanup.
        f.open();
        assertNotNull(f.handler(BACK));
        assertNotNull(f.handler(TOP));
        assertNotNull(f.handler(BOTTOM));
        assertNotSame(back, f.handler(BACK));
        assertNotSame(top, f.handler(TOP));
        assertNotSame(bottom, f.handler(BOTTOM));
        assertInvalid(back);
        assertInvalid(top);
        assertInvalid(bottom);
    }

    // IRP-20
    @Test
    void shouldValidateLifecycleArgumentsBeforeChangingState() {
        Fixture f = new Fixture();
        assertThrows(NullPointerException.class, () -> f.participant.open(null));
        f.runtimeOpen = true;
        assertNull(f.handler(BACK));
        f.open();
        var back = f.handler(BACK);
        assertThrows(NullPointerException.class, () -> f.participant.close(null));
        assertThrows(
            NullPointerException.class,
            () -> f.participant.onFacingChanged(
                null, EAST, new MachineResourceChanges()
            )
        );
        assertThrows(
            NullPointerException.class,
            () -> f.participant.onFacingChanged(
                NORTH, null, new MachineResourceChanges()
            )
        );
        assertThrows(
            NullPointerException.class,
            () -> f.participant.onFacingChanged(NORTH, EAST, null)
        );
        assertSame(back, f.handler(BACK));
    }

    // IRP-23
    @Test
    void shouldMarkDirtyOnlyAfterRootCommitWithoutReconcilingExposure() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.clearEvents();
        int physicalReads = f.physicalReads;
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(4, back.insert(0, namedCoal(), 4, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(2, back.insert(0, namedCoal(), 2, child));
                child.commit();
            }
            assertEquals(6L, back.getAmountAsLong(0));
            assertTrue(f.events.isEmpty());
            root.commit();
        }
        assertEquals(List.of("dirty"), f.events);
        assertTrue(f.invalidations.isEmpty());
        // Two indexed inserts check live availability. Dirty itself does not.
        assertEquals(physicalReads + 2, f.physicalReads);
        assertEquals(6L, f.participant.getStorage().getAmountAsLong(1));
    }

    // IRP-23
    @Test
    void shouldNotMarkDirtyForRolledBackRootWithCommittedChild() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.clearEvents();
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(3, back.insert(0, coal(), 3, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(2, back.insert(0, coal(), 2, child));
                child.commit();
            }
            assertEquals(5L, back.getAmountAsLong(0));
        }
        assertEquals(0L, back.getAmountAsLong(0));
        assertTrue(f.events.isEmpty());
        assertTrue(f.invalidations.isEmpty());
    }

    // IRP-24, IRP-25
    @Test
    void shouldMarkDirtyBeforePublishingAndInvokeAddressedHookAfterSynchronization() {
        Fixture f = opened();
        f.clearEvents();
        f.beforePublish = () -> {
            assertEquals(DISABLED, f.participant.getPortMode(BACK));
            assertEquals(List.of("dirty", "invalidate", "neighbors"), f.events);
        };
        assertTrue(f.participant.changePortMode(BACK, DISABLED));
        assertEquals(List.of("dirty", "invalidate", "neighbors", "configuration:" + BACK.value()), f.events);
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        f.beforePublish = () -> {
        };
        f.clearEvents();
        assertFalse(f.participant.changePortMode(BACK, DISABLED));
        assertTrue(f.events.isEmpty());
        f.participant.onPortAvailabilityChanged();
        assertTrue(f.invalidations.isEmpty());
    }

    // IRP-26
    @Test
    void shouldPreserveOldSnapshotAndWrittenModeWhenComputingNewSnapshotFails() {
        Fixture f = opened();
        var back = f.handler(BACK);
        f.clearEvents();
        var failure = new IllegalStateException("structure failure");
        f.calculationFailure = failure;
        assertSame(
            failure,
            assertThrows(
                IllegalStateException.class,
                () -> f.participant.changePortMode(BACK, DISABLED)
            )
        );
        assertEquals(DISABLED, f.participant.getPortMode(BACK));
        assertEquals(List.of("dirty"), f.events);
        assertTrue(f.invalidations.isEmpty());
        f.calculationFailure = null;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertEquals(List.of("dirty", "invalidate", "neighbors"), f.events);
        assertEquals(1, back.size());
        assertNull(f.handler(BACK));
    }

    // IRP-27
    @Test
    void shouldKeepNewSnapshotAndWrittenModeWhenPublicationFailsWithoutRetry() {
        Fixture f = opened();
        f.clearEvents();
        var failure = new IllegalStateException("publication failure");
        f.publicationFailure = failure;
        assertSame(
            failure,
            assertThrows(
                IllegalStateException.class,
                () -> f.participant.changePortMode(BACK, DISABLED)
            )
        );
        assertEquals(DISABLED, f.participant.getPortMode(BACK));
        assertEquals(List.of("dirty", "invalidate", "neighbors"), f.events);
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        f.publicationFailure = null;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        assertFalse(f.participant.changePortMode(BACK, DISABLED));
        assertEquals(List.of("dirty", "invalidate", "neighbors"), f.events);
        assertTrue(f.participant.changePortMode(BACK, INPUT));
        assertEquals(List.of(Set.of(BACK_POS), Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    // IRP-24, IRP-26: configuration is already stored when markDirty fails.
    @Test
    void shouldPropagateDirtyFailureWithoutPublishingOrCallingOwnerHook() {
        Fixture f = opened();
        f.clearEvents();
        var failure = new IllegalStateException("dirty failure");
        f.dirtyFailure = failure;
        assertSame(
            failure,
            assertThrows(
                IllegalStateException.class,
                () -> f.participant.changePortMode(BACK, DISABLED)
            )
        );
        assertEquals(DISABLED, f.participant.getPortMode(BACK));
        assertEquals(List.of("dirty"), f.events);
        assertTrue(f.invalidations.isEmpty());
        f.dirtyFailure = null;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
    }

    // IRP-24, IRP-27
    @Test
    void shouldPropagateOwnerHookFailureAfterSuccessfulSynchronizationWithoutRollingBackMode() {
        Fixture f = opened();
        f.clearEvents();
        var failure = new IllegalStateException("hook failure");
        f.configurationFailure = failure;
        assertSame(
            failure,
            assertThrows(
                IllegalStateException.class,
                () -> f.participant.changePortMode(BACK, DISABLED)
            )
        );
        assertEquals(DISABLED, f.participant.getPortMode(BACK));
        assertEquals(List.of("dirty", "invalidate", "neighbors", "configuration:" + BACK.value()), f.events);
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
        f.configurationFailure = null;
        f.participant.onPortAvailabilityChanged();
        assertEquals(List.of(Set.of(BACK_POS)), f.invalidations);
        assertEquals(f.invalidations, f.neighborChanges);
    }

    private static ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static ItemResource namedCoal() {
        return coal().with(DataComponents.CUSTOM_NAME, Component.literal("Fuel"));
    }

    private static Fixture opened() {
        Fixture f = new Fixture();
        f.open();
        return f;
    }

    private static void assertInvalid(ResourceHandler<ItemResource> handler) {
        assertNotNull(handler);
        assertEquals(0, handler.size());
        assertEquals(ItemResource.EMPTY, handler.getResource(0));
        assertEquals(0L, handler.getAmountAsLong(0));
        assertEquals(0L, handler.getCapacityAsLong(0, coal()));
        assertFalse(handler.isValid(0, coal()));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, handler.insert(0, coal(), 1, tx));
            assertEquals(0, handler.extract(0, coal(), 1, tx));
        }
    }

    private static final class Fixture {
        ItemRuntimeParticipant participant;
        final List<String> events = new ArrayList<>();
        final List<BlockPos> lifecyclePositions = new ArrayList<>();
        final List<Set<BlockPos>> invalidations = new ArrayList<>();
        final List<Set<BlockPos>> neighborChanges = new ArrayList<>();
        final Set<ItemPortId> unavailable = new HashSet<>();
        final Set<ItemPortId> absent = new HashSet<>();
        boolean serverContext = true;
        boolean runtimeOpen;
        boolean ownerPresent = true;
        boolean structureReady = true;
        BlockPos origin = ORIGIN;
        Direction facing = NORTH;
        int reads;
        int physicalReads;
        int endpointReads;
        int filterCalls;
        RuntimeException calculationFailure;
        RuntimeException publicationFailure;
        RuntimeException dirtyFailure;
        RuntimeException configurationFailure;
        Runnable beforePublish = () -> {
        };
        Runnable duringAvailabilityCheck = () -> {
        };

        final MachineRuntimeContext context = new MachineRuntimeContext(
            () -> {
                reads++;
                return serverContext;
            }, () -> {
            reads++;
            return runtimeOpen;
        }, () -> {
            reads++;
            return ownerPresent;
        }, () -> {
            reads++;
            return origin;
        }, () -> {
            reads++;
            return facing;
        }, () -> {
            events.add("dirty");
            if (dirtyFailure != null) throw dirtyFailure;
        }, changes -> {
            assertFalse(changes.isEmpty());
            if (!changes.getCapabilityChanges().isEmpty()) {
                invalidations.add(Set.copyOf(changes.getCapabilityChanges()));
                events.add("invalidate");
            }
            if (!changes.getNeighborChanges().isEmpty()) {
                neighborChanges.add(Set.copyOf(changes.getNeighborChanges()));
                events.add("neighbors");
            }
            beforePublish.run();
            if (publicationFailure != null) throw publicationFailure;
        }
        );

        Fixture() {
            this(RULES, TOPOLOGY, ROUTES);
        }

        Fixture(
            PortRules<ItemPortId, ItemPortMode> rules,
            PortTopology<ItemPortId> topology,
            Map<ItemPortId, ItemPortRoute> routes
        )
        {
            participant = create(definitions(), rules, topology, routes);
        }

        List<ItemSlotDefinition> definitions() {
            return List.of(
                new ItemSlotDefinition(RESULT, ItemSlotRole.OUTPUT, 16, this::accept),
                new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 8, this::accept),
                new ItemSlotDefinition(UNUSED, ItemSlotRole.INPUT, 32, this::accept)
            );
        }

        boolean accept(ItemResource resource) {
            filterCalls++;
            return true;
        }

        boolean structureReady() {
            reads++;
            if (calculationFailure != null) throw calculationFailure;
            return structureReady;
        }

        boolean available(PortPoint<ItemPortId> point) {
            reads++;
            physicalReads++;
            duringAvailabilityCheck.run();
            return !unavailable.contains(point.portId());
        }

        boolean present(ItemPortId id, WorldPortPoint point) {
            reads++;
            endpointReads++;
            return !absent.contains(id);
        }

        void configured(ItemPortId id) {
            events.add("configuration:" + id.value());
            if (configurationFailure != null) throw configurationFailure;
        }

        ItemRuntimeParticipant create(
            List<ItemSlotDefinition> definitions,
            PortRules<ItemPortId, ItemPortMode> rules,
            PortTopology<ItemPortId> topology,
            Map<ItemPortId, ItemPortRoute> routes
        )
        {
            return new ItemRuntimeParticipant(
                context,
                definitions,
                rules,
                topology,
                routes,
                this::structureReady,
                this::available,
                this::present,
                this::configured
            );
        }

        void open() {
            runtimeOpen = false;
            MachineResourceChanges changes = new MachineResourceChanges();
            participant.open(changes);
            recordLifecycleChanges(changes);
            runtimeOpen = true;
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

        ResourceHandler<ItemResource> handler(ItemPortId id) {
            WorldPortPoint point = TOPOLOGY.resolvePort(id, origin, facing).orElseThrow();
            return participant.getHandlerAt(point.worldPos(), point.outwardFace());
        }

        void clearEvents() {
            events.clear();
            lifecyclePositions.clear();
            invalidations.clear();
            neighborChanges.clear();
        }
    }
}
