package ru.greatdragonx.astralspace.common.fluid.port;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.ConfigurablePortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.FixedPortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class FluidPortConfigurationTest {

    private static final FluidPortId INPUT = new FluidPortId("input");
    private static final FluidPortId OUTPUT = new FluidPortId("output");
    private static final FluidPortId UNKNOWN = new FluidPortId("unknown");

    private @NonNull PortPolicy<FluidPortId, FluidPortMode> createPolicy(
        @NonNull PortConfiguration<FluidPortId, FluidPortMode> configuration,
        @NonNull Set<FluidPortMode> allowedModes
    )
    {
        return new ConfigurablePortPolicy<>(
            Map.of(
                INPUT,
                allowedModes
            ),
            FluidPortMode.DISABLED,
            configuration::getMode,
            portId -> true
        );
    }

    @Test
    void shouldReturnInitialPortModes() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT,
                OUTPUT,
                FluidPortMode.OUTPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(OUTPUT)
            )
        );
    }

    @Test
    void shouldReturnDisabledForMissingPort() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        assertEquals(
            FluidPortMode.DISABLED,
            configuration.getMode(UNKNOWN)
        );
    }

    @Test
    void shouldRejectNullPortId() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        assertThrows(
            NullPointerException.class,
            () -> configuration.getMode(null)
        );
    }

    @Test
    void shouldDefensivelyCopyInitialModes() {
        Map<FluidPortId, FluidPortMode> initial = new HashMap<>();
        initial.put(
            INPUT,
            FluidPortMode.INPUT
        );

        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            initial,
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        initial.put(
            INPUT,
            FluidPortMode.OUTPUT
        );
        initial.put(
            OUTPUT,
            FluidPortMode.OUTPUT
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(OUTPUT)
            )
        );
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<FluidPortId, FluidPortMode>(
                    null,
                    FluidPortMode.DISABLED,
                    ignored -> {
                    }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<FluidPortId, FluidPortMode>(
                    Map.of(),
                    FluidPortMode.DISABLED,
                    null
                )
            )
        );
    }

    @Test
    void shouldRejectNullKeysAndValues() {
        Map<FluidPortId, FluidPortMode> nullKey = new HashMap<>();
        nullKey.put(
            null,
            FluidPortMode.INPUT
        );

        Map<FluidPortId, FluidPortMode> nullValue = new HashMap<>();
        nullValue.put(
            INPUT,
            null
        );

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<FluidPortId, FluidPortMode>(
                    nullKey,
                    FluidPortMode.DISABLED,
                    ignored -> {
                    }
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortConfiguration<FluidPortId, FluidPortMode>(
                    nullValue,
                    FluidPortMode.DISABLED,
                    ignored -> {
                    }
                )
            )
        );
    }

    @Test
    void shouldAcceptEmptyInitialModes() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );

        assertAll(
            () -> assertTrue(configuration.snapshot()
                .isEmpty()),
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(INPUT)
            )
        );
    }

    @Test
    void shouldReturnImmutableIndependentSnapshot() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        Map<FluidPortId, FluidPortMode> snapshot = configuration.snapshot();

        assertAll(
            () -> assertEquals(
                Map.of(
                    INPUT,
                    FluidPortMode.INPUT
                ),
                snapshot
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.put(
                    OUTPUT,
                    FluidPortMode.OUTPUT
                )
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> snapshot.remove(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            )
        );
    }

    @Test
    void shouldNotNotifyOnConstructionOrReads() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );

        configuration.getMode(INPUT);
        configuration.getMode(UNKNOWN);
        configuration.snapshot();

        assertEquals(
            0,
            notifications.get()
        );
    }

    @Test
    void shouldChangeAllowedModeAndNotify() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        boolean changed = configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        );

        assertAll(
            () -> assertTrue(changed),
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                1,
                notifications.get()
            )
        );
    }

    @Test
    void shouldRejectForbiddenModeWithoutChanges() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        boolean changed = configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        );

        assertAll(
            () -> assertFalse(changed),
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldNotNotifyWhenModeAlreadySelected() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        assertFalse(configuration.changeMode(
            INPUT,
            FluidPortMode.INPUT,
            policy
        ));
        assertEquals(
            0,
            notifications.get()
        );
    }

    @Test
    void shouldRejectUnknownPort() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        boolean changed = configuration.changeMode(
            UNKNOWN,
            FluidPortMode.OUTPUT,
            policy
        );

        assertAll(
            () -> assertFalse(changed),
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(UNKNOWN)
            ),
            () -> assertFalse(configuration.snapshot()
                .containsKey(UNKNOWN)),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldRejectNullChangeArguments() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(
                    null,
                    FluidPortMode.OUTPUT,
                    policy
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(
                    INPUT,
                    null,
                    policy
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.changeMode(
                    INPUT,
                    FluidPortMode.OUTPUT,
                    null
                )
            )
        );
    }

    @Test
    void shouldConfigureRegisteredPortMissingFromInitialModes() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        boolean changed = configuration.changeMode(
            INPUT,
            FluidPortMode.INPUT,
            policy
        );

        assertAll(
            () -> assertTrue(changed),
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.snapshot()
                    .get(INPUT)
            ),
            () -> assertEquals(
                1,
                notifications.get()
            )
        );
    }

    @Test
    void shouldTreatMissingPortDisabledModeAsNoChange() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        assertFalse(configuration.changeMode(
            INPUT,
            FluidPortMode.DISABLED,
            policy
        ));

        assertAll(
            () -> assertTrue(configuration.snapshot()
                .isEmpty()),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldKeepPreviousSnapshotsUnchanged() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );
        Map<FluidPortId, FluidPortMode> before = configuration.snapshot();

        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        ));
        Map<FluidPortId, FluidPortMode> after = configuration.snapshot();

        assertAll(
            () -> assertEquals(
                FluidPortMode.INPUT,
                before.get(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                after.get(INPUT)
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                after::clear
            )
        );
    }

    @Test
    void shouldSupportMultipleConsecutiveModeChanges() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT,
                FluidPortMode.DISABLED
            )
        );

        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        ));
        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.DISABLED,
            policy
        ));
        assertFalse(configuration.changeMode(
            INPUT,
            FluidPortMode.DISABLED,
            policy
        ));
        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.INPUT,
            policy
        ));

        assertAll(
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                3,
                notifications.get()
            )
        );
    }

    @Test
    void shouldAllowConfigurationWhilePortIsUnavailable() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = new ConfigurablePortPolicy<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                Set.of(
                    FluidPortMode.INPUT,
                    FluidPortMode.OUTPUT
                )
            ),
            FluidPortMode.DISABLED,
            configuration::getMode,
            portId -> false
        );

        assertFalse(policy.isAvailable(INPUT));
        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        ));

        assertAll(
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                1,
                notifications.get()
            ),
            () -> assertFalse(policy.allowsExtract(INPUT))
        );
    }

    @Test
    void shouldSupportChangingToServiceMode() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.SERVICE
            )
        );

        assertTrue(configuration.changeMode(
            INPUT,
            FluidPortMode.SERVICE,
            policy
        ));

        assertAll(
            () -> assertEquals(
                FluidPortMode.SERVICE,
                configuration.getMode(INPUT)
            ),
            () -> assertTrue(policy.allowsExtract(INPUT)),
            () -> assertFalse(policy.allowsInsert(INPUT)),
            () -> assertEquals(
                1,
                notifications.get()
            )
        );
    }

    @Test
    void shouldRejectServiceModeIfNotAllowed() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        assertFalse(configuration.changeMode(
            INPUT,
            FluidPortMode.SERVICE,
            policy
        ));
        assertEquals(
            FluidPortMode.INPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldRestoreAllowedModeWithoutNotification() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.OUTPUT
            ),
            policy
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldIgnoreForbiddenRestoredMode() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.OUTPUT
            ),
            policy
        );
        assertEquals(
            FluidPortMode.INPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldIgnoreUnknownRestoredPort() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        configuration.restoreModes(
            Map.of(
                UNKNOWN,
                FluidPortMode.OUTPUT
            ),
            policy
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(UNKNOWN)
            ),
            () -> assertFalse(configuration.snapshot()
                .containsKey(UNKNOWN))
        );
    }

    @Test
    void shouldRestoreRegisteredPortMissingFromInitialModes() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.OUTPUT
            ),
            policy
        );
        assertEquals(
            FluidPortMode.OUTPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldKeepInitialModesWhenRestoredMapIsEmpty() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        configuration.restoreModes(
            Map.of(),
            policy
        );
        assertEquals(
            FluidPortMode.INPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldKeepPortsOmittedFromPartialRestore() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT,
                OUTPUT,
                FluidPortMode.OUTPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.DISABLED
            )
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.DISABLED
            ),
            policy
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(OUTPUT)
            )
        );
    }

    @Test
    void shouldRestoreServiceModeWhenAllowed() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.SERVICE
            )
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.SERVICE
            ),
            policy
        );
        assertEquals(
            FluidPortMode.SERVICE,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldRejectNullRestoreArguments() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(
                    null,
                    policy
                )
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> configuration.restoreModes(
                    Map.of(),
                    null
                )
            )
        );
    }

    @Test
    void shouldRejectMalformedMapBeforeChangingState() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );
        Map<FluidPortId, FluidPortMode> malformed = new LinkedHashMap<>();
        malformed.put(
            INPUT,
            FluidPortMode.OUTPUT
        );
        malformed.put(
            UNKNOWN,
            null
        );

        assertThrows(
            NullPointerException.class,
            () -> configuration.restoreModes(
                malformed,
                policy
            )
        );
        assertEquals(
            FluidPortMode.INPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldRejectNullKeyBeforeChangingState() {
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> {
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(
                FluidPortMode.INPUT,
                FluidPortMode.OUTPUT
            )
        );
        Map<FluidPortId, FluidPortMode> malformed = new LinkedHashMap<>();
        malformed.put(
            INPUT,
            FluidPortMode.OUTPUT
        );
        malformed.put(
            null,
            FluidPortMode.INPUT
        );

        assertThrows(
            NullPointerException.class,
            () -> configuration.restoreModes(
                malformed,
                policy
            )
        );
        assertEquals(
            FluidPortMode.INPUT,
            configuration.getMode(INPUT)
        );
    }

    @Test
    void shouldNotNotifyWhenRestoringMultiplePorts() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT,
                OUTPUT,
                FluidPortMode.DISABLED
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = new ConfigurablePortPolicy<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                Set.of(
                    FluidPortMode.INPUT,
                    FluidPortMode.DISABLED
                ),
                OUTPUT,
                Set.of(
                    FluidPortMode.DISABLED,
                    FluidPortMode.OUTPUT
                )
            ),
            FluidPortMode.DISABLED,
            configuration::getMode,
            portId -> true
        );

        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.DISABLED,
                OUTPUT,
                FluidPortMode.OUTPUT
            ),
            policy
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.DISABLED,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                FluidPortMode.OUTPUT,
                configuration.getMode(OUTPUT)
            ),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldRejectChangesUsingFixedPolicy() {
        AtomicInteger notifications = new AtomicInteger();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            ignored -> notifications.incrementAndGet()
        );
        var policy = new FixedPortPolicy<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT,
                FluidPortMode.INPUT
            ),
            FluidPortMode.DISABLED,
            portId -> true
        );

        assertFalse(configuration.changeMode(
            INPUT,
            FluidPortMode.OUTPUT,
            policy
        ));
        configuration.restoreModes(
            Map.of(
                INPUT,
                FluidPortMode.OUTPUT
            ),
            policy
        );

        assertAll(
            () -> assertEquals(
                FluidPortMode.INPUT,
                configuration.getMode(INPUT)
            ),
            () -> assertEquals(
                0,
                notifications.get()
            )
        );
    }

    @Test
    void shouldNotifyOnlyChangedPortsInChangeOrder() {
        List<FluidPortId> notifications = new ArrayList<>();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(INPUT, FluidPortMode.INPUT, OUTPUT, FluidPortMode.OUTPUT),
            FluidPortMode.DISABLED,
            notifications::add
        );
        var policy = new ConfigurablePortPolicy<FluidPortId, FluidPortMode>(
            Map.of(
                INPUT, Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE, FluidPortMode.DISABLED),
                OUTPUT, Set.of(FluidPortMode.OUTPUT, FluidPortMode.DISABLED)
            ),
            FluidPortMode.DISABLED,
            configuration::getMode,
            portId -> true
        );

        assertTrue(configuration.changeMode(INPUT, FluidPortMode.SERVICE, policy));
        assertFalse(configuration.changeMode(INPUT, FluidPortMode.SERVICE, policy));
        assertFalse(configuration.changeMode(INPUT, FluidPortMode.OUTPUT, policy));
        assertFalse(configuration.changeMode(UNKNOWN, FluidPortMode.INPUT, policy));
        assertTrue(configuration.changeMode(OUTPUT, FluidPortMode.DISABLED, policy));
        assertTrue(configuration.changeMode(INPUT, FluidPortMode.DISABLED, policy));

        configuration.restoreModes(Map.of(INPUT, FluidPortMode.INPUT), policy);

        assertEquals(List.of(INPUT, OUTPUT, INPUT), notifications);
        assertEquals(FluidPortMode.INPUT, configuration.getMode(INPUT));
        assertEquals(FluidPortMode.DISABLED, configuration.getMode(OUTPUT));
    }

    @Test
    void shouldNotifyAfterNewModeIsStored() {
        AtomicReference<PortConfiguration<FluidPortId, FluidPortMode>> reference = new AtomicReference<>();
        List<FluidPortId> notifications = new ArrayList<>();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(INPUT, FluidPortMode.INPUT),
            FluidPortMode.DISABLED,
            portId -> {
                assertEquals(INPUT, portId);
                assertEquals(FluidPortMode.SERVICE, reference.get().getMode(portId));
                notifications.add(portId);
            }
        );
        reference.set(configuration);
        var policy = createPolicy(
            configuration,
            Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE, FluidPortMode.DISABLED)
        );

        assertTrue(configuration.changeMode(INPUT, FluidPortMode.SERVICE, policy));
        assertEquals(List.of(INPUT), notifications);
    }

    @Test
    void shouldKeepNewModeWhenCallbackThrows() {
        RuntimeException failure = new IllegalStateException("Callback failure");
        List<FluidPortId> notifications = new ArrayList<>();
        var configuration = new PortConfiguration<FluidPortId, FluidPortMode>(
            Map.of(INPUT, FluidPortMode.INPUT),
            FluidPortMode.DISABLED,
            portId -> {
                notifications.add(portId);
                throw failure;
            }
        );
        var policy = createPolicy(
            configuration,
            Set.of(FluidPortMode.INPUT, FluidPortMode.SERVICE, FluidPortMode.DISABLED)
        );

        RuntimeException actual = assertThrows(
            RuntimeException.class,
            () -> configuration.changeMode(INPUT, FluidPortMode.SERVICE, policy)
        );

        assertSame(failure, actual);
        assertEquals(FluidPortMode.SERVICE, configuration.getMode(INPUT));
        assertFalse(configuration.changeMode(INPUT, FluidPortMode.SERVICE, policy));
        assertEquals(List.of(INPUT), notifications);
    }
}
