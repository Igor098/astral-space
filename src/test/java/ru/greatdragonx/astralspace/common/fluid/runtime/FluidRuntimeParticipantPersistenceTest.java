package ru.greatdragonx.astralspace.common.fluid.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.fluid.port.*;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankRole;
import ru.greatdragonx.astralspace.common.fluid.storage.MachineFluidStorage;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.*;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationNbtTestSupport.*;

class FluidRuntimeParticipantPersistenceTest {
    private static final String STORAGE_KEY = "fluid_storage";
    private static final String PORTS_KEY = "fluid_ports";
    private static final String STACKS_KEY = "stacks";
    private static final FluidPortId BACK = new FluidPortId("test.back");
    private static final FluidPortId TOP = new FluidPortId("test.top");
    private static final FluidPortId BOTTOM = new FluidPortId("test.bottom");
    private static final FluidPortId UNKNOWN = new FluidPortId("test.unknown");
    private static final FluidTankId FUEL = new FluidTankId("fuel");
    private static final FluidTankId UNUSED = new FluidTankId("unused");
    private static final FluidTankId RESULT = new FluidTankId("result");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final BlockPos BACK_POS = new BlockPos(100, 64, 201);
    private static final PortRules<FluidPortId, FluidPortMode> RULES = new PortRules<>(
        CONFIGURABLE, List.of(
        new PortRule<>(BACK, INPUT, Set.of(INPUT, SERVICE, DISABLED)),
        new PortRule<>(TOP, INPUT, Set.of(INPUT, DISABLED)),
        new PortRule<>(BOTTOM, OUTPUT, Set.of(OUTPUT, DISABLED))
    )
    );
    private static final PortTopology<FluidPortId> TOPOLOGY = new PortTopology<>(List.of(
        new PortPoint<>(BACK, new BlockPos(0, 0, 1), SOUTH),
        new PortPoint<>(TOP, BlockPos.ZERO, UP),
        new PortPoint<>(BOTTOM, BlockPos.ZERO, DOWN)
    ));
    private static final Map<FluidPortId, FluidPortRoute> ROUTES = Map.of(
        BACK,
        new FluidPortRoute(List.of(FUEL), List.of(), List.of(FUEL)),
        TOP,
        new FluidPortRoute(List.of(FUEL), List.of(), List.of()),
        BOTTOM,
        new FluidPortRoute(List.of(), List.of(RESULT), List.of())
    );

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    @Test
    void shouldSaveOnlyStorageAndConfiguredModesWithStableKeys() {
        Fixture f = populated();
        f.open();
        assertTrue(f.participant.changePortMode(BACK, SERVICE));
        assertTrue(f.participant.changePortMode(TOP, DISABLED));
        assertNotNull(f.participant.getHandlerAt(BACK_POS, SOUTH));
        f.clearObservations();

        CompoundTag root = f.save();

        assertEquals(2, root.size());
        CompoundTag storage = section(root, STORAGE_KEY);
        assertEquals(1, storage.size());
        assertEquals(3, assertInstanceOf(ListTag.class, storage.get(STACKS_KEY)).size());
        CompoundTag modes = assertVersionedModes(root, PORTS_KEY);
        assertEquals(3, modes.size());
        assertEquals(StringTag.valueOf("SERVICE"), modes.get(BACK.value()));
        assertEquals(StringTag.valueOf("DISABLED"), modes.get(TOP.value()));
        assertEquals(StringTag.valueOf("OUTPUT"), modes.get(BOTTOM.value()));
        f.assertQuiet();
    }

    @Test
    void shouldRoundTripContentsAndModesBeforeOpenAndReconcileOnlyOnOpen() {
        Fixture source = populated();
        source.open();
        assertTrue(source.participant.changePortMode(BACK, SERVICE));
        assertTrue(source.participant.changePortMode(TOP, DISABLED));
        CompoundTag saved = source.save();
        Fixture restored = new Fixture();
        restored.storage().set(1, lava(), 300);
        restored.clearObservations();

        restored.load(saved);

        restored.assertQuiet();
        assertEquals(Transaction.Lifecycle.NONE, Transaction.getLifecycle());
        assertContents(restored, 0, namedLava(), 700);
        assertContents(restored, 1, FluidResource.EMPTY, 0);
        assertContents(restored, 2, water(), 500);
        assertEquals(OptionalInt.of(0), restored.storage().findTankIndex(FUEL));
        assertEquals(OptionalInt.of(2), restored.storage().findTankIndex(RESULT));
        assertEquals(SERVICE, restored.participant.getPortMode(BACK));
        assertEquals(DISABLED, restored.participant.getPortMode(TOP));
        assertEquals(OUTPUT, restored.participant.getPortMode(BOTTOM));
        assertEquals(saved, restored.save());
        assertNull(restored.participant.getHandlerAt(BACK_POS, SOUTH));
        restored.open();
        assertEquals(Set.of(BACK_POS, ORIGIN), Set.copyOf(restored.lifecyclePositions));
        assertTrue(restored.events.isEmpty());
        var endpoint = assertNotNullHandler(restored.participant.getHandlerAt(BACK_POS, SOUTH));
        assertNull(restored.participant.getHandlerForSide(UP));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, endpoint.extract(0, namedLava(), 200, tx));
        }
        assertContents(restored, 0, namedLava(), 700);
        assertTrue(restored.events.isEmpty());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, endpoint.extract(0, namedLava(), 200, tx));
            tx.commit();
        }
        assertContents(restored, 0, namedLava(), 500);
        assertEquals(List.of("dirty"), restored.events);
        assertContents(source, 0, namedLava(), 700);
    }

    @Test
    void shouldKeepExistingContentsWhenStorageSectionIsAbsentAndResetModes() {
        Fixture f = populated();
        f.load(withModes(SERVICE, DISABLED, DISABLED));
        f.assertQuiet();
        f.load(new CompoundTag());
        assertOriginalContents(f);
        assertDefaults(f);
        f.assertQuiet();
    }

    @Test
    void shouldLeaveNewStorageEmptyWhenStorageSectionIsAbsent() {
        Fixture f = new Fixture();
        f.load(withModes(SERVICE, DISABLED, OUTPUT));
        for (int i = 0; i < 3; i++) {
            assertContents(f, i, FluidResource.EMPTY, 0);
        }
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        f.assertQuiet();
    }

    @Test
    void shouldRejectWrongStorageSectionTypesWithoutPreventingModeRestore() {
        for (Tag invalid : List.of(
            StringTag.valueOf("broken"),
            IntTag.valueOf(42),
            new ListTag()
        )) {
            Fixture f = populated();
            CompoundTag root = withModes(SERVICE, DISABLED, OUTPUT);
            root.put(STORAGE_KEY, invalid);
            f.load(root);
            assertOriginalContents(f);
            assertEquals(SERVICE, f.participant.getPortMode(BACK));
            assertEquals(DISABLED, f.participant.getPortMode(TOP));
            f.assertQuiet();
        }
    }

    // delegation of invalid nested payloads, not a second codec suite.
    @Test
    void shouldPreserveContentsWhenNestedStorageDataIsRejectedAndStillLoadModes() {
        CompoundTag wrongType = new CompoundTag();
        wrongType.putInt(STACKS_KEY, 3);
        CompoundTag wrongSize = new CompoundTag();
        wrongSize.put(STACKS_KEY, new ListTag());
        for (CompoundTag invalid : List.of(new CompoundTag(), wrongType, wrongSize)) {
            Fixture f = populated();
            CompoundTag root = withModes(SERVICE, INPUT, DISABLED);
            root.put(STORAGE_KEY, invalid);
            f.load(root);
            assertOriginalContents(f);
            assertEquals(SERVICE, f.participant.getPortMode(BACK));
            assertEquals(DISABLED, f.participant.getPortMode(BOTTOM));
            f.assertQuiet();
        }
    }

    // the participant must not bypass strict partial-decode rejection.
    @Test
    void shouldRejectPartiallyDecodedStorageEvenWhenRemainingSizeMatches() {
        Fixture f = populated();
        Fixture source = populated();
        source.storage().set(0, lava(), 1_200);
        source.storage().set(1, water(), 300);
        CompoundTag root = source.save();
        CompoundTag storage = section(root, STORAGE_KEY);
        ListTag stacks = storage.getListOrEmpty(STACKS_KEY);
        CompoundTag invalidFluid = new CompoundTag();
        invalidFluid.putString("id", "astralspace:nonexistent_test_fluid");
        invalidFluid.putInt("amount", 300);
        assertEquals(3, stacks.size());
        stacks.add(1, invalidFluid);
        assertEquals(4, stacks.size());
        storage.put(STACKS_KEY, stacks);
        f.load(root);
        assertOriginalContents(f);
        f.assertQuiet();
    }

    @Test
    void shouldResaveCurrentStorageAfterRejectingCorruptedDataWithoutBlockingRuntime() {
        Fixture f = populated();
        CompoundTag original = f.save();
        CompoundTag malformed = withModes(INPUT, INPUT, OUTPUT);
        malformed.putString(STORAGE_KEY, "broken");
        f.load(malformed);
        assertEquals(original, f.save());
        f.assertQuiet();
        f.open();
        var endpoint = assertNotNullHandler(f.participant.getHandlerAt(BACK_POS, SOUTH));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(200, endpoint.insert(0, namedLava(), 200, tx));
            tx.commit();
        }
        Fixture target = new Fixture();
        target.load(f.save());
        assertContents(target, 0, namedLava(), 900);
        target.assertQuiet();
    }

    @Test
    void shouldSaveFixedStorageAndIgnoreStoredPortModes() {
        PortRules<FluidPortId, FluidPortMode> fixed = new PortRules<>(
            FIXED,
            List.of(new PortRule<>(BACK, INPUT, Set.of(INPUT)))
        );
        PortTopology<FluidPortId> topology = new PortTopology<>(List.of(new PortPoint<>(
            BACK,
            new BlockPos(0, 0, 1),
            SOUTH
        )));
        Map<FluidPortId, FluidPortRoute> routes = Map.of(
            BACK,
            new FluidPortRoute(List.of(FUEL), List.of(), List.of())
        );
        Fixture source = new Fixture(fixed, topology, routes);
        source.storage().set(0, namedLava(), 700);
        source.clearObservations();
        CompoundTag root = source.save();
        assertEquals(1, root.size());
        assertNotNull(root.get(STORAGE_KEY));
        assertNull(root.get(PORTS_KEY));
        root.put(PORTS_KEY, section(withModes(SERVICE, DISABLED, DISABLED), PORTS_KEY));
        Fixture target = new Fixture(fixed, topology, routes);
        target.load(root);
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertContents(target, 0, namedLava(), 700);
        assertNull(target.save().get(PORTS_KEY));
        root.put(PORTS_KEY, versionedModes(2, new CompoundTag()));
        target.load(root);
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertNull(target.save().get(PORTS_KEY));
        target.load(withInvalidPortsSection());
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertContents(target, 0, namedLava(), 700);
        target.assertQuiet();
    }

    @Test
    void shouldPersistStorageWithoutAnyDeclaredPorts() {
        for (var type : PortRules.ConfigurationType.values()) {
            PortRules<FluidPortId, FluidPortMode> rules = new PortRules<FluidPortId, FluidPortMode>(type, List.of());
            PortTopology<FluidPortId> topology = new PortTopology<>(List.of());
            Fixture f = new Fixture(rules, topology, Map.of());
            f.storage().set(0, namedLava(), 700);
            f.clearObservations();
            CompoundTag root = f.save();
            Tag portSection = root.get(PORTS_KEY);
            if (type == FIXED) {
                assertNull(portSection);
            } else {
                assertEquals(0, assertVersionedModes(root, PORTS_KEY).size());
            }
            Fixture restored = new Fixture(rules, topology, Map.of());
            restored.load(root);
            assertContents(restored, 0, namedLava(), 700);
            restored.assertQuiet();
            restored.open();
            assertTrue(restored.lifecyclePositions.isEmpty());
            assertNull(restored.participant.getHandlerForSide(UP));
        }
    }

    @Test
    void shouldRestoreFreshDefaultsForMissingPortEntriesOnEveryLoad() {
        Fixture f = new Fixture();
        f.load(withModes(SERVICE, DISABLED, DISABLED));
        CompoundTag root = new CompoundTag();
        CompoundTag modes = new CompoundTag();
        modes.putString(TOP.value(), "DISABLED");
        root.put(PORTS_KEY, versionedModes(modes));
        f.load(root);
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        assertEquals(OUTPUT, f.participant.getPortMode(BOTTOM));
        root.put(PORTS_KEY, versionedModes(new CompoundTag()));
        f.load(root);
        assertDefaults(f);
        f.assertQuiet();
    }

    @Test
    void shouldRejectUnsupportedPortVersionWithoutRestoringModes() {
        Fixture f = new Fixture();
        f.load(withModes(SERVICE, DISABLED, DISABLED));
        CompoundTag root = new CompoundTag();
        root.put(PORTS_KEY, versionedModes(2, new CompoundTag()));

        assertThrows(IllegalStateException.class, () -> f.load(root));
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        assertEquals(DISABLED, f.participant.getPortMode(BOTTOM));
        f.assertQuiet();
    }

    @Test
    void shouldDisableAllConfigurablePortsForWrongSectionType() {
        for (Tag invalid : List.of(StringTag.valueOf("broken"), IntTag.valueOf(3), new ListTag())) {
            Fixture f = new Fixture();
            CompoundTag root = new CompoundTag();
            root.put(PORTS_KEY, invalid);
            f.load(root);
            for (FluidPortId port : RULES.portIds()) {
                assertEquals(DISABLED, f.participant.getPortMode(port));
            }
            f.assertQuiet();
            f.load(new CompoundTag());
            assertDefaults(f);
        }
    }

    @Test
    void shouldDisableOnlyPortWithInvalidOrForbiddenStoredMode() {
        for (Tag invalid : List.of(
            StringTag.valueOf("service"),
            StringTag.valueOf(" SERVICE"),
            StringTag.valueOf("SERVICE "),
            StringTag.valueOf(""),
            StringTag.valueOf("UNKNOWN"),
            StringTag.valueOf("OUTPUT"),
            IntTag.valueOf(1),
            new CompoundTag(),
            new ListTag()
        )) {
            Fixture f = new Fixture();
            CompoundTag root = withModes(SERVICE, INPUT, OUTPUT);
            assertVersionedModes(root, PORTS_KEY).put(BACK.value(), invalid);
            f.load(root);
            assertEquals(DISABLED, f.participant.getPortMode(BACK));
            assertEquals(INPUT, f.participant.getPortMode(TOP));
            assertEquals(OUTPUT, f.participant.getPortMode(BOTTOM));
            f.assertQuiet();
        }
    }

    @Test
    void shouldRestoreValidStorageEvenWhenPortSectionIsCorrupted() {
        Fixture source = populated();
        CompoundTag root = source.save();
        root.putString(PORTS_KEY, "broken");
        Fixture target = new Fixture();
        target.load(root);
        assertOriginalContents(target);
        for (FluidPortId port : RULES.portIds()) {
            assertEquals(DISABLED, target.participant.getPortMode(port));
        }
        target.assertQuiet();
    }

    // NBT key isolation; integration with other runtime participants is tested separately.
    @Test
    void shouldIgnoreUnknownPortIdsAndLeaveUnrelatedResourceSectionsUntouched() {
        Fixture f = new Fixture();
        CompoundTag root = withModes(SERVICE, DISABLED, OUTPUT);
        assertVersionedModes(root, PORTS_KEY).putString(UNKNOWN.value(), "INPUT");
        CompoundTag energy = new CompoundTag();
        energy.putLong("stored_energy", 123L);
        CompoundTag energyPorts = new CompoundTag();
        energyPorts.putString(BACK.value(), "OUTPUT");
        root.put("energy", energy);
        root.put("energy_ports", versionedModes(energyPorts));
        CompoundTag itemStorage = new CompoundTag();
        itemStorage.putString("sentinel", "unchanged");
        CompoundTag itemPorts = new CompoundTag();
        itemPorts.putString(BACK.value(), "OUTPUT");
        root.put("item_storage", itemStorage);
        root.put("item_ports", versionedModes(itemPorts));
        f.load(root);
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));
        TagValueOutput output = newOutput();
        output.child("energy").putLong("stored_energy", 123L);
        var energyPortOutput = output.child("energy_ports");
        energyPortOutput.putInt("version", 1);
        energyPortOutput.child("modes").putString(BACK.value(), "OUTPUT");
        output.child("item_storage").putString("sentinel", "unchanged");
        var itemPortOutput = output.child("item_ports");
        itemPortOutput.putInt("version", 1);
        itemPortOutput.child("modes").putString(BACK.value(), "OUTPUT");
        f.participant.save(output);
        CompoundTag saved = output.buildResult();
        assertEquals(6, saved.size());
        assertEquals(energy, saved.get("energy"));
        assertEquals(versionedModes(energyPorts), saved.get("energy_ports"));
        assertEquals(itemStorage, saved.get("item_storage"));
        assertEquals(versionedModes(itemPorts), saved.get("item_ports"));
        assertNull(assertVersionedModes(saved, PORTS_KEY).get(UNKNOWN.value()));
        f.assertQuiet();
    }

    @Test
    void shouldRestoreAndSaveWhileServerContextIsUnavailableWithoutWorldAccess() {
        Fixture source = populated();
        CompoundTag root = source.save();
        root.put(PORTS_KEY, section(withModes(SERVICE, DISABLED, OUTPUT), PORTS_KEY));
        Fixture target = new Fixture();
        target.serverContext = false;
        target.load(root);
        assertOriginalContents(target);
        assertEquals(SERVICE, target.participant.getPortMode(BACK));
        assertEquals(DISABLED, target.participant.getPortMode(TOP));
        assertEquals(root, target.save());
        target.assertQuiet();
        assertNull(target.participant.getHandlerAt(BACK_POS, SOUTH));
    }

    @Test
    void shouldRejectNullSaveAndLoadArgumentsWithoutChangingState() {
        Fixture f = populated();
        assertThrows(NullPointerException.class, () -> f.participant.save(null));
        assertThrows(NullPointerException.class, () -> f.participant.load(null));
        assertOriginalContents(f);
        assertDefaults(f);
        f.assertQuiet();
    }

    // save while open, without an active transaction.
    @Test
    void shouldSaveSamePersistentStateAcrossLifecycleWithoutSerializingBindings() {
        Fixture f = populated();
        CompoundTag closed = f.save();
        f.open();
        var handler = assertNotNullHandler(f.participant.getHandlerAt(BACK_POS, SOUTH));
        assertEquals(closed, f.save());
        f.close();
        assertEquals(closed, f.save());
        f.open();
        assertNotSame(handler, f.participant.getHandlerAt(BACK_POS, SOUTH));
        assertEquals(closed, f.save());
    }

    private static HolderLookup.Provider registries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static TagValueOutput newOutput() {
        return TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries());
    }

    private static FluidResource lava() {
        return FluidResource.of(Fluids.LAVA);
    }

    private static FluidResource namedLava() {
        return lava().with(DataComponents.CUSTOM_NAME, Component.literal("Saved fuel"));
    }

    private static FluidResource water() {
        return FluidResource.of(Fluids.WATER);
    }

    private static CompoundTag section(CompoundTag root, String key) {
        return assertInstanceOf(CompoundTag.class, root.get(key));
    }

    private static CompoundTag withModes(
        FluidPortMode back,
        FluidPortMode top,
        FluidPortMode bottom
    )
    {
        CompoundTag root = new CompoundTag();
        CompoundTag modes = new CompoundTag();
        modes.putString(BACK.value(), back.name());
        modes.putString(TOP.value(), top.name());
        modes.putString(BOTTOM.value(), bottom.name());
        root.put(PORTS_KEY, versionedModes(modes));
        return root;
    }

    private static CompoundTag withInvalidPortsSection() {
        CompoundTag root = new CompoundTag();
        root.putString(PORTS_KEY, "broken");
        return root;
    }

    private static Fixture populated() {
        Fixture f = new Fixture();
        f.storage().set(0, namedLava(), 700);
        f.storage().set(2, water(), 500);
        f.clearObservations();
        return f;
    }

    private static void assertContents(Fixture f, int index, FluidResource resource, int amount) {
        assertEquals(resource, f.storage().getResource(index));
        assertEquals(amount, f.storage().getAmountAsInt(index));
    }

    private static void assertOriginalContents(Fixture f) {
        assertEquals(3, f.storage().size());
        assertContents(f, 0, namedLava(), 700);
        assertContents(f, 1, FluidResource.EMPTY, 0);
        assertContents(f, 2, water(), 500);
    }

    private static void assertDefaults(Fixture f) {
        assertEquals(INPUT, f.participant.getPortMode(BACK));
        assertEquals(INPUT, f.participant.getPortMode(TOP));
        assertEquals(OUTPUT, f.participant.getPortMode(BOTTOM));
    }

    private static <T> T assertNotNullHandler(T handler) {
        assertNotNull(handler);
        return handler;
    }

    private static final class Fixture {
        final FluidRuntimeParticipant participant;
        final List<String> events = new ArrayList<>();
        final List<BlockPos> lifecyclePositions = new ArrayList<>();
        boolean serverContext = true;
        boolean runtimeOpen;
        int contextReads;
        int filterCalls;

        Fixture() {
            this(RULES, TOPOLOGY, ROUTES);
        }

        Fixture(
            PortRules<FluidPortId, FluidPortMode> rules,
            PortTopology<FluidPortId> topology,
            Map<FluidPortId, FluidPortRoute> routes
        )
        {
            MachineRuntimeContext context = new MachineRuntimeContext(
                () -> {
                    contextReads++;
                    return serverContext;
                }, () -> {
                contextReads++;
                return runtimeOpen;
            }, () -> {
                contextReads++;
                return true;
            }, () -> {
                contextReads++;
                return ORIGIN;
            }, () -> {
                contextReads++;
                return NORTH;
            }, () -> events.add("dirty"), changes -> events.add("publish")
            );
            participant = new FluidRuntimeParticipant(
                context, List.of(
                new FluidTankDefinition(FUEL, FluidTankRole.INPUT, 64_000, this::accept),
                new FluidTankDefinition(UNUSED, FluidTankRole.INPUT, 64_000, this::accept),
                new FluidTankDefinition(RESULT, FluidTankRole.OUTPUT, 64_000, this::accept)
            ), rules, topology, routes, () -> {
                contextReads++;
                return true;
            }, point -> {
                contextReads++;
                return true;
            }, (id, point) -> {
                contextReads++;
                return true;
            }, id -> events.add("configuration:" + id.value())
            );
        }

        boolean accept(FluidResource resource) {
            filterCalls++;
            return true;
        }

        MachineFluidStorage storage() {
            return participant.getStorage();
        }

        CompoundTag save() {
            TagValueOutput output = newOutput();
            participant.save(output);
            return output.buildResult();
        }

        void load(CompoundTag root) {
            participant.load(TagValueInput.create(ProblemReporter.DISCARDING, registries(), root));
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

        void recordLifecycleChanges(MachineResourceChanges changes) {
            List<BlockPos> positions = List.copyOf(changes.getCapabilityChanges());
            assertEquals(positions, List.copyOf(changes.getNeighborChanges()));
            lifecyclePositions.addAll(positions);
        }

        void clearObservations() {
            contextReads = 0;
            filterCalls = 0;
            events.clear();
            lifecyclePositions.clear();
        }

        void assertQuiet() {
            assertEquals(0, contextReads);
            assertEquals(0, filterCalls);
            assertTrue(events.isEmpty());
            assertTrue(lifecyclePositions.isEmpty());
        }
    }
}
