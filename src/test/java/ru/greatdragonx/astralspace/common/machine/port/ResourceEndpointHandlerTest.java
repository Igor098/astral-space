package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class ResourceEndpointHandlerTest {
    @BeforeAll
    static void bootstrapMinecraftRegistries() {
        Bootstrap.bootStrap();
    }

    // RPEH-01
    @Test
    void shouldValidateEmptyResourceWithoutAccessingDelegateOrValidity() {
        assertConstructorContract(ItemResource.EMPTY, ItemResource.of(Items.COAL));
        assertConstructorContract(FluidResource.EMPTY, FluidResource.of(Fluids.WATER));
    }

    // RPEH-02
    @Test
    void shouldPreserveTypedEmptyResourceAndDelegateLiveReads() {
        assertTypedReadContract(ItemResource.EMPTY, ItemResource.of(Items.COAL));
        assertTypedReadContract(FluidResource.EMPTY, FluidResource.of(Fluids.WATER));
    }

    private static <R extends Resource> void assertConstructorContract(
        R emptyResource,
        R nonEmptyResource
    )
    {
        Probe<R> delegate = new Probe<>(nonEmptyResource);
        AtomicInteger validityCalls = new AtomicInteger();
        BooleanSupplier validity = () -> {
            validityCalls.incrementAndGet();
            return true;
        };

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new ResourceEndpointHandler<>(null, validity, emptyResource)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ResourceEndpointHandler<>(delegate, null, emptyResource)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new ResourceEndpointHandler<>(delegate, validity, null)
            ),
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new ResourceEndpointHandler<>(delegate, validity, nonEmptyResource)
            ),
            () -> assertDoesNotThrow(() -> new ResourceEndpointHandler<>(
                delegate,
                validity,
                emptyResource
            ))
        );
        assertEquals(0, delegate.calls);
        assertEquals(0, validityCalls.get());
    }

    private static <R extends Resource> void assertTypedReadContract(
        R emptyResource,
        R nonEmptyResource
    )
    {
        Probe<R> delegate = new Probe<>(nonEmptyResource);
        AtomicBoolean valid = new AtomicBoolean(false);
        ResourceEndpointHandler<R> handler = new ResourceEndpointHandler<>(
            delegate,
            valid::get,
            emptyResource
        );

        assertSame(emptyResource, handler.getResource(-1));
        assertEquals(0L, handler.getCapacityAsLong(-1, emptyResource));
        assertEquals(0, delegate.calls);

        valid.set(true);
        assertSame(nonEmptyResource, handler.getResource(5));
        assertEquals(5, delegate.lastIndex);
        assertEquals(19L, handler.getCapacityAsLong(7, emptyResource));
        assertEquals(7, delegate.lastIndex);
        assertSame(emptyResource, delegate.lastResource);
        assertEquals(2, delegate.calls);

        valid.set(false);
        assertSame(emptyResource, handler.getResource(-1));
        assertEquals(2, delegate.calls);
    }

    private static final class Probe<R extends Resource> implements ResourceHandler<R> {
        private final R resource;
        private int calls;
        private int lastIndex;
        private R lastResource;

        private Probe(R resource) {
            this.resource = resource;
        }

        @Override
        public int size() {
            return fail("Unexpected size call");
        }

        @Override
        public @NonNull R getResource(int index) {
            this.calls++;
            this.lastIndex = index;
            return this.resource;
        }

        @Override
        public long getAmountAsLong(int index) {
            return fail("Unexpected amount call");
        }

        @Override
        public long getCapacityAsLong(int index, @NonNull R resource) {
            this.calls++;
            this.lastIndex = index;
            this.lastResource = resource;
            return 19L;
        }

        @Override
        public boolean isValid(int index, @NonNull R resource) {
            return fail("Unexpected validity call");
        }

        @Override
        public int insert(
            int index,
            @NonNull R resource,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            return fail("Unexpected insertion");
        }

        @Override
        public int extract(
            int index,
            @NonNull R resource,
            int amount,
            @NonNull TransactionContext transaction
        )
        {
            return fail("Unexpected extraction");
        }
    }
}
