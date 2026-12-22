package ru.greatdragonx.astralspace.common.energy.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.energy.component.EnergyComponent;
import ru.greatdragonx.astralspace.common.energy.port.*;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationNbtTestSupport.*;

class AbstractEnergyMachinePortIntegrationTest {
    private static final long CAPACITY = 10_000L;
    private static final BlockPos POSITION = new BlockPos(10, 64, -20);
    private static final EnergyPortId TOP = new EnergyPortId("top");
    private static final EnergyPortId UNKNOWN = new EnergyPortId("unknown");
    private static final PortPoint<EnergyPortId> POINT = new PortPoint<>(
        TOP,
        BlockPos.ZERO,
        Direction.UP
    );
    private static final PortTopology<EnergyPortId> TOPOLOGY = new PortTopology<>(List.of(POINT));
    private static final PortRules<EnergyPortId, EnergyPortMode> RULES = rules(
        CONFIGURABLE,
        INPUT,
        Set.of(INPUT, OUTPUT, DISABLED)
    );

    @Test
    void shouldCreateEmptyFixedContourWithoutBinding() {
        TestMachine machine = new TestMachine();
        assertAll(
            () -> assertEquals(FIXED, machine.getEnergyPortRules().configurationType()),
            () -> assertTrue(machine.getEnergyPortRules().portIds().isEmpty()),
            () -> assertTrue(machine.getEnergyPortTopology().points().isEmpty()),
            () -> assertEquals(Optional.empty(), machine.resolveEnergyPort(TOP)),
            () -> assertFalse(machine.isEnergyRuntimeReady()),
            () -> assertNull(machine.getEnergyHandlerForSide(Direction.UP)),
            () -> assertDoesNotThrow(machine::validateRuntimeDependencies),
            () -> assertThrows(
                IllegalStateException.class,
                () -> machine.bindEnergyPortOperations(new ComponentOperations(machine.getEnergyComponent()))
            ),
            () -> assertFalse(save(machine).contains("energy_ports"))
        );
        machine.onLoad();
        assertFalse(machine.isEnergyRuntimeReady());
        assertTrue(machine.events.isEmpty());
    }

    @Test
    void shouldUseFullConstructorWithSharedEnergyRulesPolicyAndTopology() {
        TestMachine machine = machine(RULES, TOPOLOGY);
        assertAll(
            () -> assertEquals(CAPACITY, machine.getEnergyCapacity()),
            () -> assertSame(RULES, machine.getEnergyPortRules()),
            () -> assertSame(TOPOLOGY, machine.getEnergyPortTopology()),
            () -> assertSame(machine.getEnergyComponent(), machine.getEnergyComponent()),
            () -> assertSame(machine.getEnergyPortPolicy(), machine.getEnergyPortPolicy()),
            () -> assertEquals(INPUT, machine.getEnergyPortMode(TOP)),
            () -> assertEquals(INPUT, machine.getEnergyPortPolicy().getMode(TOP)),
            () -> assertEquals(DISABLED, machine.getEnergyPortMode(UNKNOWN)),
            () -> assertEquals(
                Optional.of(new WorldPortPoint(POSITION, Direction.UP)),
                machine.resolveEnergyPort(TOP)
            ),
            () -> assertFalse(machine.isEnergyRuntimeReady()),
            () -> assertFalse(machine.getEnergyPortPolicy().allowsInsert(TOP)),
            () -> assertFalse(machine.getEnergyPortPolicy().allowsExtract(TOP)),
            () -> assertTrue(machine.events.isEmpty())
        );
        TestMachine other = machine(RULES, TOPOLOGY);
        assertNotSame(machine.getEnergyComponent(), other.getEnergyComponent());
        assertNotSame(machine.getEnergyPortPolicy(), other.getEnergyPortPolicy());
    }

    @Test
    void shouldRejectInvalidFullConstructorArguments() {
        PortRules<EnergyPortId, EnergyPortMode> withoutDisabled = rules(CONFIGURABLE, INPUT, Set.of(INPUT, OUTPUT));
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class, () -> new TestMachine(
                    BlockEntityType.FURNACE,
                    POSITION,
                    Blocks.FURNACE.defaultBlockState(),
                    0L,
                    RULES,
                    TOPOLOGY
                )
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> machine(RULES, new PortTopology<>(List.of()))
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> machine(new PortRules<EnergyPortId, EnergyPortMode>(FIXED, List.of()), TOPOLOGY)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> machine(withoutDisabled, TOPOLOGY)
            ),
            () -> assertThrows(NullPointerException.class, () -> machine(null, TOPOLOGY)),
            () -> assertThrows(NullPointerException.class, () -> machine(RULES, null)),
            () -> assertThrows(
                NullPointerException.class,
                () -> new TestMachine(
                    null,
                    POSITION,
                    Blocks.FURNACE.defaultBlockState(),
                    CAPACITY,
                    RULES,
                    TOPOLOGY
                )
            ),
            () -> assertThrows(
                NullPointerException.class, () -> new TestMachine(
                    BlockEntityType.FURNACE,
                    null,
                    Blocks.FURNACE.defaultBlockState(),
                    CAPACITY,
                    RULES,
                    TOPOLOGY
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new TestMachine(
                    BlockEntityType.FURNACE,
                    POSITION,
                    null,
                    CAPACITY,
                    RULES,
                    TOPOLOGY
                )
            )
        );
    }

    @Test
    void shouldSupportFixedAndConfigurablePortModesWithoutCallingHooksDuringConstruction() {
        for (PortRules<EnergyPortId, EnergyPortMode> rules : List.of(
            rules(FIXED, INPUT, Set.of(INPUT)),
            rules(FIXED, OUTPUT, Set.of(OUTPUT)),
            rules(CONFIGURABLE, INPUT, Set.of(INPUT, DISABLED)),
            rules(CONFIGURABLE, OUTPUT, Set.of(OUTPUT, DISABLED)),
            RULES
        )) {
            TestMachine machine = machine(rules, TOPOLOGY);
            assertEquals(rules.defaultModes().get(TOP), machine.getEnergyPortMode(TOP));
            assertTrue(machine.events.isEmpty());
            assertFalse(machine.isEnergyRuntimeReady());
        }
    }

    @Test
    void shouldRequireBindingBeforeOpeningMachineWithDeclaredPorts() {
        TestMachine machine = machine(RULES, TOPOLOGY);
        assertThrows(IllegalStateException.class, machine::validateRuntimeDependencies);
        assertThrows(IllegalStateException.class, machine::onLoad);
        assertFalse(machine.isEnergyRuntimeReady());
        assertNull(machine.getEnergyHandlerForSide(Direction.UP));
        assertTrue(machine.events.isEmpty());
    }

    @Test
    void shouldDelegateBindingExactlyOnceWithoutOpeningOrTransferringEnergy() {
        TestMachine machine = machine(RULES, TOPOLOGY);
        ComponentOperations operations = new ComponentOperations(machine.getEnergyComponent());
        assertThrows(NullPointerException.class, () -> machine.bindEnergyPortOperations(null));
        assertThrows(IllegalStateException.class, machine::validateRuntimeDependencies);

        machine.bindEnergyPortOperations(operations);
        assertDoesNotThrow(machine::validateRuntimeDependencies);
        assertThrows(
            IllegalStateException.class,
            () -> machine.bindEnergyPortOperations(operations)
        );
        assertThrows(
            IllegalStateException.class,
            () -> machine.bindEnergyPortOperations(new ComponentOperations(machine.getEnergyComponent()))
        );
        assertFalse(machine.isEnergyRuntimeReady());
        assertNull(machine.getEnergyHandlerForSide(Direction.UP));
        assertNull(machine.getEnergyHandlerAt(POSITION, Direction.UP));
        assertEquals(0, operations.calls);
        assertEquals(0L, machine.getStoredEnergy());
        assertTrue(machine.events.isEmpty());

        machine.onLoad();
        assertFalse(machine.isEnergyRuntimeReady());
        assertEquals(0, operations.calls);
        assertTrue(machine.events.isEmpty());
    }

    @Test
    void shouldUseDefaultStructureAvailabilityAndEndpointPresenceHooks() {
        DefaultMachine machine = new DefaultMachine();
        assertTrue(machine.isStructureReady());
        assertTrue(machine.isEnergyPortPhysicallyAvailable(POINT));
        assertFalse(machine.isEnergyPortPhysicallyAvailable(new PortPoint<>(
            TOP,
            new BlockPos(1, 0, 0),
            Direction.UP
        )));
        assertTrue(machine.isEnergyEndpointPresent(
            TOP,
            new WorldPortPoint(POSITION, Direction.UP)
        ));
        assertFalse(machine.isEnergyEndpointPresent(
            TOP,
            new WorldPortPoint(POSITION.above(), Direction.UP)
        ));
        assertThrows(
            NullPointerException.class,
            () -> machine.isEnergyPortPhysicallyAvailable(null)
        );
        assertThrows(
            NullPointerException.class,
            () -> machine.isEnergyEndpointPresent(null, new WorldPortPoint(POSITION, Direction.UP))
        );
        assertThrows(NullPointerException.class, () -> machine.isEnergyEndpointPresent(TOP, null));
    }

    @Test
    void shouldRoundTripAllSupportedModesAndEnergyThroughFeBaseSilently() {
        for (EnergyPortMode mode : List.of(INPUT, OUTPUT, DISABLED)) {
            TestMachine source = machine(RULES, TOPOLOGY);
            load(source, state(4_321L, mode));
            CompoundTag root = save(source);
            CompoundTag energy = assertInstanceOf(CompoundTag.class, root.get("energy"));
            CompoundTag ports = assertVersionedModes(root, "energy_ports");
            assertEquals(
                4_321L,
                assertInstanceOf(LongTag.class, energy.get("stored_energy")).longValue()
            );
            assertEquals(1, energy.size());
            assertEquals(1, ports.size());
            assertEquals(StringTag.valueOf(mode.name()), ports.get(TOP.value()));
            assertEquals(2, root.size());
            assertTrue(source.events.isEmpty());

            TestMachine restored = machine(RULES, TOPOLOGY);
            ComponentOperations operations = new ComponentOperations(restored.getEnergyComponent());
            restored.bindEnergyPortOperations(operations);
            load(restored, root);
            assertEquals(4_321L, restored.getStoredEnergy());
            assertEquals(mode, restored.getEnergyPortMode(TOP));
            assertEquals(mode, restored.getEnergyPortPolicy().getMode(TOP));
            assertFalse(restored.isEnergyRuntimeReady());
            assertNull(restored.getEnergyHandlerForSide(Direction.UP));
            assertFalse(restored.getEnergyPortPolicy().allowsInsert(TOP));
            assertFalse(restored.getEnergyPortPolicy().allowsExtract(TOP));
            assertEquals(0, operations.calls);
            assertTrue(restored.events.isEmpty());
        }
    }

    @Test
    void shouldRestoreFreshDefaultInputAndRejectForbiddenOutput() {
        TestMachine machine = machine(
            rules(CONFIGURABLE, INPUT, Set.of(INPUT, DISABLED)),
            TOPOLOGY
        );
        load(machine, state(500L, OUTPUT));
        assertEquals(DISABLED, machine.getEnergyPortMode(TOP));
        load(machine, new CompoundTag());
        assertEquals(INPUT, machine.getEnergyPortMode(TOP));
        assertEquals(0L, machine.getStoredEnergy());
        assertTrue(machine.events.isEmpty());
    }

    @Test
    void shouldIgnoreSavedModesForFixedInputPort() {
        TestMachine machine = machine(rules(FIXED, INPUT, Set.of(INPUT)), TOPOLOGY);
        load(machine, state(1_234L, OUTPUT));
        assertEquals(INPUT, machine.getEnergyPortMode(TOP));
        assertEquals(1_234L, machine.getStoredEnergy());
        assertFalse(save(machine).contains("energy_ports"));
        assertTrue(machine.events.isEmpty());
    }

    private static PortRules<EnergyPortId, EnergyPortMode> rules(
        PortRules.ConfigurationType type,
        EnergyPortMode mode,
        Set<EnergyPortMode> allowed
    )
    {
        return new PortRules<>(type, List.of(new PortRule<>(TOP, mode, allowed)));
    }

    private static TestMachine machine(
        PortRules<EnergyPortId, EnergyPortMode> rules,
        PortTopology<EnergyPortId> topology
    )
    {
        return new TestMachine(
            BlockEntityType.FURNACE,
            POSITION,
            Blocks.FURNACE.defaultBlockState(),
            CAPACITY,
            rules,
            topology
        );
    }

    private static CompoundTag state(long amount, EnergyPortMode mode) {
        CompoundTag root = new CompoundTag();
        CompoundTag energy = new CompoundTag();
        energy.putLong("stored_energy", amount);
        root.put("energy", energy);
        CompoundTag ports = new CompoundTag();
        ports.putString(TOP.value(), mode.name());
        root.put("energy_ports", versionedModes(ports));
        return root;
    }

    private static CompoundTag save(TestMachine machine) {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
        machine.saveAdditional(output);
        return output.buildResult();
    }

    private static void load(TestMachine machine, CompoundTag root) {
        machine.loadAdditional(TagValueInput.create(
            ProblemReporter.DISCARDING,
            HolderLookup.Provider.create(Stream.empty()),
            root
        ));
    }

    private static final class DefaultMachine extends AbstractEnergyMachineBlockEntity {
        private DefaultMachine() {
            super(BlockEntityType.FURNACE, POSITION, Blocks.FURNACE.defaultBlockState(), CAPACITY);
        }
    }

    private static final class TestMachine extends AbstractEnergyMachineBlockEntity {
        private final List<String> events = new ArrayList<>();

        private TestMachine() {
            super(BlockEntityType.FURNACE, POSITION, Blocks.FURNACE.defaultBlockState(), CAPACITY);
        }

        private TestMachine(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state,
            long capacity,
            PortRules<EnergyPortId, EnergyPortMode> rules,
            PortTopology<EnergyPortId> topology
        )
        {
            super(type, pos, state, capacity, rules, topology);
        }

        @Override
        public void setChanged() {
            events.add("dirty");
            super.setChanged();
        }

        @Override
        protected boolean isStructureReady() {
            events.add("structure");
            return super.isStructureReady();
        }

        @Override
        protected boolean isEnergyPortPhysicallyAvailable(@NonNull PortPoint<EnergyPortId> point) {
            events.add("availability");
            return super.isEnergyPortPhysicallyAvailable(point);
        }

        @Override
        protected boolean isEnergyEndpointPresent(
            @NonNull EnergyPortId portId,
            @NonNull WorldPortPoint point
        )
        {
            events.add("presence");
            return super.isEnergyEndpointPresent(portId, point);
        }

        @Override
        protected void onEnergyChanged() {
            events.add("energy");
        }

        @Override
        protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId) {
            events.add("configuration");
        }

        @Override
        protected void synchronizeEnergyTransferPorts() {
            events.add("sync");
        }
    }

    private static final class ComponentOperations implements EnergyPortOperations {
        private final EnergyComponent energy;
        private int calls;

        private ComponentOperations(EnergyComponent energy) {
            this.energy = energy;
        }

        @Override
        public long getStoredEnergy() {
            calls++;
            return energy.getStoredEnergy();
        }

        @Override
        public long getCapacity() {
            calls++;
            return energy.getCapacity();
        }

        @Override
        public int insert(
            @NonNull EnergyPortId portId,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            calls++;
            return energy.insertEnergy(amount, transaction);
        }

        @Override
        public int extract(
            @NonNull EnergyPortId portId,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            calls++;
            return energy.extractEnergy(amount, transaction);
        }
    }
}
