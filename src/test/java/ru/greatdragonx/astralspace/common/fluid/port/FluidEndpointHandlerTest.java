package ru.greatdragonx.astralspace.common.fluid.port;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankRole;
import ru.greatdragonx.astralspace.common.fluid.storage.MachineFluidStorage;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.ResourceEndpointHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode.*;

class FluidEndpointHandlerTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    @Test
    void shouldRejectNullDependenciesWithoutCallingThem() {
        Fixture f = new Fixture();
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ResourceEndpointHandler<>(null, f.validity, FluidResource.EMPTY)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ResourceEndpointHandler<>(f.delegate, null, FluidResource.EMPTY)
            )
        );
        f.assertNoInteractions();
    }

    @Test
    void shouldNotAccessDependenciesDuringConstruction() {
        Fixture f = new Fixture();
        f.assertNoInteractions();
    }

    @Test
    void shouldDelegateAllReadMethodsWithExactArgumentsAndResults() {
        Fixture f = new Fixture();
        FluidResource hint = namedLava();
        assertEquals(3, f.handler.size());
        assertSame(f.delegate.resource, f.handler.getResource(2));
        assertEquals(7L, f.handler.getAmountAsLong(1));
        assertEquals(19L, f.handler.getCapacityAsLong(2, hint));
        assertTrue(f.handler.isValid(1, hint));
        f.delegate.accepted = false;
        FluidResource rejected = FluidResource.of(Fluids.WATER);
        assertFalse(f.handler.isValid(0, rejected));
        assertEquals(6, f.validity.calls);
        assertEquals(
            List.of("size", "resource", "amount", "capacity", "valid", "valid"),
            f.delegate.operations
        );
        assertEquals(List.of(2, 1, 2, 1, 0), f.delegate.indices);
        assertSame(hint, f.delegate.hints.get(0));
        assertSame(hint, f.delegate.hints.get(1));
        assertSame(rejected, f.delegate.hints.get(2));
    }

    @Test
    void shouldUseInheritedIntMethodsAndReadLiveValues() {
        Fixture f = new Fixture();
        assertEquals(7, f.handler.getAmountAsInt(2));
        f.delegate.amount = 12L;
        assertEquals(12, f.handler.getAmountAsInt(2));
        assertEquals(19, f.handler.getCapacityAsInt(1, FluidResource.EMPTY));
        f.delegate.capacity = 25L;
        assertEquals(25, f.handler.getCapacityAsInt(1, FluidResource.EMPTY));
        assertEquals(List.of("amount", "amount", "capacity", "capacity"), f.delegate.operations);
        assertEquals(List.of(2, 2, 1, 1), f.delegate.indices);
        assertEquals(4, f.validity.calls);
    }

    @Test
    void shouldDelegateIndexedInsertWithExactArgumentsAndPartialResult() {
        Fixture f = new Fixture();
        FluidResource resource = namedLava();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, f.handler.insert(2, resource, 9, tx));
            assertTransfer(f.delegate.transfers.getFirst(), "insert", 2, resource, 9, tx);
        }
        assertEquals(List.of("insert"), f.delegate.operations);
        assertEquals(1, f.validity.calls);
    }

    @Test
    void shouldDelegateIndexedExtractWithExactArgumentsAndPartialResult() {
        Fixture f = new Fixture();
        FluidResource resource = namedLava();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(3, f.handler.extract(1, resource, 8, tx));
            assertTransfer(f.delegate.transfers.getFirst(), "extract", 1, resource, 8, tx);
        }
        assertEquals(List.of("extract"), f.delegate.operations);
        assertEquals(1, f.validity.calls);
    }

    @Test
    void shouldReturnNeutralValuesForPreviouslyExposedAndInvalidIndices() {
        Fixture f = new Fixture();
        assertEquals(3, f.handler.size());
        assertSame(f.delegate.resource, f.handler.getResource(2));
        f.validity.valid = false;
        assertEquals(0, f.handler.size());
        try (Transaction tx = Transaction.openRoot()) {
            for (int index : new int[]{2, -1, 100}) {
                assertSame(FluidResource.EMPTY, f.handler.getResource(index));
                assertEquals(0L, f.handler.getAmountAsLong(index));
                assertEquals(0L, f.handler.getCapacityAsLong(index, FluidResource.EMPTY));
                assertFalse(f.handler.isValid(index, lava()));
                assertEquals(0, f.handler.insert(index, lava(), 5, tx));
                assertEquals(0, f.handler.extract(index, lava(), 5, tx));
            }
        }
        assertEquals(0, f.handler.getAmountAsInt(2));
        assertEquals(0, f.handler.getCapacityAsInt(2, lava()));
        assertEquals(List.of("size", "resource"), f.delegate.operations);
        assertEquals(23, f.validity.calls);
    }

    @Test
    void shouldRestoreAllOperationsWhenLiveValidityBecomesTrueAgain() {
        Fixture f = new Fixture();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(2, f.handler.insert(0, lava(), 5, tx));
            f.validity.valid = false;
            assertEquals(0, f.handler.size());
            assertEquals(0, f.handler.extract(0, lava(), 5, tx));
            f.validity.valid = true;
            assertEquals(3, f.handler.size());
            assertSame(f.delegate.resource, f.handler.getResource(0));
            assertEquals(2, f.handler.extract(0, lava(), 5, tx));
        }
        assertEquals(List.of("insert", "size", "resource", "extract"), f.delegate.operations);
        assertEquals(6, f.validity.calls);
    }

    @Test
    void shouldPropagateValidityFailureWithoutDelegating() {
        Fixture f = new Fixture();
        RuntimeException failure = new IllegalStateException("Validity failure");
        f.validity.failure = failure;
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, f.handler::size)
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.getResource(1))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.getAmountAsLong(1))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.getCapacityAsLong(1, lava())
                    )
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.isValid(1, lava()))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.insert(1, lava(), 1, tx)
                    )
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.extract(1, lava(), 1, tx)
                    )
                )
            );
        }
        assertEquals(7, f.validity.calls);
        assertTrue(f.delegate.operations.isEmpty());
    }

    @Test
    void shouldPropagateDelegateFailureWithoutRetrying() {
        Fixture f = new Fixture();
        RuntimeException failure = new IllegalStateException("Delegate failure");
        f.delegate.failure = failure;
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, f.handler::size)
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.getResource(1))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.getAmountAsLong(1))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.getCapacityAsLong(1, lava())
                    )
                ),
                () -> assertSame(
                    failure,
                    assertThrows(IllegalStateException.class, () -> f.handler.isValid(1, lava()))
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.insert(1, lava(), 1, tx)
                    )
                ),
                () -> assertSame(
                    failure,
                    assertThrows(
                        IllegalStateException.class,
                        () -> f.handler.extract(1, lava(), 1, tx)
                    )
                )
            );
        }
        assertEquals(7, f.validity.calls);
        assertEquals(
            List.of("size", "resource", "amount", "capacity", "valid", "insert", "extract"),
            f.delegate.operations
        );
    }

    @Test
    void shouldRejectNullReadResourceBeforeCheckingValidity() {
        Fixture f = new Fixture();
        for (boolean valid : new boolean[]{true, false}) {
            f.validity.valid = valid;
            assertThrows(NullPointerException.class, () -> f.handler.getCapacityAsLong(-1, null));
            assertThrows(NullPointerException.class, () -> f.handler.isValid(-1, null));
        }
        f.assertNoInteractions();
    }

    @Test
    void shouldRejectInvalidIndexedTransferArgumentsBeforeCheckingValidity() {
        Fixture f = new Fixture();
        try (Transaction tx = Transaction.openRoot()) {
            for (boolean valid : new boolean[]{true, false}) {
                f.validity.valid = valid;
                for (int amount : new int[]{0, 1}) {
                    assertAll(
                        () -> assertThrows(
                            NullPointerException.class,
                            () -> f.handler.insert(1, null, amount, tx)
                        ), () -> assertThrows(
                            NullPointerException.class,
                            () -> f.handler.extract(1, null, amount, tx)
                        ), () -> assertThrows(
                            NullPointerException.class,
                            () -> f.handler.insert(1, lava(), amount, null)
                        ), () -> assertThrows(
                            NullPointerException.class,
                            () -> f.handler.extract(1, lava(), amount, null)
                        ), () -> assertThrows(
                            IllegalArgumentException.class,
                            () -> f.handler.insert(1, FluidResource.EMPTY, amount, tx)
                        ), () -> assertThrows(
                            IllegalArgumentException.class,
                            () -> f.handler.extract(1, FluidResource.EMPTY, amount, tx)
                        )
                    );
                }
                assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.insert(1, lava(), -1, tx)
                );
                assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.extract(1, lava(), -1, tx)
                );
            }
        }
        f.assertNoInteractions();
    }

    @Test
    void shouldIgnoreZeroIndexedTransfersWithoutCheckingValidityOrIndex() {
        Fixture f = new Fixture();
        try (Transaction tx = Transaction.openRoot()) {
            for (boolean valid : new boolean[]{true, false}) {
                f.validity.valid = valid;
                for (int index : new int[]{0, -1, 100}) {
                    assertEquals(0, f.handler.insert(index, lava(), 0, tx));
                    assertEquals(0, f.handler.extract(index, lava(), 0, tx));
                }
            }
        }
        f.assertNoInteractions();
    }

    @Test
    void shouldLeaveInvalidIndexHandlingToDelegateWhenValid() {
        Fixture f = new Fixture();
        try (Transaction tx = Transaction.openRoot()) {
            for (int index : new int[]{-1, 3}) {
                assertAll(
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.getResource(index)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.getAmountAsLong(index)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.getCapacityAsLong(index, lava())
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.isValid(index, lava())
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.insert(index, lava(), 1, tx)
                    ),
                    () -> assertThrows(
                        IndexOutOfBoundsException.class,
                        () -> f.handler.extract(index, lava(), 1, tx)
                    )
                );
            }
        }
        assertEquals(12, f.validity.calls);
        assertEquals(12, f.delegate.operations.size());
        assertEquals(List.of(-1, -1, -1, -1, -1, -1, 3, 3, 3, 3, 3, 3), f.delegate.indices);
    }

    @Test
    void shouldAggregateInsertionInIndexOrderWithRemainingAmountAndSameTransaction() {
        Fixture f = new Fixture();
        FluidResource resource = namedLava();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(6, f.handler.insert(resource, 6, tx));
            assertEquals(3, f.delegate.transfers.size());
            assertTransfer(f.delegate.transfers.get(0), "insert", 0, resource, 6, tx);
            assertTransfer(f.delegate.transfers.get(1), "insert", 1, resource, 4, tx);
            assertTransfer(f.delegate.transfers.get(2), "insert", 2, resource, 1, tx);
        }
        assertEquals(List.of("size", "insert", "insert", "insert"), f.delegate.operations);
        assertEquals(4, f.validity.calls);
    }

    @Test
    void shouldAggregateExtractionAndStopWhenSatisfied() {
        Fixture f = new Fixture();
        FluidResource resource = namedLava();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(4, f.handler.extract(resource, 4, tx));
            assertEquals(2, f.delegate.transfers.size());
            assertTransfer(f.delegate.transfers.get(0), "extract", 0, resource, 4, tx);
            assertTransfer(f.delegate.transfers.get(1), "extract", 1, resource, 2, tx);
        }
        assertEquals(List.of("size", "extract", "extract"), f.delegate.operations);
        assertEquals(3, f.validity.calls);
    }

    @Test
    void shouldReturnPartialAggregateResultWhenAllTanksAreExhausted() {
        for (boolean inserting : new boolean[]{true, false}) {
            Fixture f = new Fixture();
            FluidResource resource = namedLava();
            try (Transaction tx = Transaction.openRoot()) {
                int result = inserting ? f.handler.insert(resource, 20, tx) : f.handler.extract(resource,
                    20,
                    tx
                );
                assertEquals(9, result);
                assertEquals(3, f.delegate.transfers.size());
                String operation = inserting ? "insert" : "extract";
                assertTransfer(f.delegate.transfers.get(0), operation, 0, resource, 20, tx);
                assertTransfer(f.delegate.transfers.get(1), operation, 1, resource, 18, tx);
                assertTransfer(f.delegate.transfers.get(2), operation, 2, resource, 15, tx);
            }
            assertEquals(4, f.validity.calls);
        }
    }

    @Test
    void shouldRecheckValidityDuringAggregateTransfersInsteadOfCallingDelegateAggregate() {
        for (boolean inserting : new boolean[]{true, false}) {
            Fixture f = new Fixture();
            f.delegate.afterTransfer = () -> f.validity.valid = false;
            FluidResource resource = namedLava();
            try (Transaction tx = Transaction.openRoot()) {
                int result = inserting ? f.handler.insert(resource, 20, tx) : f.handler.extract(resource,
                    20,
                    tx
                );
                assertEquals(2, result);
                assertEquals(1, f.delegate.transfers.size());
                assertTransfer(
                    f.delegate.transfers.getFirst(),
                    inserting ? "insert" : "extract",
                    0,
                    resource,
                    20,
                    tx
                );
            }
            assertEquals(4, f.validity.calls);
            assertEquals(List.of("size", inserting ? "insert" : "extract"), f.delegate.operations);
        }
    }

    @Test
    void shouldValidateAggregateResourceAndAmountBeforeCheckingEmptyEndpointSize() {
        Fixture f = new Fixture();
        f.validity.valid = false;
        try (Transaction tx = Transaction.openRoot()) {
            assertAll(
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.insert(FluidResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.extract(FluidResource.EMPTY, 0, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.insert(lava(), -1, tx)
                ),
                () -> assertThrows(
                    IllegalArgumentException.class,
                    () -> f.handler.extract(lava(), -1, tx)
                )
            );
        }
        f.assertNoInteractions();
    }

    @Test
    void shouldPreserveEmptyAggregateContractWithoutSeparateTransactionValidation() {
        Fixture f = new Fixture();
        f.validity.valid = false;
        assertEquals(0, f.handler.insert(lava(), 1, null));
        assertEquals(0, f.handler.extract(lava(), 1, null));
        assertEquals(2, f.validity.calls);
        assertTrue(f.delegate.operations.isEmpty());
        f.validity.valid = true;
        f.delegate.size = 0;
        assertEquals(0, f.handler.insert(lava(), 1, null));
        assertEquals(0, f.handler.extract(lava(), 1, null));
        assertEquals(4, f.validity.calls);
        assertEquals(List.of("size", "size"), f.delegate.operations);
    }

    @Test
    void shouldRejectNullAggregateTransactionWhenAnIndexedOperationIsReached() {
        Fixture f = new Fixture();
        assertThrows(NullPointerException.class, () -> f.handler.insert(lava(), 1, null));
        assertThrows(NullPointerException.class, () -> f.handler.extract(lava(), 1, null));
        assertEquals(2, f.validity.calls);
        assertEquals(List.of("size", "size"), f.delegate.operations);
    }

    @Test
    void shouldNotifyAboutRealStorageChangesOnlyAtRootCommit() {
        StorageFixture f = storageFixture();
        FluidResource resource = namedLava();
        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(5, f.handler.insert(0, resource, 5, tx));
            f.mode.set(SERVICE);
            assertEquals(2, f.handler.extract(0, resource, 2, tx));
            assertEquals(3L, f.storage.getAmountAsLong(0));
            assertEquals(resource, f.handler.getResource(0));
            assertEquals(0, f.notifications.get());
            tx.commit();
        }
        assertEquals(3L, f.storage.getAmountAsLong(0));
        assertEquals(resource, f.storage.getResource(0));
        assertEquals(1, f.notifications.get());
    }

    @Test
    void shouldRollbackRealStorageInsertionAndExtractionIncludingCommittedChild() {
        StorageFixture f = storageFixture();
        FluidResource resource = namedLava();
        f.storage.set(0, resource, 4);
        f.notifications.set(0);
        try (Transaction root = Transaction.openRoot()) {
            assertEquals(3, f.handler.insert(0, resource, 3, root));
            f.mode.set(SERVICE);
            try (Transaction child = Transaction.open(root)) {
                assertEquals(2, f.handler.extract(0, resource, 2, child));
                child.commit();
            }
            assertEquals(5L, f.handler.getAmountAsLong(0));
            f.validity.set(false);
            assertEquals(0, f.handler.extract(0, resource, 1, root));
            assertEquals(0, f.notifications.get());
        }
        assertEquals(4L, f.storage.getAmountAsLong(0));
        assertEquals(resource, f.storage.getResource(0));
        assertEquals(0, f.notifications.get());
        f.validity.set(true);
        assertEquals(4L, f.handler.getAmountAsLong(0));
    }

    @Test
    void shouldHonorLiveModeWithoutHidingReadsAtPhysicallyValidEndpoint() {
        StorageFixture f = storageFixture();
        FluidResource resource = namedLava();
        f.storage.set(0, resource, 2_000);
        f.notifications.set(0);

        try (Transaction tx = Transaction.openRoot()) {
            f.mode.set(DISABLED);
            assertEquals(1, f.handler.size());
            assertEquals(resource, f.handler.getResource(0));
            assertEquals(2_000L, f.handler.getAmountAsLong(0));
            assertEquals(8_000L, f.handler.getCapacityAsLong(0, resource));
            assertTrue(f.handler.isValid(0, resource));
            assertEquals(0, f.handler.insert(0, resource, 500, tx));
            assertEquals(0, f.handler.extract(0, resource, 500, tx));

            f.mode.set(INPUT);
            assertEquals(500, f.handler.insert(0, resource, 500, tx));
            assertEquals(0, f.handler.extract(0, resource, 500, tx));

            f.mode.set(SERVICE);
            assertEquals(0, f.handler.insert(0, resource, 500, tx));
            assertEquals(500, f.handler.extract(0, resource, 500, tx));
            assertEquals(2_000L, f.handler.getAmountAsLong(0));
            assertEquals(0, f.notifications.get());
        }
        assertEquals(2_000L, f.storage.getAmountAsLong(0));
        assertEquals(0, f.notifications.get());
    }

    @Test
    void shouldPreserveRealFluidCapacityResourceComponentsAndPartialTransfer() {
        StorageFixture f = storageFixture();
        FluidResource resource = namedLava();
        f.storage.set(0, resource, 7_500);
        f.notifications.set(0);

        try (Transaction tx = Transaction.openRoot()) {
            assertEquals(0, f.handler.insert(0, lava(), 500, tx));
            assertEquals(0, f.handler.insert(0, FluidResource.of(Fluids.WATER), 500, tx));
            assertEquals(500, f.handler.insert(0, resource, 1_000, tx));
            assertEquals(8_000L, f.handler.getAmountAsLong(0));
            assertEquals(resource, f.handler.getResource(0));
            f.mode.set(SERVICE);
            assertEquals(0, f.handler.extract(0, lava(), 1_000, tx));
            assertEquals(8_000, f.handler.extract(0, resource, 9_000, tx));
            assertEquals(FluidResource.EMPTY, f.handler.getResource(0));
            assertEquals(0, f.notifications.get());
            tx.commit();
        }
        assertEquals(0L, f.storage.getAmountAsLong(0));
        assertEquals(1, f.notifications.get());
    }

    private static FluidResource lava() {
        return FluidResource.of(Fluids.LAVA);
    }

    private static FluidResource namedLava() {
        return lava().with(DataComponents.CUSTOM_NAME, Component.literal("Fuel"));
    }

    private static void assertTransfer(
        Transfer actual,
        String operation,
        int index,
        FluidResource resource,
        int amount,
        TransactionContext transaction
    )
    {
        assertAll(
            () -> assertEquals(operation, actual.operation()),
            () -> assertEquals(index, actual.index()),
            () -> assertSame(resource, actual.resource()),
            () -> assertEquals(amount, actual.amount()),
            () -> assertSame(transaction, actual.transaction())
        );
    }

    private static final class Fixture {
        final RecordingHandler delegate = new RecordingHandler();
        final RecordingValidity validity = new RecordingValidity();
        final ResourceEndpointHandler<FluidResource> handler = new ResourceEndpointHandler<>(
            delegate,
            validity,
            FluidResource.EMPTY
        );

        void assertNoInteractions() {
            assertEquals(0, validity.calls);
            assertTrue(delegate.operations.isEmpty());
        }
    }

    private static final class RecordingValidity implements BooleanSupplier {
        boolean valid = true;
        int calls;
        RuntimeException failure;

        @Override
        public boolean getAsBoolean() {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return valid;
        }
    }

    private record Transfer(
        String operation,
        int index,
        FluidResource resource,
        int amount,
        TransactionContext transaction
    ) {}

    private static final class RecordingHandler implements ResourceHandler<FluidResource> {
        int size = 3;
        FluidResource resource = namedLava();
        long amount = 7L;
        long capacity = 19L;
        boolean accepted = true;
        RuntimeException failure;
        Runnable afterTransfer = () -> {
        };
        final List<String> operations = new ArrayList<>();
        final List<Integer> indices = new ArrayList<>();
        final List<FluidResource> hints = new ArrayList<>();
        final List<Transfer> transfers = new ArrayList<>();

        @Override
        public int size() {
            operations.add("size");
            checkFailure();
            return size;
        }

        @Override
        public @NonNull FluidResource getResource(int index) {
            recordIndexedCall("resource", index);
            return resource;
        }

        @Override
        public long getAmountAsLong(int index) {
            recordIndexedCall("amount", index);
            return amount;
        }

        @Override
        public long getCapacityAsLong(int index, @NonNull FluidResource resource) {
            recordIndexedCall("capacity", index);
            hints.add(resource);
            return capacity;
        }

        @Override
        public boolean isValid(int index, @NonNull FluidResource resource) {
            recordIndexedCall("valid", index);
            hints.add(resource);
            return accepted;
        }

        @Override
        public int insert(
            int index,
            @NonNull FluidResource resource,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            return transfer("insert", index, resource, amount, transaction);
        }

        @Override
        public int extract(
            int index,
            @NonNull FluidResource resource,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            return transfer("extract", index, resource, amount, transaction);
        }

        private int transfer(
            String operation,
            int index,
            FluidResource resource,
            int amount,
            TransactionContext transaction
        )
        {
            recordIndexedCall(operation, index);
            transfers.add(new Transfer(operation, index, resource, amount, transaction));
            afterTransfer.run();
            return Math.min(amount, index + 2);
        }

        private void recordIndexedCall(String operation, int index) {
            operations.add(operation);
            indices.add(index);
            checkFailure();
            if (index < 0 || index >= size) {
                throw new IndexOutOfBoundsException("Invalid index: " + index);
            }
        }

        private void checkFailure() {
            if (failure != null) {
                throw failure;
            }
        }
    }

    private static final class StorageFixture {
        final AtomicInteger notifications = new AtomicInteger();
        final AtomicBoolean validity = new AtomicBoolean(true);
        final AtomicReference<FluidPortMode> mode = new AtomicReference<>(INPUT);
        final MachineFluidStorage storage;
        final ResourceEndpointHandler<FluidResource> handler;

        StorageFixture() {
            FluidPortId port = new FluidPortId("test.port");
            FluidTankId tank = new FluidTankId("fuel");
            List<FluidTankDefinition> definitions = List.of(new FluidTankDefinition(
                tank,
                FluidTankRole.INPUT,
                8_000,
                resource -> true
            ));
            storage = new MachineFluidStorage(definitions, notifications::incrementAndGet);
            PortRules<FluidPortId, FluidPortMode> rules = new PortRules<>(
                PortRules.ConfigurationType.CONFIGURABLE,
                List.of(new PortRule<>(port, INPUT, Set.of(INPUT, SERVICE, DISABLED)))
            );
            FluidPortRouting routing = new FluidPortRouting(
                Map.of(port, new FluidPortRoute(List.of(tank), List.of(), List.of(tank))),
                definitions,
                rules
            );
            PortPolicy<FluidPortId, FluidPortMode> policy = new ConfigurablePortPolicy<>(
                rules.allowedModes(),
                DISABLED,
                id -> mode.get(),
                id -> true
            );
            handler = new ResourceEndpointHandler<>(
                new FluidPortHandler(port, policy, routing, storage),
                validity::get,
                FluidResource.EMPTY
            );
        }
    }

    private static StorageFixture storageFixture() {
        return new StorageFixture();
    }
}
