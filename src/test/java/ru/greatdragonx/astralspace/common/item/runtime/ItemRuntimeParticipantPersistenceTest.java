package ru.greatdragonx.astralspace.common.item.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.port.*;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.*;

import static net.minecraft.core.Direction.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationNbtTestSupport.*;

class ItemRuntimeParticipantPersistenceTest {
    private static final String STORAGE_KEY = "item_storage";
    private static final String PORTS_KEY = "item_ports";
    private static final String STACKS_KEY = "stacks";
    private static final ItemPortId BACK = new ItemPortId("test.back");
    private static final ItemPortId TOP = new ItemPortId("test.top");
    private static final ItemPortId BOTTOM = new ItemPortId("test.bottom");
    private static final ItemPortId UNKNOWN = new ItemPortId("test.unknown");
    private static final ItemSlotId FUEL = new ItemSlotId("fuel");
    private static final ItemSlotId UNUSED = new ItemSlotId("unused");
    private static final ItemSlotId RESULT = new ItemSlotId("result");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final BlockPos BACK_POS = new BlockPos(100, 64, 201);
    private static final PortRules<ItemPortId, ItemPortMode> RULES = new PortRules<>(
        CONFIGURABLE, List.of(
        new PortRule<>(BACK, INPUT, Set.of(INPUT, SERVICE, DISABLED)),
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

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    // INBT-01, INBT-09, INBT-14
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

    // INBT-01, INBT-02, INBT-04, INBT-13, INBT-14
    @Test
    void shouldRoundTripContentsAndModesBeforeOpenAndReconcileOnlyOnOpen() {
        Fixture source = populated();
        source.open();
        assertTrue(source.participant.changePortMode(BACK, SERVICE));
        assertTrue(source.participant.changePortMode(TOP, DISABLED));
        CompoundTag saved = source.save();
        Fixture restored = new Fixture();
        restored.storage().set(1, coal(), 3);
        restored.clearObservations();

        restored.load(saved);

        restored.assertQuiet();
        assertEquals(Transaction.Lifecycle.NONE, Transaction.getLifecycle());
        assertContents(restored, 0, namedCoal(), 7);
        assertContents(restored, 1, ItemResource.EMPTY, 0);
        assertContents(restored, 2, iron(), 5);
        assertEquals(OptionalInt.of(0), restored.storage().findSlotIndex(FUEL));
        assertEquals(OptionalInt.of(2), restored.storage().findSlotIndex(RESULT));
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
            assertEquals(2, endpoint.extract(0, namedCoal(), 2, tx));
        }
        assertContents(restored, 0, namedCoal(), 7);
        assertTrue(restored.events.isEmpty());
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(2, endpoint.extract(0, namedCoal(), 2, tx));
            tx.commit();
        }
        assertContents(restored, 0, namedCoal(), 5);
        assertEquals(List.of("dirty"), restored.events);
        assertContents(source, 0, namedCoal(), 7);
    }

    // INBT-07, INBT-10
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

    // INBT-07
    @Test
    void shouldLeaveNewStorageEmptyWhenStorageSectionIsAbsent() {
        Fixture f = new Fixture();
        f.load(withModes(SERVICE, DISABLED, OUTPUT));
        for (int i = 0; i < 3; i++) {
            assertContents(f, i, ItemResource.EMPTY, 0);
        }
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(TOP));
        f.assertQuiet();
    }

    // INBT-07, INBT-12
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

    // INBT-05, INBT-06: delegation of invalid nested payloads, not a second codec suite.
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

    // INBT-06: the participant must not bypass strict partial-decode rejection.
    @Test
    void shouldRejectPartiallyDecodedStorageEvenWhenRemainingSizeMatches() {
        Fixture f = populated();
        Fixture source = populated();
        source.storage().set(0, coal(), 12);
        CompoundTag root = source.save();
        CompoundTag storage = section(root, STORAGE_KEY);
        ListTag stacks = storage.getListOrEmpty(STACKS_KEY);
        CompoundTag invalidItem = new CompoundTag();
        invalidItem.putString("id", "astralspace:nonexistent_test_item");
        invalidItem.putInt("count", 3);
        stacks.add(1, invalidItem);
        storage.put(STACKS_KEY, stacks);
        f.load(root);
        assertOriginalContents(f);
        f.assertQuiet();
    }

    // INBT-08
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
            assertEquals(2, endpoint.insert(0, namedCoal(), 2, tx));
            tx.commit();
        }
        Fixture target = new Fixture();
        target.load(f.save());
        assertContents(target, 0, namedCoal(), 9);
        target.assertQuiet();
    }

    // INBT-09
    @Test
    void shouldSaveFixedStorageAndIgnoreStoredPortModes() {
        PortRules<ItemPortId, ItemPortMode> fixed = new PortRules<>(
            FIXED,
            List.of(new PortRule<>(BACK, INPUT, Set.of(INPUT)))
        );
        PortTopology<ItemPortId> topology = new PortTopology<>(List.of(new PortPoint<>(
            BACK,
            new BlockPos(0, 0, 1),
            SOUTH
        )));
        Map<ItemPortId, ItemPortRoute> routes = Map.of(
            BACK,
            new ItemPortRoute(List.of(FUEL), List.of(), List.of())
        );
        Fixture source = new Fixture(fixed, topology, routes);
        source.storage().set(0, namedCoal(), 7);
        source.clearObservations();
        CompoundTag root = source.save();
        assertEquals(1, root.size());
        assertNotNull(root.get(STORAGE_KEY));
        assertNull(root.get(PORTS_KEY));
        root.put(PORTS_KEY, section(withModes(SERVICE, DISABLED, DISABLED), PORTS_KEY));
        Fixture target = new Fixture(fixed, topology, routes);
        target.load(root);
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertContents(target, 0, namedCoal(), 7);
        assertNull(target.save().get(PORTS_KEY));
        root.put(PORTS_KEY, versionedModes(2, new CompoundTag()));
        target.load(root);
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertNull(target.save().get(PORTS_KEY));
        target.load(withInvalidPortsSection());
        assertEquals(INPUT, target.participant.getPortMode(BACK));
        assertContents(target, 0, namedCoal(), 7);
        target.assertQuiet();
    }

    // INBT-09
    @Test
    void shouldPersistStorageWithoutAnyDeclaredPorts() {
        for (var type : PortRules.ConfigurationType.values()) {
            PortRules<ItemPortId, ItemPortMode> rules = new PortRules<ItemPortId, ItemPortMode>(type, List.of());
            PortTopology<ItemPortId> topology = new PortTopology<>(List.of());
            Fixture f = new Fixture(rules, topology, Map.of());
            f.storage().set(0, namedCoal(), 7);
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
            assertContents(restored, 0, namedCoal(), 7);
            restored.assertQuiet();
            restored.open();
            assertTrue(restored.lifecyclePositions.isEmpty());
            assertNull(restored.participant.getHandlerForSide(UP));
        }
    }

    // INBT-10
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

    // INBT-11
    @Test
    void shouldDisableAllConfigurablePortsForWrongSectionType() {
        for (Tag invalid : List.of(StringTag.valueOf("broken"), IntTag.valueOf(3), new ListTag())) {
            Fixture f = new Fixture();
            CompoundTag root = new CompoundTag();
            root.put(PORTS_KEY, invalid);
            f.load(root);
            for (ItemPortId port : RULES.portIds()) {
                assertEquals(DISABLED, f.participant.getPortMode(port));
            }
            f.assertQuiet();
            f.load(new CompoundTag());
            assertDefaults(f);
        }
    }

    // INBT-11, INBT-12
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

    // INBT-11, INBT-12
    @Test
    void shouldRestoreValidStorageEvenWhenPortSectionIsCorrupted() {
        Fixture source = populated();
        CompoundTag root = source.save();
        root.putString(PORTS_KEY, "broken");
        Fixture target = new Fixture();
        target.load(root);
        assertOriginalContents(target);
        for (ItemPortId port : RULES.portIds()) {
            assertEquals(DISABLED, target.participant.getPortMode(port));
        }
        target.assertQuiet();
    }

    // INBT-12: NBT key isolation, not a real FE+Item owner test.
    @Test
    void shouldIgnoreUnknownPortIdsAndLeaveUnrelatedEnergySectionsUntouched() {
        Fixture f = new Fixture();
        CompoundTag root = withModes(SERVICE, DISABLED, OUTPUT);
        assertVersionedModes(root, PORTS_KEY).putString(UNKNOWN.value(), "INPUT");
        CompoundTag energy = new CompoundTag();
        energy.putLong("stored_energy", 123L);
        CompoundTag energyPorts = new CompoundTag();
        energyPorts.putString(BACK.value(), "OUTPUT");
        root.put("energy", energy);
        root.put("energy_ports", versionedModes(energyPorts));
        f.load(root);
        assertEquals(SERVICE, f.participant.getPortMode(BACK));
        assertEquals(DISABLED, f.participant.getPortMode(UNKNOWN));
        TagValueOutput output = newOutput();
        output.child("energy").putLong("stored_energy", 123L);
        var energyPortOutput = output.child("energy_ports");
        energyPortOutput.putInt("version", 1);
        energyPortOutput.child("modes").putString(BACK.value(), "OUTPUT");
        f.participant.save(output);
        CompoundTag saved = output.buildResult();
        assertEquals(4, saved.size());
        assertEquals(energy, saved.get("energy"));
        assertEquals(versionedModes(energyPorts), saved.get("energy_ports"));
        assertNull(assertVersionedModes(saved, PORTS_KEY).get(UNKNOWN.value()));
        f.assertQuiet();
    }

    // INBT-13, INBT-14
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

    // INBT-13
    @Test
    void shouldRejectNullSaveAndLoadArgumentsWithoutChangingState() {
        Fixture f = populated();
        assertThrows(NullPointerException.class, () -> f.participant.save(null));
        assertThrows(NullPointerException.class, () -> f.participant.load(null));
        assertOriginalContents(f);
        assertDefaults(f);
        f.assertQuiet();
    }

    // INBT-14, INBT-15: save while open, without an active transaction.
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

    private static ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static ItemResource namedCoal() {
        return coal().with(DataComponents.CUSTOM_NAME, Component.literal("Saved fuel"));
    }

    private static ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private static CompoundTag section(CompoundTag root, String key) {
        return assertInstanceOf(CompoundTag.class, root.get(key));
    }

    private static CompoundTag withModes(ItemPortMode back, ItemPortMode top, ItemPortMode bottom) {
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
        f.storage().set(0, namedCoal(), 7);
        f.storage().set(2, iron(), 5);
        f.clearObservations();
        return f;
    }

    private static void assertContents(Fixture f, int index, ItemResource resource, int amount) {
        assertEquals(resource, f.storage().getResource(index));
        assertEquals(amount, f.storage().getAmountAsInt(index));
    }

    private static void assertOriginalContents(Fixture f) {
        assertEquals(3, f.storage().size());
        assertContents(f, 0, namedCoal(), 7);
        assertContents(f, 1, ItemResource.EMPTY, 0);
        assertContents(f, 2, iron(), 5);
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
        final ItemRuntimeParticipant participant;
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
            PortRules<ItemPortId, ItemPortMode> rules,
            PortTopology<ItemPortId> topology,
            Map<ItemPortId, ItemPortRoute> routes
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
            participant = new ItemRuntimeParticipant(
                context, List.of(
                new ItemSlotDefinition(FUEL, ItemSlotRole.INPUT, 64, this::accept),
                new ItemSlotDefinition(UNUSED, ItemSlotRole.INPUT, 64, this::accept),
                new ItemSlotDefinition(RESULT, ItemSlotRole.OUTPUT, 64, this::accept)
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

        boolean accept(ItemResource resource) {
            filterCalls++;
            return true;
        }

        MachineItemStorage storage() {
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
