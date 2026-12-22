package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.FIXED;

class PortRuntimeValidatorTest {
    private static final TestPortId A = new TestPortId("test.a");
    private static final TestPortId B = new TestPortId("test.b");
    private static final TestPortId C = new TestPortId("test.c");

    // RPVALID-01
    @Test
    void shouldAcceptMatchingIdSetsRegardlessOfOrder() {
        for (var type : PortRules.ConfigurationType.values()) {
            var rules = rules(type);
            assertDoesNotThrow(() ->
                PortRuntimeValidator.validate(rules, topology(B, A), TestMode.DISABLED));
            assertDoesNotThrow(() ->
                PortRuntimeValidator.validate(rules, topology(A, B), TestMode.DISABLED));
            PortRules<TestPortId, TestMode> empty = new PortRules<>(type, List.of());
            assertDoesNotThrow(() ->
                PortRuntimeValidator.validate(empty, topology(), TestMode.DISABLED));
        }
    }

    // RPVALID-01
    @Test
    void shouldRejectMissingExtraAndDifferentIds() {
        for (var type : PortRules.ConfigurationType.values()) {
            var rules = rules(type);
            assertAll(
                () -> assertThrows(IllegalArgumentException.class, () ->
                    PortRuntimeValidator.validate(rules, topology(A), TestMode.DISABLED)),
                () -> assertThrows(IllegalArgumentException.class, () ->
                    PortRuntimeValidator.validate(rules, topology(A, B, C), TestMode.DISABLED)),
                () -> assertThrows(IllegalArgumentException.class, () ->
                    PortRuntimeValidator.validate(rules, topology(A, C), TestMode.DISABLED))
            );
        }
    }

    // RPVALID-02
    @Test
    void shouldRejectNullArguments() {
        var rules = rules(FIXED);
        var topology = topology(A, B);

        assertAll(
            () -> assertThrows(NullPointerException.class, () ->
                PortRuntimeValidator.validate(null, topology, TestMode.DISABLED)),
            () -> assertThrows(NullPointerException.class, () ->
                PortRuntimeValidator.validate(rules, null, TestMode.DISABLED)),
            () -> assertThrows(NullPointerException.class, () ->
                PortRuntimeValidator.validate(rules, topology, null))
        );
    }

    // RPVALID-02
    @Test
    void shouldRejectAnyModeAllowingInsertionOrExtractionEvenForEmptyRules() {
        for (var type : PortRules.ConfigurationType.values()) {
            PortRules<TestPortId, TestMode> empty = new PortRules<>(type, List.of());
            for (TestMode mode : List.of(TestMode.INPUT, TestMode.OUTPUT, TestMode.BOTH)) {
                assertAll(
                    () -> assertThrows(IllegalArgumentException.class, () ->
                        PortRuntimeValidator.validate(rules(type), topology(A, B), mode)),
                    () -> assertThrows(IllegalArgumentException.class, () ->
                        PortRuntimeValidator.validate(empty, topology(), mode))
                );
            }
        }
    }

    // RPVALID-03
    @Test
    void shouldNotRequireDisabledModeInFixedRules() {
        var rules = rules(FIXED);
        assertAll(
            () -> assertDoesNotThrow(() ->
                PortRuntimeValidator.validate(rules, topology(A, B), TestMode.DISABLED)),
            () -> assertDoesNotThrow(() ->
                PortRuntimeValidator.validate(rules, topology(A, B), TestMode.OTHER_NEUTRAL))
        );
    }

    // RPVALID-03
    @Test
    void shouldRequireExactlyProvidedNeutralModeInEveryConfigurableRule() {
        PortRules<TestPortId, TestMode> rules = new PortRules<>(
            CONFIGURABLE, List.of(
            new PortRule<>(A, TestMode.INPUT, Set.of(
                TestMode.INPUT, TestMode.DISABLED, TestMode.OTHER_NEUTRAL)),
            new PortRule<>(B, TestMode.INPUT, Set.of(TestMode.INPUT, TestMode.DISABLED))
        )
        );
        var topology = topology(A, B);

        assertDoesNotThrow(() ->
            PortPolicyFactory.create(rules, TestMode.OTHER_NEUTRAL, id -> true, id -> {}));
        assertDoesNotThrow(() ->
            PortRuntimeValidator.validate(rules, topology, TestMode.DISABLED));
        assertThrows(IllegalArgumentException.class, () ->
            PortRuntimeValidator.validate(rules, topology, TestMode.OTHER_NEUTRAL));

        PortRules<TestPortId, TestMode> otherRules = new PortRules<>(
            CONFIGURABLE, List.of(
            new PortRule<>(A, TestMode.INPUT, Set.of(TestMode.INPUT, TestMode.OTHER_NEUTRAL)),
            new PortRule<>(B, TestMode.INPUT, Set.of(TestMode.INPUT, TestMode.OTHER_NEUTRAL))
        )
        );
        assertDoesNotThrow(() ->
            PortRuntimeValidator.validate(otherRules, topology, TestMode.OTHER_NEUTRAL));
        assertThrows(IllegalArgumentException.class, () ->
            PortRuntimeValidator.validate(otherRules, topology, TestMode.DISABLED));
    }

    private static PortRules<TestPortId, TestMode> rules(PortRules.ConfigurationType type) {
        Set<TestMode> modes = type == FIXED ?
            Set.of(TestMode.INPUT) : Set.of(TestMode.INPUT, TestMode.DISABLED);
        return new PortRules<>(
            type, List.of(
            new PortRule<>(A, TestMode.INPUT, modes),
            new PortRule<>(B, TestMode.INPUT, modes)
        )
        );
    }

    private static PortTopology<TestPortId> topology(TestPortId... ids) {
        List<PortPoint<TestPortId>> points = new ArrayList<>();
        for (int i = 0; i < ids.length; i++) {
            points.add(new PortPoint<>(ids[i], new BlockPos(i, 0, 0), Direction.NORTH));
        }
        return new PortTopology<>(points);
    }

    private record TestPortId(@NonNull String value) implements PortId<TestMode> {}

    private enum TestMode implements PortMode {
        INPUT(true, false),
        OUTPUT(false, true),
        BOTH(true, true),
        DISABLED(false, false),
        OTHER_NEUTRAL(false, false);

        private final boolean insert;
        private final boolean extract;

        TestMode(boolean insert, boolean extract) {
            this.insert = insert;
            this.extract = extract;
        }

        @Override
        public boolean allowsInsert() {
            return this.insert;
        }

        @Override
        public boolean allowsExtract() {
            return this.extract;
        }
    }
}
