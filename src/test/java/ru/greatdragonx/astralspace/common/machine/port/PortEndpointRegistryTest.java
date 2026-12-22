package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static org.junit.jupiter.api.Assertions.*;

class PortEndpointRegistryTest {
    private static final TestPortId A = new TestPortId("test.a");
    private static final TestPortId B = new TestPortId("test.b");
    private static final TestPortId C = new TestPortId("test.c");
    private static final TestPortId D = new TestPortId("test.d");
    private static final TestPortId UNKNOWN = new TestPortId("test.unknown");

    private static final WorldPortPoint FIRST = new WorldPortPoint(new BlockPos(10, 64, 20), NORTH);
    private static final WorldPortPoint SECOND = new WorldPortPoint(
        new BlockPos(11, 64, 20),
        NORTH
    );
    private static final WorldPortPoint THIRD = new WorldPortPoint(new BlockPos(12, 64, 20), NORTH);
    private static final WorldPortPoint FOURTH = new WorldPortPoint(
        new BlockPos(13, 64, 20),
        NORTH
    );
    private static final WorldPortPoint TURNED = new WorldPortPoint(FIRST.worldPos(), EAST);

    // RPBIND-01
    @Test
    void shouldRejectNullDependenciesAndArgumentsWithoutCallingDependencies() {
        Function<TestPortId, TestHandler> provider = id -> fail("Unexpected provider call");
        BiFunction<TestHandler, BooleanSupplier, TestHandler> factory =
            (delegate, validity) -> fail("Unexpected factory call");
        BooleanSupplier access = () -> fail("Unexpected access check");
        BiPredicate<TestPortId, WorldPortPoint> endpoint = (id, point) -> fail(
            "Unexpected endpoint check");

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortEndpointRegistry<>(null, factory, access, endpoint)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortEndpointRegistry<>(provider, null, access, endpoint)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortEndpointRegistry<>(provider, factory, null, endpoint)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortEndpointRegistry<>(provider, factory, access, null)
            )
        );

        PortEndpointRegistry<TestPortId, TestHandler> registry =
            new PortEndpointRegistry<>(provider, factory, access, endpoint);

        assertAll(
            () -> assertThrows(NullPointerException.class, () -> registry.getOrCreate(null, FIRST)),
            () -> assertThrows(NullPointerException.class, () -> registry.getOrCreate(A, null))
        );
    }

    // RPBIND-01, RPBIND-02
    @Test
    void shouldCreateLazilyAndReuseEqualWorldPointWithoutCallingDependencies() {
        Fixture fixture = new Fixture();
        assertTrue(fixture.calls.isEmpty());

        TestHandler first = fixture.registry.getOrCreate(A, FIRST);
        assertEquals(List.of("provider", "factory"), fixture.calls);
        assertSame(fixture.delegates.get(A), fixture.lastDelegate);
        assertSame(fixture.lastValidity, first.validity());
        assertNotSame(fixture.delegates.get(A), first);

        fixture.calls.clear();
        WorldPortPoint equalPoint = new WorldPortPoint(new BlockPos(10, 64, 20), NORTH);
        assertNotSame(FIRST, equalPoint);
        assertSame(first, fixture.registry.getOrCreate(new TestPortId(A.value()), equalPoint));
        assertTrue(fixture.calls.isEmpty());

        TestHandler second = fixture.registry.getOrCreate(B, SECOND);
        assertEquals(List.of("provider", "factory"), fixture.calls);
        assertSame(fixture.delegates.get(B), fixture.lastDelegate);
        assertNotSame(first, second);
        assertNotSame(first.validity(), second.validity());

        fixture.calls.clear();
        assertSame(first, fixture.registry.getOrCreate(A, FIRST));
        assertSame(second, fixture.registry.getOrCreate(B, SECOND));
        assertTrue(fixture.calls.isEmpty());
    }

    // RPBIND-02
    @Test
    void shouldRejectMissingDelegateAndPreservePreviousBindingOnProviderFailure() {
        Fixture fixture = new Fixture();
        TestHandler previous = fixture.registry.getOrCreate(A, FIRST);

        fixture.calls.clear();
        fixture.missingDelegate = true;
        assertThrows(IllegalStateException.class, () -> fixture.registry.getOrCreate(A, SECOND));
        assertEquals(List.of("provider"), fixture.calls);

        fixture.calls.clear();
        fixture.missingDelegate = false;
        RuntimeException failure = new IllegalStateException("Provider failure");
        fixture.providerFailure = failure;
        assertSame(
            failure,
            assertThrows(RuntimeException.class, () -> fixture.registry.getOrCreate(A, SECOND))
        );
        assertEquals(List.of("provider"), fixture.calls);

        fixture.calls.clear();
        assertSame(previous, fixture.registry.getOrCreate(A, FIRST));
        assertTrue(fixture.calls.isEmpty());
        assertTrue(previous.validity().getAsBoolean());
    }

    // RPBIND-02
    @Test
    void shouldRejectNullFactoryResultAndPreservePreviousBindingOnFactoryFailure() {
        Fixture fixture = new Fixture();
        TestHandler previous = fixture.registry.getOrCreate(A, FIRST);

        fixture.calls.clear();
        fixture.nullFactoryResult = true;
        assertThrows(NullPointerException.class, () -> fixture.registry.getOrCreate(A, SECOND));
        assertEquals(List.of("provider", "factory"), fixture.calls);
        BooleanSupplier rejectedValidity = fixture.lastValidity;

        fixture.calls.clear();
        fixture.nullFactoryResult = false;
        RuntimeException failure = new IllegalStateException("Factory failure");
        fixture.factoryFailure = failure;
        assertSame(
            failure,
            assertThrows(RuntimeException.class, () -> fixture.registry.getOrCreate(A, SECOND))
        );
        assertEquals(List.of("provider", "factory"), fixture.calls);
        BooleanSupplier failedValidity = fixture.lastValidity;

        fixture.calls.clear();
        assertSame(previous, fixture.registry.getOrCreate(A, FIRST));
        assertTrue(fixture.calls.isEmpty());
        assertFalse(rejectedValidity.getAsBoolean());
        assertFalse(failedValidity.getAsBoolean());
        assertEquals(List.of("access", "access"), fixture.calls);
        assertTrue(previous.validity().getAsBoolean());

        fixture.factoryFailure = null;
        TestHandler replacement = fixture.registry.getOrCreate(A, SECOND);
        assertTrue(replacement.validity().getAsBoolean());
        assertFalse(previous.validity().getAsBoolean());
        assertFalse(rejectedValidity.getAsBoolean());
        assertFalse(failedValidity.getAsBoolean());
    }

    // RPBIND-03
    @Test
    void shouldCheckAccessIdentityAndEndpointInOrderAndRecoverFromTemporaryDenial() {
        Fixture fixture = new Fixture();
        TestHandler handler = fixture.registry.getOrCreate(A, FIRST);

        fixture.calls.clear();
        fixture.accessAllowed = false;
        assertFalse(handler.validity().getAsBoolean());
        assertEquals(List.of("access"), fixture.calls);

        fixture.calls.clear();
        fixture.accessAllowed = true;
        fixture.endpointAllowed = false;
        assertFalse(handler.validity().getAsBoolean());
        assertEquals(List.of("access", "endpoint"), fixture.calls);
        assertEquals(A, fixture.lastEndpointId);
        assertEquals(FIRST, fixture.lastEndpointPoint);

        fixture.calls.clear();
        assertSame(handler, fixture.registry.getOrCreate(A, FIRST));
        assertTrue(fixture.calls.isEmpty());

        fixture.endpointAllowed = true;
        assertTrue(handler.validity().getAsBoolean());
        assertEquals(List.of("access", "endpoint"), fixture.calls);

        fixture.registry.revoke(A);
        fixture.calls.clear();
        assertFalse(handler.validity().getAsBoolean());
        assertEquals(List.of("access"), fixture.calls);
    }

    // RPBIND-03
    @Test
    void shouldNotValidateEndpointBeforeBindingIsRegistered() {
        Fixture fixture = new Fixture();
        TestHandler previous = fixture.registry.getOrCreate(A, FIRST);

        fixture.calls.clear();
        // Test probe only: deliberately call the supplier before the factory returns.
        fixture.probeUnregisteredValidity = true;
        TestHandler replacement = fixture.registry.getOrCreate(A, SECOND);

        assertEquals(List.of("provider", "factory", "access"), fixture.calls);
        assertFalse(previous.validity().getAsBoolean());
        fixture.calls.clear();
        assertTrue(replacement.validity().getAsBoolean());
        assertEquals(List.of("access", "endpoint"), fixture.calls);
        assertEquals(A, fixture.lastEndpointId);
        assertEquals(SECOND, fixture.lastEndpointPoint);
    }

    // RPBIND-03
    @Test
    void shouldPropagateValidityExceptionsWithoutRepeatingChecks() {
        Fixture fixture = new Fixture();
        TestHandler handler = fixture.registry.getOrCreate(A, FIRST);
        RuntimeException accessFailure = new IllegalStateException("Access failure");
        RuntimeException endpointFailure = new IllegalStateException("Endpoint failure");

        fixture.calls.clear();
        fixture.accessFailure = accessFailure;
        assertSame(
            accessFailure,
            assertThrows(RuntimeException.class, handler.validity()::getAsBoolean)
        );
        assertEquals(List.of("access"), fixture.calls);

        fixture.calls.clear();
        fixture.accessFailure = null;
        fixture.endpointFailure = endpointFailure;
        assertSame(
            endpointFailure,
            assertThrows(RuntimeException.class, handler.validity()::getAsBoolean)
        );
        assertEquals(List.of("access", "endpoint"), fixture.calls);

        fixture.calls.clear();
        fixture.endpointFailure = null;
        assertSame(handler, fixture.registry.getOrCreate(A, FIRST));
        assertTrue(handler.validity().getAsBoolean());
        assertEquals(List.of("access", "endpoint"), fixture.calls);
    }

    // RPBIND-04
    @Test
    void shouldPermanentlyRevokeReplacedOrExplicitlyRemovedBinding() {
        Fixture fixture = new Fixture();
        TestHandler first = fixture.registry.getOrCreate(A, FIRST);
        TestHandler other = fixture.registry.getOrCreate(B, THIRD);
        TestHandler moved = fixture.registry.getOrCreate(A, SECOND);
        TestHandler restored = fixture.registry.getOrCreate(A, FIRST);
        TestHandler turned = fixture.registry.getOrCreate(A, TURNED);

        assertAll(
            () -> assertNotSame(first, moved),
            () -> assertNotSame(first, restored),
            () -> assertNotSame(restored, turned),
            () -> assertFalse(first.validity().getAsBoolean()),
            () -> assertFalse(moved.validity().getAsBoolean()),
            () -> assertFalse(restored.validity().getAsBoolean()),
            () -> assertTrue(turned.validity().getAsBoolean()),
            () -> assertTrue(other.validity().getAsBoolean())
        );

        fixture.calls.clear();
        fixture.accessAllowed = false;
        fixture.registry.revoke(UNKNOWN);
        assertSame(turned, fixture.registry.getOrCreate(A, TURNED));
        fixture.registry.revoke(A);
        fixture.registry.revoke(A);
        assertThrows(NullPointerException.class, () -> fixture.registry.revoke(null));
        assertTrue(fixture.calls.isEmpty());

        fixture.accessAllowed = true;
        TestHandler newHandler = fixture.registry.getOrCreate(A, TURNED);
        assertNotSame(turned, newHandler);
        assertFalse(turned.validity().getAsBoolean());
        assertTrue(newHandler.validity().getAsBoolean());
        assertSame(other, fixture.registry.getOrCreate(B, THIRD));
        assertTrue(other.validity().getAsBoolean());
    }

    // RPBIND-05
    @Test
    void shouldRevokeOnlyAbsentOrChangedWorldPointsEvenWithoutAccess() {
        Fixture fixture = new Fixture();
        TestHandler unchanged = fixture.registry.getOrCreate(A, FIRST);
        TestHandler absent = fixture.registry.getOrCreate(B, SECOND);
        TestHandler moved = fixture.registry.getOrCreate(C, THIRD);
        TestHandler turned = fixture.registry.getOrCreate(D, FOURTH);

        fixture.calls.clear();
        fixture.accessAllowed = false;
        fixture.endpointAllowed = false;
        Map<TestPortId, WorldPortPoint> currentPoints = Map.of(
            A,
            new WorldPortPoint(new BlockPos(10, 64, 20), NORTH),
            C,
            new WorldPortPoint(new BlockPos(12, 65, 20), NORTH),
            D,
            new WorldPortPoint(FOURTH.worldPos(), EAST),
            UNKNOWN,
            SECOND
        );
        List<TestPortId> resolved = new ArrayList<>();
        fixture.registry.revokeMoved(id -> {
            resolved.add(id);
            return Optional.ofNullable(currentPoints.get(id));
        });

        assertEquals(Set.of(A, B, C, D), Set.copyOf(resolved));
        assertEquals(4, resolved.size());
        assertTrue(fixture.calls.isEmpty());

        fixture.accessAllowed = true;
        fixture.endpointAllowed = true;
        assertAll(
            () -> assertSame(unchanged, fixture.registry.getOrCreate(A, FIRST)),
            () -> assertTrue(unchanged.validity().getAsBoolean()),
            () -> assertFalse(absent.validity().getAsBoolean()),
            () -> assertFalse(moved.validity().getAsBoolean()),
            () -> assertFalse(turned.validity().getAsBoolean())
        );

        assertNotSame(absent, fixture.registry.getOrCreate(B, SECOND));
        assertNotSame(moved, fixture.registry.getOrCreate(C, THIRD));
        assertNotSame(turned, fixture.registry.getOrCreate(D, FOURTH));
        assertFalse(absent.validity().getAsBoolean());
        assertFalse(moved.validity().getAsBoolean());
        assertFalse(turned.validity().getAsBoolean());
    }

    // RPBIND-05
    @Test
    void shouldRejectNullResolverOrResultAndPropagateResolverFailure() {
        Fixture fixture = new Fixture();
        assertThrows(NullPointerException.class, () -> fixture.registry.revokeMoved(null));
        fixture.registry.revokeMoved(id -> fail("Unexpected resolver call"));

        TestHandler handler = fixture.registry.getOrCreate(A, FIRST);
        fixture.calls.clear();
        assertThrows(NullPointerException.class, () -> fixture.registry.revokeMoved(id -> null));

        RuntimeException failure = new IllegalStateException("Resolver failure");
        assertSame(
            failure, assertThrows(
                RuntimeException.class, () -> fixture.registry.revokeMoved(id -> {
                    throw failure;
                })
            )
        );
        assertSame(handler, fixture.registry.getOrCreate(A, FIRST));
        assertTrue(fixture.calls.isEmpty());
        assertTrue(handler.validity().getAsBoolean());
    }

    // RPBIND-06
    @Test
    void shouldClearAllBindingsWithoutCallingDependenciesAndKeepRegistriesIndependent() {
        Fixture fixture = new Fixture();
        Fixture other = new Fixture();
        TestHandler first = fixture.registry.getOrCreate(A, FIRST);
        TestHandler second = fixture.registry.getOrCreate(B, SECOND);
        TestHandler independent = other.registry.getOrCreate(A, FIRST);

        fixture.accessAllowed = false;
        fixture.calls.clear();
        other.calls.clear();
        fixture.registry.clear();
        fixture.registry.clear();
        assertTrue(fixture.calls.isEmpty());
        assertTrue(other.calls.isEmpty());

        fixture.accessAllowed = true;
        assertFalse(first.validity().getAsBoolean());
        assertFalse(second.validity().getAsBoolean());
        assertEquals(List.of("access", "access"), fixture.calls);
        assertSame(independent, other.registry.getOrCreate(A, FIRST));
        assertTrue(independent.validity().getAsBoolean());

        TestHandler newFirst = fixture.registry.getOrCreate(A, FIRST);
        TestHandler newSecond = fixture.registry.getOrCreate(B, SECOND);

        assertAll(
            () -> assertNotSame(first, newFirst),
            () -> assertNotSame(second, newSecond),
            () -> assertTrue(newFirst.validity().getAsBoolean()),
            () -> assertTrue(newSecond.validity().getAsBoolean()),
            () -> assertFalse(first.validity().getAsBoolean()),
            () -> assertFalse(second.validity().getAsBoolean()),
            () -> assertTrue(independent.validity().getAsBoolean())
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

    private record TestHandler(String name, BooleanSupplier validity) {}

    private static TestHandler createDelegate(TestPortId id) {
        return new TestHandler(id.value(), () -> fail("Unexpected delegate validity check"));
    }

    private static final class Fixture {
        private final List<String> calls = new ArrayList<>();
        private final Map<TestPortId, TestHandler> delegates = Map.of(
            A,
            createDelegate(A),
            B,
            createDelegate(B),
            C,
            createDelegate(C),
            D,
            createDelegate(D)
        );

        private boolean accessAllowed = true;
        private boolean endpointAllowed = true;
        private boolean missingDelegate;
        private boolean nullFactoryResult;
        private boolean probeUnregisteredValidity;
        private RuntimeException providerFailure;
        private RuntimeException factoryFailure;
        private RuntimeException accessFailure;
        private RuntimeException endpointFailure;
        private TestHandler lastDelegate;
        private BooleanSupplier lastValidity;
        private TestPortId lastEndpointId;
        private WorldPortPoint lastEndpointPoint;

        private final PortEndpointRegistry<TestPortId, TestHandler> registry =
            new PortEndpointRegistry<>(
                this::provideDelegate,
                this::createHandler,
                this::checkAccess,
                this::checkEndpoint
            );

        private TestHandler provideDelegate(TestPortId id) {
            this.calls.add("provider");
            if (this.providerFailure != null) {
                throw this.providerFailure;
            }

            return this.missingDelegate ? null : this.delegates.get(id);
        }

        private TestHandler createHandler(TestHandler delegate, BooleanSupplier validity) {
            this.calls.add("factory");
            this.lastDelegate = delegate;
            this.lastValidity = validity;
            if (this.probeUnregisteredValidity) {
                assertFalse(validity.getAsBoolean());
            }

            if (this.factoryFailure != null) {
                throw this.factoryFailure;
            }

            return this.nullFactoryResult ? null : new TestHandler(delegate.name(), validity);
        }

        private boolean checkAccess() {
            this.calls.add("access");
            if (this.accessFailure != null) {
                throw this.accessFailure;
            }

            return this.accessAllowed;
        }

        private boolean checkEndpoint(TestPortId id, WorldPortPoint point) {
            this.calls.add("endpoint");
            this.lastEndpointId = id;
            this.lastEndpointPoint = point;
            if (this.endpointFailure != null) {
                throw this.endpointFailure;
            }

            return this.endpointAllowed;
        }
    }
}
