package ru.greatdragonx.astralspace.common.item.port;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.item.port.ItemPortMode.*;

class ItemPortHandlerTest {
    private static final ItemPortId LEFT = new ItemPortId("left");
    private static final ItemPortId MISSING = new ItemPortId("missing");
    private static final ItemSlotId ORE = new ItemSlotId("ore");
    private static final ItemSlotId COAL = new ItemSlotId("coal");
    private static final ItemSlotId RESULT = new ItemSlotId("result");
    private static final ItemSlotId UPGRADE = new ItemSlotId("upgrade");
    private static final ItemSlotId CATALYST = new ItemSlotId("catalyst");

    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    private static ItemResource coal() {
        return ItemResource.of(Items.COAL);
    }

    private static ItemResource iron() {
        return ItemResource.of(Items.IRON_INGOT);
    }

    private static ItemResource namedCoal() {
        return coal().with(DataComponents.CUSTOM_NAME, Component.literal("Fuel"));
    }

    private static ItemSlotDefinition slot(
        ItemSlotId id,
        ItemSlotRole role,
        int capacity,
        Predicate<ItemResource> filter
    )
    {
        return new ItemSlotDefinition(id, role, capacity, filter);
    }

    // Internal order: result, upgrade, coal, ore, catalyst.
    private static List<ItemSlotDefinition> definitions(Predicate<ItemResource> filter) {
        return List.of(
            slot(RESULT, ItemSlotRole.OUTPUT, 16, filter),
            slot(UPGRADE, ItemSlotRole.INPUT, 64, filter),
            slot(COAL, ItemSlotRole.INPUT, 8, filter),
            slot(ORE, ItemSlotRole.INPUT, 4, filter),
            slot(CATALYST, ItemSlotRole.INPUT, 12, filter)
        );
    }

    // External order: ore (3), coal (2), result (0), catalyst (4).
    // SERVICE lists catalyst first, but coal keeps its INPUT index.
    private static ItemPortRoute standardRoute() {
        return new ItemPortRoute(List.of(ORE, COAL), List.of(RESULT), List.of(CATALYST, COAL));
    }

    private static ItemPortRouting routing(
        List<ItemSlotDefinition> definitions,
        ItemPortRoute route,
        Set<ItemPortMode> modes,
        ItemPortMode defaultMode
    )
    {
        PortRules<ItemPortId, ItemPortMode> rules = new PortRules<>(
            modes.size() == 1 ? PortRules.ConfigurationType.FIXED :
                PortRules.ConfigurationType.CONFIGURABLE,
            List.of(new PortRule<>(LEFT, defaultMode, modes))
        );
        return new ItemPortRouting(Map.of(LEFT, route), definitions, rules);
    }

    private static Fixture fixture(ItemPortMode initialMode) {
        AtomicInteger notifications = new AtomicInteger();
        AtomicInteger filterChecks = new AtomicInteger();
        AtomicInteger modeChecks = new AtomicInteger();
        AtomicInteger availabilityChecks = new AtomicInteger();
        AtomicBoolean accepted = new AtomicBoolean(true);
        AtomicBoolean available = new AtomicBoolean(true);
        AtomicReference<ItemPortMode> mode = new AtomicReference<>(initialMode);
        AtomicReference<RuntimeException> filterFailure = new AtomicReference<>();
        AtomicReference<RuntimeException> modeFailure = new AtomicReference<>();
        AtomicReference<RuntimeException> availabilityFailure = new AtomicReference<>();
        List<ItemSlotDefinition> definitions = definitions(resource -> {
            filterChecks.incrementAndGet();
            if (filterFailure.get() != null) {
                throw filterFailure.get();
            }
            return accepted.get();
        });
        MachineItemStorage storage = new MachineItemStorage(
            definitions,
            notifications::incrementAndGet
        );
        Set<ItemPortMode> modes = EnumSet.allOf(ItemPortMode.class);
        ItemPortRouting routing = routing(definitions, standardRoute(), modes, initialMode);
        PortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            Map.of(LEFT, modes), DISABLED, id -> {
            assertEquals(LEFT, id);
            modeChecks.incrementAndGet();
            if (modeFailure.get() != null) {
                throw modeFailure.get();
            }
            return mode.get();
        }, id -> {
            assertEquals(LEFT, id);
            availabilityChecks.incrementAndGet();
            if (availabilityFailure.get() != null) {
                throw availabilityFailure.get();
            }
            return available.get();
        }
        );
        ItemPortHandler handler = new ItemPortHandler(LEFT, policy, routing, storage);
        return new Fixture(
            handler,
            storage,
            routing,
            policy,
            definitions,
            mode,
            available,
            accepted,
            notifications,
            filterChecks,
            modeChecks,
            availabilityChecks,
            filterFailure,
            modeFailure,
            availabilityFailure
        );
    }

    private record Fixture(
        ItemPortHandler handler,
        MachineItemStorage storage,
        ItemPortRouting routing,
        PortPolicy<ItemPortId, ItemPortMode> policy,
        List<ItemSlotDefinition> definitions,
        AtomicReference<ItemPortMode> mode,
        AtomicBoolean available,
        AtomicBoolean accepted,
        AtomicInteger notifications,
        AtomicInteger filterChecks,
        AtomicInteger modeChecks,
        AtomicInteger availabilityChecks,
        AtomicReference<RuntimeException> filterFailure,
        AtomicReference<RuntimeException> modeFailure,
        AtomicReference<RuntimeException> availabilityFailure
    ) {}

    private static ItemPortHandler emptyHandler(Fixture fixture) {
        ItemPortRouting routing = routing(
            fixture.definitions(),
            new ItemPortRoute(List.of(), List.of(), List.of()),
            Set.of(DISABLED),
            DISABLED
        );
        return new ItemPortHandler(
            LEFT,
            new FixedPortPolicy<ItemPortId, ItemPortMode>(Map.of(LEFT, DISABLED), DISABLED, id -> true),
            routing,
            fixture.storage()
        );
    }

    private static void assertContents(
        ResourceHandler<ItemResource> handler,
        int index,
        ItemResource resource,
        int amount
    )
    {
        assertAll(
            () -> assertEquals(resource, handler.getResource(index)),
            () -> assertEquals(amount, handler.getAmountAsLong(index)),
            () -> assertEquals(amount, handler.getAmountAsInt(index))
        );
    }

    // IPH-01
    @Test
    void shouldRejectNullConstructorArguments() {
        Fixture f = fixture(INPUT);
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortHandler(null, f.policy(), f.routing(), f.storage())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortHandler(LEFT, null, f.routing(), f.storage())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortHandler(LEFT, f.policy(), null, f.storage())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new ItemPortHandler(LEFT, f.policy(), f.routing(), null)
            )
        );
    }

    // IPH-01
    @Test
    void shouldRejectMissingRouteAndMissingStorageSlot() {
        Fixture f = fixture(INPUT);
        MachineItemStorage incomplete = new MachineItemStorage(
            f.definitions().subList(0, 4),
            () -> {
            }
        );
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortHandler(MISSING, f.policy(), f.routing(), f.storage())
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ItemPortHandler(LEFT, f.policy(), f.routing(), incomplete)
            )
        );
    }

    // IPH-01, IPH-21, IPH-22
    @Test
    void shouldAcceptEmptyRegisteredRouteAndPreserveAggregateContract() {
        Fixture f = fixture(INPUT);
        ItemPortHandler handler = emptyHandler(f);
        assertAll(
            () -> assertEquals(0, handler.size()),
            () -> assertEquals(0, handler.insert(coal(), 5, null)),
            () -> assertEquals(0, handler.extract(coal(), 5, null)),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> handler.insert(ItemResource.EMPTY, 0, null)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> handler.extract(ItemResource.EMPTY, 0, null)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> handler.insert(coal(), -1, null)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> handler.extract(coal(), -1, null)
            ),
            () -> assertThrows(IndexOutOfBoundsException.class, () -> handler.getResource(0))
        );
        assertEquals(0, f.notifications().get());
        assertEquals(0, f.filterChecks().get());
    }

    // IPH-02
    @Test
    void shouldNotEvaluatePolicyOrFiltersDuringConstruction() {
        Fixture f = fixture(INPUT);
        f.storage().set(3, namedCoal(), 3);
        f.notifications().set(0);
        RuntimeException failure = new IllegalStateException("Unexpected evaluation");
        f.filterFailure().set(failure);
        f.modeFailure().set(failure);
        f.availabilityFailure().set(failure);
        ItemPortHandler handler = new ItemPortHandler(LEFT, f.policy(), f.routing(), f.storage());
        assertAll(
            () -> assertEquals(4, handler.size()),
            () -> assertEquals(0, f.filterChecks().get()),
            () -> assertEquals(0, f.modeChecks().get()),
            () -> assertEquals(0, f.availabilityChecks().get()),
            () -> assertEquals(0, f.notifications().get())
        );
        assertContents(f.storage(), 3, namedCoal(), 3);
    }

    // IPH-03, IPH-04, IPH-05, IPH-07
    @Test
    void shouldKeepFixedExternalIndicesAndReadActualContentsInAllModes() {
        Fixture f = fixture(INPUT);
        f.storage().set(0, iron(), 7);
        f.storage().set(1, iron(), 22);
        f.storage().set(2, namedCoal(), 5);
        f.storage().set(3, coal(), 3);
        f.notifications().set(0);
        for (ItemPortMode mode : ItemPortMode.values()) {
            f.mode().set(mode);
            for (boolean available : new boolean[]{true, false}) {
                f.available().set(available);
                assertEquals(4, f.handler().size());
                assertContents(f.handler(), 0, coal(), 3);
                assertContents(f.handler(), 1, namedCoal(), 5);
                assertContents(f.handler(), 2, iron(), 7);
                assertContents(f.handler(), 3, ItemResource.EMPTY, 0);
            }
        }
        f.storage().set(3, ItemResource.EMPTY, 0);
        f.storage().set(4, iron(), 9);
        assertEquals(4, f.handler().size());
        assertContents(f.handler(), 0, ItemResource.EMPTY, 0);
        assertContents(f.handler(), 3, iron(), 9);
        assertEquals(0, f.modeChecks().get());
        assertEquals(0, f.availabilityChecks().get());
        assertEquals(0, f.filterChecks().get());
    }

    // IPH-06, IPH-07, IPH-08
    @Test
    void shouldDelegateCapacityAndValidityIndependentlyOfPolicy() {
        Fixture f = fixture(DISABLED);
        f.availabilityFailure().set(new IllegalStateException("Policy must not be read"));
        f.modeFailure().set(new IllegalStateException("Mode must not be read"));
        int[] capacities = {4, 8, 16, 12};
        for (int index = 0; index < capacities.length; index++) {
            assertEquals(capacities[index], f.handler().getCapacityAsLong(index, coal()));
            assertEquals(
                capacities[index],
                f.handler().getCapacityAsInt(index, ItemResource.EMPTY)
            );
            assertTrue(f.handler().isValid(index, coal()));
            assertFalse(f.handler().isValid(index, ItemResource.EMPTY));
        }
        f.accepted().set(false);
        assertEquals(0, f.handler().getCapacityAsLong(0, coal()));
        assertFalse(f.handler().isValid(0, coal()));
        assertEquals(4, f.handler().getCapacityAsLong(0, ItemResource.EMPTY));
        f.accepted().set(true);
        assertTrue(f.handler().isValid(0, coal()));
        assertEquals(0, f.modeChecks().get());
        assertEquals(0, f.availabilityChecks().get());
    }

    // IPH-08, IPH-17
    @Test
    void shouldPropagateLiveFilterExceptionsFromReadsAndInsertion() {
        Fixture f = fixture(INPUT);
        RuntimeException failure = new IllegalStateException("Filter failed");
        f.filterFailure().set(failure);
        assertSame(
            failure,
            assertThrows(IllegalStateException.class, () -> f.handler().isValid(0, coal()))
        );
        assertSame(
            failure,
            assertThrows(
                IllegalStateException.class,
                () -> f.handler().getCapacityAsLong(0, coal())
            )
        );
        try (Transaction tx = Transaction.openRoot()) {
            assertSame(
                failure,
                assertThrows(
                    IllegalStateException.class,
                    () -> f.handler().insert(0, coal(), 1, tx)
                )
            );
        }
        assertContents(f.storage(), 3, ItemResource.EMPTY, 0);
        assertEquals(0, f.notifications().get());
    }

    // IPH-09
    @Test
    void shouldRejectInvalidExternalIndicesInAllIndexedMethods() {
        Fixture f = fixture(DISABLED);
        try (Transaction tx = Transaction.openRoot()) {
            for (int index : new int[]{-1, 4, Integer.MAX_VALUE}) {
                assertAll(
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().getResource(index)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().getAmountAsLong(index)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().getAmountAsInt(index)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().getCapacityAsLong(index, coal())
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().getCapacityAsInt(index, coal())
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().isValid(index, coal())
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().insert(index, coal(), 0, tx)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler().extract(index, coal(), 1, tx)
                    )
                );
            }
        }
        assertEquals(0, f.availabilityChecks().get());
        assertEquals(0, f.filterChecks().get());
    }

    // IPH-06, IPH-10
    @Test
    void shouldRejectNullAndInvalidTransferArgumentsBeforePolicyChecks() {
        Fixture f = fixture(DISABLED);
        assertThrows(NullPointerException.class, () -> f.handler().isValid(0, null));
        assertThrows(NullPointerException.class, () -> f.handler().getCapacityAsLong(0, null));
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().insert(0, null, 0, tx)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().extract(0, null, 0, tx)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().insert(0, coal(), 0, null)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().extract(0, coal(), 0, null)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().insert(0, ItemResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().extract(0, ItemResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().insert(0, coal(), -1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().extract(0, coal(), -1, tx)
                )
            );
        }
        assertEquals(0, f.modeChecks().get());
        assertEquals(0, f.availabilityChecks().get());
        assertEquals(0, f.filterChecks().get());
    }

    // IPH-11, IPH-22
    @Test
    void shouldReturnZeroWithoutPolicyOrStorageEvaluationForZeroAmount() {
        Fixture f = fixture(INPUT);
        f.storage().set(2, coal(), 5);
        f.notifications().set(0);
        RuntimeException failure = new IllegalStateException("Unexpected evaluation");
        f.modeFailure().set(failure);
        f.availabilityFailure().set(failure);
        f.filterFailure().set(failure);
        try (Transaction tx = Transaction.openRoot()) {
            for (int index = 0; index < f.handler().size(); index++) {
                assertEquals(0, f.handler().insert(index, coal(), 0, tx));
                assertEquals(0, f.handler().extract(index, coal(), 0, tx));
            }
            assertEquals(0, f.handler().insert(coal(), 0, tx));
            assertEquals(0, f.handler().extract(coal(), 0, tx));
            tx.commit();
        }
        assertContents(f.storage(), 2, coal(), 5);
        assertEquals(0, f.modeChecks().get());
        assertEquals(0, f.availabilityChecks().get());
        assertEquals(0, f.filterChecks().get());
        assertEquals(0, f.notifications().get());
    }

    // IPH-12, IPH-14, IPH-15, IPH-18
    @Test
    void shouldInsertOnlyIntoInputRouteInAvailableInputMode() {
        for (ItemPortMode mode : ItemPortMode.values()) {
            Fixture f = fixture(mode);
            try (Transaction tx = Transaction.openRoot()) {
                for (int index = 0; index < f.handler().size(); index++) {
                    int expected = mode == INPUT && index < 2 ? 1 : 0;
                    assertEquals(expected, f.handler().insert(index, coal(), 1, tx));
                }
                assertEquals(4, f.availabilityChecks().get());
                assertEquals(4, f.modeChecks().get());
                assertEquals(mode == INPUT ? 2 : 0, f.filterChecks().get());
                assertEquals(0, f.notifications().get());
                tx.commit();
            }
            assertContents(
                f.storage(),
                3,
                mode == INPUT ? coal() : ItemResource.EMPTY,
                mode == INPUT ? 1 : 0
            );
            assertContents(
                f.storage(),
                2,
                mode == INPUT ? coal() : ItemResource.EMPTY,
                mode == INPUT ? 1 : 0
            );
            assertContents(f.storage(), 0, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 1, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 4, ItemResource.EMPTY, 0);
            assertEquals(mode == INPUT ? 2 : 0, f.notifications().get());
        }
    }

    // IPH-13, IPH-14, IPH-15
    @Test
    void shouldExtractOnlyFromMatchingOutputOrServiceRoute() {
        for (ItemPortMode mode : ItemPortMode.values()) {
            Fixture f = fixture(mode);
            for (int index = 0; index < f.storage().size(); index++) {
                f.storage().set(index, coal(), 3);
            }
            f.notifications().set(0);
            f.accepted().set(false);
            try (Transaction tx = Transaction.openRoot()) {
                for (int index = 0; index < f.handler().size(); index++) {
                    boolean allowed = mode == OUTPUT && index == 2 ||
                        mode == SERVICE && (index == 1 || index == 3);
                    assertEquals(allowed ? 1 : 0, f.handler().extract(index, coal(), 1, tx));
                }
                assertEquals(4, f.availabilityChecks().get());
                assertEquals(4, f.modeChecks().get());
                assertEquals(0, f.filterChecks().get());
                tx.commit();
            }
            assertContents(f.storage(), 0, coal(), mode == OUTPUT ? 2 : 3);
            assertContents(f.storage(), 1, coal(), 3);
            assertContents(f.storage(), 2, coal(), mode == SERVICE ? 2 : 3);
            assertContents(f.storage(), 3, coal(), 3);
            assertContents(f.storage(), 4, coal(), mode == SERVICE ? 2 : 3);
            assertEquals(mode == SERVICE ? 2 : mode == OUTPUT ? 1 : 0, f.notifications().get());
        }
    }

    // IPH-14, IPH-15, IPH-16
    @Test
    void shouldShortCircuitUnavailablePortAndObserveChangesWithoutRecreation() {
        Fixture f = fixture(INPUT);
        f.available().set(false);
        f.modeFailure().set(new IllegalStateException("Mode must not be read"));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, f.handler().insert(1, coal(), 2, tx));
            assertEquals(0, f.handler().extract(1, coal(), 2, tx));
            assertEquals(2, f.availabilityChecks().get());
            assertEquals(0, f.modeChecks().get());
            assertEquals(0, f.filterChecks().get());
            f.available().set(true);
            f.modeFailure().set(null);
            assertEquals(2, f.handler().insert(1, coal(), 2, tx));
            f.mode().set(SERVICE);
            assertEquals(0, f.handler().insert(1, coal(), 2, tx));
            assertEquals(1, f.handler().extract(1, coal(), 1, tx));
            f.available().set(false);
            assertEquals(0, f.handler().extract(1, coal(), 1, tx));
            f.available().set(true);
            f.mode().set(DISABLED);
            assertEquals(0, f.handler().extract(1, coal(), 1, tx));
            assertEquals(7, f.availabilityChecks().get());
            assertEquals(4, f.modeChecks().get());
            assertEquals(1, f.filterChecks().get());
            assertContents(f.handler(), 1, coal(), 1);
            tx.commit();
        }
        assertContents(f.storage(), 2, coal(), 1);
        assertEquals(1, f.notifications().get());
    }

    // IPH-14
    @Test
    void shouldBlockUnknownPortAndMissingOrDisallowedEffectiveMode() {
        Fixture f = fixture(INPUT);
        f.storage().set(2, coal(), 4);
        AtomicReference<ItemPortMode> mode = new AtomicReference<>();
        ItemPortRoute route = new ItemPortRoute(List.of(COAL), List.of(), List.of());
        Set<ItemPortMode> modes = Set.of(INPUT, DISABLED);
        ItemPortRouting routing = routing(f.definitions(), route, modes, INPUT);
        ItemPortHandler unknown = new ItemPortHandler(
            LEFT,
            new ConfigurablePortPolicy<ItemPortId, ItemPortMode>(Map.of(), DISABLED, id -> INPUT, id -> true),
            routing,
            f.storage()
        );
        ItemPortHandler invalid = new ItemPortHandler(
            LEFT,
            new ConfigurablePortPolicy<ItemPortId, ItemPortMode>(
                Map.of(LEFT, modes), DISABLED, id -> mode.get(), id -> true
            ),
            routing,
            f.storage()
        );
        f.notifications().set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, unknown.insert(0, coal(), 1, tx));
            assertEquals(0, unknown.extract(0, coal(), 1, tx));
            assertEquals(0, invalid.insert(0, coal(), 1, tx));
            assertEquals(0, invalid.extract(0, coal(), 1, tx));
            mode.set(SERVICE);
            assertEquals(0, invalid.insert(0, coal(), 1, tx));
            assertEquals(0, invalid.extract(0, coal(), 1, tx));
            tx.commit();
        }
        assertContents(f.storage(), 2, coal(), 4);
        assertEquals(0, f.filterChecks().get());
        assertEquals(0, f.notifications().get());
    }

    // IPH-17
    @Test
    void shouldPropagatePolicyExceptionsWithoutChangingStorage() {
        Fixture f = fixture(INPUT);
        RuntimeException failure = new IllegalStateException("Policy failed");
        try (Transaction tx = Transaction.openRoot()) {
            f.availabilityFailure().set(failure);
            assertSame(
                failure,
                assertThrows(
                    IllegalStateException.class,
                    () -> f.handler().insert(0, coal(), 1, tx)
                )
            );
            assertSame(
                failure,
                assertThrows(
                    IllegalStateException.class,
                    () -> f.handler().extract(0, coal(), 1, tx)
                )
            );
            assertEquals(0, f.modeChecks().get());
            f.availabilityFailure().set(null);
            f.modeFailure().set(failure);
            assertSame(
                failure,
                assertThrows(
                    IllegalStateException.class,
                    () -> f.handler().insert(0, coal(), 1, tx)
                )
            );
            assertSame(
                failure,
                assertThrows(
                    IllegalStateException.class,
                    () -> f.handler().extract(0, coal(), 1, tx)
                )
            );
            tx.commit();
        }
        assertContents(f.storage(), 3, ItemResource.EMPTY, 0);
        assertEquals(0, f.filterChecks().get());
        assertEquals(0, f.notifications().get());
    }

    // IPH-18, IPH-19, IPH-23
    @Test
    void shouldPreserveComponentsPartialResultsAndTransactionContext() {
        Fixture f = fixture(INPUT);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, f.handler().insert(0, namedCoal(), 9, tx));
            assertContents(f.storage(), 3, namedCoal(), 4);
            assertContents(f.handler(), 0, namedCoal(), 4);
            assertEquals(0, f.handler().insert(0, coal(), 1, tx));
            assertEquals(0, f.notifications().get());
            tx.commit();
        }
        assertEquals(1, f.notifications().get());
        f.storage().set(2, namedCoal(), 5);
        f.notifications().set(0);
        f.mode().set(SERVICE);
        f.accepted().set(false);
        f.filterChecks().set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, f.handler().extract(1, coal(), 5, tx));
            assertEquals(5, f.handler().extract(1, namedCoal(), 9, tx));
            assertContents(f.storage(), 2, ItemResource.EMPTY, 0);
            assertEquals(0, f.filterChecks().get());
            assertEquals(0, f.notifications().get());
        }
        assertContents(f.storage(), 2, namedCoal(), 5);
        assertEquals(0, f.notifications().get());
    }

    // IPH-19
    @Test
    void shouldLetStorageEnforceFilterStackLimitAndCompatibility() {
        Fixture f = fixture(INPUT);
        ItemResource limited = coal().with(DataComponents.MAX_STACK_SIZE, 2);
        try (Transaction tx = Transaction.openRoot()) {
            f.accepted().set(false);
            assertEquals(0, f.handler().insert(1, limited, 1, tx));
            f.accepted().set(true);
            assertEquals(2, f.handler().insert(1, limited, 7, tx));
            assertEquals(0, f.handler().insert(1, limited, 1, tx));
            assertEquals(0, f.handler().insert(1, coal(), 1, tx));
            assertContents(f.storage(), 2, limited, 2);
            tx.commit();
        }
        assertEquals(1, f.notifications().get());
    }

    // IPH-20, IPH-21
    @Test
    void shouldAggregateInsertionInExternalOrderAndStopWhenSatisfied() {
        Fixture f = fixture(INPUT);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(6, f.handler().insert(coal(), 6, tx));
            assertContents(f.storage(), 3, coal(), 4);
            assertContents(f.storage(), 2, coal(), 2);
            assertEquals(2, f.modeChecks().get());
            assertEquals(2, f.filterChecks().get());
            assertEquals(6, f.handler().insert(coal(), 20, tx));
            assertEquals(0, f.handler().insert(coal(), 1, tx));
            assertContents(f.storage(), 2, coal(), 8);
            assertContents(f.storage(), 0, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 1, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 4, ItemResource.EMPTY, 0);
            tx.commit();
        }
        assertEquals(2, f.notifications().get());
    }

    // IPH-20, IPH-21
    @Test
    void shouldAggregateServiceExtractionInStableExternalOrderNotServiceListOrder() {
        Fixture f = fixture(SERVICE);
        for (int index = 0; index < f.storage().size(); index++) {
            f.storage().set(index, coal(), 3);
        }
        f.notifications().set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(2, f.handler().extract(coal(), 2, tx));
            assertContents(f.storage(), 2, coal(), 1);
            assertContents(f.storage(), 4, coal(), 3);
            assertEquals(2, f.modeChecks().get());
            assertEquals(4, f.handler().extract(coal(), 10, tx));
            assertEquals(0, f.handler().extract(coal(), 1, tx));
            assertContents(f.storage(), 2, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 4, ItemResource.EMPTY, 0);
            assertContents(f.storage(), 0, coal(), 3);
            assertContents(f.storage(), 1, coal(), 3);
            assertContents(f.storage(), 3, coal(), 3);
            assertEquals(0, f.filterChecks().get());
            tx.commit();
        }
        assertEquals(2, f.notifications().get());
    }

    // IPH-20, IPH-21
    @Test
    void shouldAggregateOutputExtractionWithoutAccessingOtherSlots() {
        Fixture f = fixture(OUTPUT);
        for (int index = 0; index < f.storage().size(); index++) {
            f.storage().set(index, coal(), 3);
        }
        f.notifications().set(0);
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(2, f.handler().extract(coal(), 2, tx));
            assertEquals(3, f.modeChecks().get());
            assertEquals(1, f.handler().extract(coal(), 9, tx));
            assertEquals(0, f.handler().insert(coal(), 1, tx));
            tx.commit();
        }
        assertContents(f.storage(), 0, ItemResource.EMPTY, 0);
        for (int index = 1; index < f.storage().size(); index++) {
            assertContents(f.storage(), index, coal(), 3);
        }
        assertEquals(1, f.notifications().get());
    }

    // IPH-22
    @Test
    void shouldPreserveAggregateArgumentValidationForNonEmptyHandler() {
        Fixture f = fixture(DISABLED);
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().insert(ItemResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().extract(ItemResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().insert(coal(), -1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler().extract(coal(), -1, tx)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().insert(coal(), 1, null)
                ),
                () -> assertThrows(
                    NullPointerException.class,
                    () -> f.handler().extract(coal(), 1, null)
                )
            );
        }
        assertEquals(0, f.modeChecks().get());
        assertEquals(0, f.availabilityChecks().get());
        assertEquals(0, f.notifications().get());
    }

    // IPH-23
    @Test
    void shouldRollbackRootChangesIncludingCommittedChild() {
        Fixture f = fixture(INPUT);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(3, f.handler().insert(0, coal(), 3, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(2, f.handler().insert(1, coal(), 2, child));
                child.commit();
            }
            assertContents(f.handler(), 0, coal(), 3);
            assertContents(f.handler(), 1, coal(), 2);
            assertEquals(0, f.notifications().get());
        }
        assertContents(f.storage(), 3, ItemResource.EMPTY, 0);
        assertContents(f.storage(), 2, ItemResource.EMPTY, 0);
        assertEquals(0, f.notifications().get());
    }

    // IPH-23
    @Test
    void shouldCommitRootAndChildChangesWithOneNotificationPerChangedSlot() {
        Fixture f = fixture(INPUT);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(2, f.handler().insert(0, coal(), 2, root));
            try (Transaction child = Transaction.open(root)) {
                assertEquals(1, f.handler().insert(0, coal(), 1, child));
                assertEquals(2, f.handler().insert(1, coal(), 2, child));
                child.commit();
            }
            f.mode().set(SERVICE);
            assertEquals(1, f.handler().extract(1, coal(), 1, root));
            assertContents(f.storage(), 3, coal(), 3);
            assertContents(f.storage(), 2, coal(), 1);
            assertEquals(0, f.notifications().get());
            root.commit();
        }
        assertContents(f.storage(), 3, coal(), 3);
        assertContents(f.storage(), 2, coal(), 1);
        assertEquals(2, f.notifications().get());
    }

    // IPH-23
    @Test
    void shouldRollbackOnlyChildExtractionWhenRootCommits() {
        Fixture f = fixture(INPUT);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(5, f.handler().insert(1, coal(), 5, root));
            f.mode().set(SERVICE);
            try (Transaction child = Transaction.open(root)) {
                assertEquals(3, f.handler().extract(1, coal(), 3, child));
                assertContents(f.handler(), 1, coal(), 2);
            }
            assertContents(f.handler(), 1, coal(), 5);
            assertEquals(0, f.notifications().get());
            root.commit();
        }
        assertContents(f.storage(), 2, coal(), 5);
        assertEquals(1, f.notifications().get());
    }

    // IPH-24: configuration from Coal specification; not a concrete owner integration test.
    @Test
    void shouldShareOneFuelSlotAcrossFiveCoalGeneratorLogicalPorts() {
        ItemSlotId fuel = new ItemSlotId("fuel");
        AtomicInteger notifications = new AtomicInteger();
        List<ItemSlotDefinition> definitions = List.of(slot(
            fuel,
            ItemSlotRole.INPUT,
            64,
            resource -> true
        ));
        MachineItemStorage storage = new MachineItemStorage(
            definitions,
            notifications::incrementAndGet
        );
        Set<ItemPortMode> modes = Set.of(INPUT, SERVICE, DISABLED);
        ItemPortRoute route = new ItemPortRoute(List.of(fuel), List.of(), List.of(fuel));
        Map<ItemPortId, ItemPortRoute> routes = new HashMap<>();
        List<PortRule<ItemPortId, ItemPortMode>> portRules = new ArrayList<>();
        Map<ItemPortId, ItemPortMode> currentModes = new HashMap<>();
        for (String side : List.of("back", "left", "right", "top", "bottom")) {
            ItemPortId id = new ItemPortId("coal_generator." + side);
            ItemPortMode mode = side.equals("top") ? INPUT : DISABLED;
            routes.put(id, route);
            portRules.add(new PortRule<>(id, mode, modes));
            currentModes.put(id, mode);
        }
        PortRules<ItemPortId, ItemPortMode> rules = new PortRules<>(
            PortRules.ConfigurationType.CONFIGURABLE,
            portRules
        );
        ItemPortRouting routing = new ItemPortRouting(routes, definitions, rules);
        PortPolicy<ItemPortId, ItemPortMode> policy = new ConfigurablePortPolicy<>(
            rules.allowedModes(),
            DISABLED,
            currentModes::get,
            id -> true
        );
        Map<ItemPortId, ItemPortHandler> handlers = new HashMap<>();
        for (ItemPortId id : rules.portIds()) {
            handlers.put(id, new ItemPortHandler(id, policy, routing, storage));
        }
        ItemPortId top = new ItemPortId("coal_generator.top");
        ItemPortId left = new ItemPortId("coal_generator.left");
        assertEquals(5, handlers.size());
        assertFalse(routing.hasRoute(new ItemPortId("coal_generator.front")));
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(7, handlers.get(top).insert(0, namedCoal(), 7, tx));
            for (ItemPortHandler handler : handlers.values()) {
                assertEquals(1, handler.size());
                assertContents(handler, 0, namedCoal(), 7);
            }
            assertEquals(0, handlers.get(left).extract(0, namedCoal(), 2, tx));
            currentModes.put(left, SERVICE);
            assertEquals(2, handlers.get(left).extract(0, namedCoal(), 2, tx));
            currentModes.put(top, DISABLED);
            assertEquals(0, handlers.get(top).insert(0, namedCoal(), 1, tx));
            for (ItemPortHandler handler : handlers.values()) {
                assertEquals(1, handler.size());
                assertContents(handler, 0, namedCoal(), 5);
            }
            tx.commit();
        }
        assertContents(storage, 0, namedCoal(), 5);
        assertEquals(1, notifications.get());
    }
}
