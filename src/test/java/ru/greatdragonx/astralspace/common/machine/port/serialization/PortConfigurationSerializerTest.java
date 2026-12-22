package ru.greatdragonx.astralspace.common.machine.port.serialization;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.port.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static ru.greatdragonx.astralspace.common.machine.port.PortRules.ConfigurationType.CONFIGURABLE;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationNbtTestSupport.*;
import static ru.greatdragonx.astralspace.common.machine.port.serialization.PortConfigurationSerializerTest.TestMode.*;

class PortConfigurationSerializerTest {
    private static final String KEY = "test_ports";
    private static final TestPortId VERSION = new TestPortId("version");
    private static final TestPortId MODES = new TestPortId("modes");
    private static final TestPortId OTHER = new TestPortId("other");
    private static final TestPortId UNKNOWN = new TestPortId("unknown");
    private static final PortRules<TestPortId, TestMode> RULES = new PortRules<>(
        CONFIGURABLE, List.of(
            new PortRule<>(VERSION, INPUT, Set.of(INPUT, OUTPUT, OFF)),
            new PortRule<>(MODES, OUTPUT, Set.of(OUTPUT, OFF)),
            new PortRule<>(OTHER, INPUT, Set.of(INPUT, OFF))
        )
    );

    @Test
    void shouldSaveVersionAndExactModeNamesUnderSuppliedKey() {
        Fixture f = new Fixture();
        f.restoreNonDefaults();
        TagValueOutput output = newOutput();
        output.putString("unrelated", "preserved");

        PortConfigurationSerializer.save(output, KEY, f.configuration);
        CompoundTag root = output.buildResult();
        CompoundTag modes = assertVersionedModes(root, KEY);
        assertEquals(3, modes.size());
        assertEquals(StringTag.valueOf("OUTPUT"), modes.get("version"));
        assertEquals(StringTag.valueOf("OFF"), modes.get("modes"));
        assertEquals(StringTag.valueOf("OFF"), modes.get("other"));
        assertEquals(StringTag.valueOf("preserved"), root.get("unrelated"));
        assertEquals(2, root.size());
        assertEquals(Map.of(VERSION, OUTPUT, MODES, OFF, OTHER, OFF), f.configuration.snapshot());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldSaveVersionWithEmptyModesForEmptyConfiguration() {
        Fixture f = new Fixture(new PortRules<>(CONFIGURABLE, List.of()));
        CompoundTag root = f.save();
        assertEquals(1, root.size());
        assertTrue(assertVersionedModes(root, KEY).isEmpty());

        f.load(root);
        assertTrue(f.configuration.snapshot().isEmpty());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRoundTripIndependentlyOfAvailabilityWithoutCallbacks() {
        Fixture source = new Fixture();
        source.restoreNonDefaults();
        Fixture target = new Fixture();

        CompoundTag root = source.save();
        target.load(root);

        assertEquals(source.configuration.snapshot(), target.configuration.snapshot());
        assertEquals(root, target.save());
        assertTrue(source.events.isEmpty());
        assertTrue(target.events.isEmpty());
    }

    @Test
    void shouldRestoreDefaultsForMissingSectionEvenIfLegacySectionExists() {
        Fixture f = new Fixture();
        f.restoreNonDefaults();
        CompoundTag root = new CompoundTag();
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("version", 1);
        legacy.put("ports", new ListTag());
        root.put("astralspace_energy_ports", legacy);

        f.load(root);

        assertEquals(RULES.defaultModes(), f.configuration.snapshot());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRestoreFreshDefaultsForMissingModesAndIgnoreUnknownIds() {
        Fixture f = new Fixture();
        f.restoreNonDefaults();
        CompoundTag modes = new CompoundTag();
        modes.putString(MODES.value(), "OFF");
        modes.putInt(UNKNOWN.value(), 17);

        f.load(rootWithSection(versionedModes(modes)));

        assertEquals(Map.of(VERSION, INPUT, MODES, OFF, OTHER, INPUT), f.configuration.snapshot());
        assertEquals(OFF, f.configuration.getMode(UNKNOWN));
        assertFalse(assertVersionedModes(f.save(), KEY).contains(UNKNOWN.value()));

        f.load(rootWithSection(versionedModes(new CompoundTag())));
        assertEquals(RULES.defaultModes(), f.configuration.snapshot());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldUseConfiguredFailureModeForMalformedSectionsAndMetadata() {
        CompoundTag flat = new CompoundTag();
        flat.putString(VERSION.value(), "OUTPUT");
        flat.putString(OTHER.value(), "INPUT");
        CompoundTag noVersion = new CompoundTag();
        noVersion.put("modes", new CompoundTag());
        CompoundTag longVersion = versionedModes(new CompoundTag());
        longVersion.putLong("version", 1L);
        CompoundTag stringVersion = versionedModes(new CompoundTag());
        stringVersion.putString("version", "1");
        CompoundTag byteVersion = versionedModes(new CompoundTag());
        byteVersion.putByte("version", (byte) 1);
        CompoundTag noModes = new CompoundTag();
        noModes.putInt("version", 1);
        CompoundTag wrongModes = versionedModes(new CompoundTag());
        wrongModes.put("modes", new ListTag());

        for (Tag section : List.of(
            StringTag.valueOf("broken"),
            new ListTag(),
            new CompoundTag(),
            flat,
            noVersion,
            longVersion,
            stringVersion,
            byteVersion,
            noModes,
            wrongModes
        )) {
            Fixture f = new Fixture();
            f.restoreNonDefaults();

            f.load(rootWithSection(section));

            assertEquals(Map.of(VERSION, OFF, MODES, OFF, OTHER, OFF), f.configuration.snapshot());
            assertTrue(f.events.isEmpty());
        }
    }

    @Test
    void shouldDisableOnlyInvalidKnownModeAndNotAffectOtherPorts() {
        for (Tag invalid : List.of(
            StringTag.valueOf("output"),
            StringTag.valueOf(" OUTPUT"),
            StringTag.valueOf("OUTPUT "),
            StringTag.valueOf(""),
            StringTag.valueOf("UNKNOWN"),
            IntTag.valueOf(1),
            new CompoundTag(),
            new ListTag()
        )) {
            Fixture f = new Fixture();
            CompoundTag modes = new CompoundTag();
            modes.put(VERSION.value(), invalid);
            modes.putString(MODES.value(), "OUTPUT");

            f.load(rootWithSection(versionedModes(modes)));

            assertEquals(Map.of(VERSION, OFF, MODES, OUTPUT, OTHER, INPUT), f.configuration.snapshot());
            assertTrue(f.events.isEmpty());
        }
    }

    @Test
    void shouldRejectForbiddenModeAndRetainValidModes() {
        Fixture f = new Fixture();
        CompoundTag modes = new CompoundTag();
        modes.putString(VERSION.value(), "OUTPUT");
        modes.putString(MODES.value(), "INPUT");
        modes.putString(OTHER.value(), "INPUT");

        f.load(rootWithSection(versionedModes(modes)));

        assertEquals(Map.of(VERSION, OUTPUT, MODES, OFF, OTHER, INPUT), f.configuration.snapshot());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRejectUnsupportedVersionsBeforeRestoringAnyModes() {
        Fixture f = new Fixture();
        f.restoreNonDefaults();
        Map<TestPortId, TestMode> before = f.configuration.snapshot();

        for (int version : List.of(-1, 0, 2, Integer.MAX_VALUE)) {
            CompoundTag section = new CompoundTag();
            section.putInt("version", version);
            for (Tag modes : List.of(new CompoundTag(), StringTag.valueOf("broken"))) {
                section.put("modes", modes);
                assertUnsupportedVersion(f, section, version);
                assertEquals(before, f.configuration.snapshot());
            }
            section.remove("modes");
            assertUnsupportedVersion(f, section, version);
            assertEquals(before, f.configuration.snapshot());
        }
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRejectUnsupportedVersionEvenForEmptyConfiguration() {
        Fixture f = new Fixture(new PortRules<>(CONFIGURABLE, List.of()));
        assertUnsupportedVersion(f, versionedModes(2, new CompoundTag()), 2);
        assertTrue(f.configuration.snapshot().isEmpty());
        assertTrue(f.events.isEmpty());
    }

    @Test
    void shouldRejectNullArgumentsBeforeChangingConfigurationOrWritingData() {
        Fixture f = new Fixture();
        f.restoreNonDefaults();
        Map<TestPortId, TestMode> before = f.configuration.snapshot();
        TagValueOutput output = newOutput();
        ValueInput input = newInput(new CompoundTag());

        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.save(null, KEY, f.configuration));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.save(output, null, f.configuration));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.save(output, KEY, null));

        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.load(null, KEY, f.rules, f.configuration, f.policy));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.load(input, null, f.rules, f.configuration, f.policy));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.load(input, KEY, null, f.configuration, f.policy));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.load(input, KEY, f.rules, null, f.policy));
        assertThrows(NullPointerException.class,
            () -> PortConfigurationSerializer.load(input, KEY, f.rules, f.configuration, null));

        assertTrue(output.buildResult().isEmpty());
        assertEquals(before, f.configuration.snapshot());
        assertTrue(f.events.isEmpty());
    }

    private static void assertUnsupportedVersion(Fixture f, CompoundTag section, int version) {
        IllegalStateException failure = assertThrows(
            IllegalStateException.class,
            () -> f.load(rootWithSection(section))
        );
        assertEquals(
            "Unsupported port configuration version for section '" +
                KEY +
                "': expected 1, got " +
                version,
            failure.getMessage()
        );
    }

    private static CompoundTag rootWithSection(Tag section) {
        CompoundTag root = new CompoundTag();
        root.put(KEY, section);
        return root;
    }

    private static TagValueOutput newOutput() {
        return TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);
    }

    private static ValueInput newInput(CompoundTag root) {
        return TagValueInput.create(
            ProblemReporter.DISCARDING,
            HolderLookup.Provider.create(Stream.empty()),
            root
        );
    }

    private record TestPortId(@NonNull String value) implements PortId<TestMode> {}

    enum TestMode implements PortMode {
        INPUT,
        OUTPUT,
        OFF;

        @Override
        public boolean allowsInsert() {
            return this == INPUT;
        }

        @Override
        public boolean allowsExtract() {
            return this == OUTPUT;
        }
    }

    private static final class Fixture {
        final PortRules<TestPortId, TestMode> rules;
        final List<TestPortId> events = new ArrayList<>();
        final PortConfiguration<TestPortId, TestMode> configuration;
        final PortPolicy<TestPortId, TestMode> policy;

        Fixture() {
            this(RULES);
        }

        Fixture(PortRules<TestPortId, TestMode> rules) {
            this.rules = rules;
            this.configuration = new PortConfiguration<>(rules.defaultModes(), OFF, this.events::add);
            this.policy = new ConfigurablePortPolicy<>(
                rules.allowedModes(),
                OFF,
                this.configuration::getMode,
                portId -> {
                    throw new AssertionError("Unexpected availability check: " + portId);
                }
            );
        }

        void restoreNonDefaults() {
            this.configuration.restoreModes(
                Map.of(VERSION, OUTPUT, MODES, OFF, OTHER, OFF),
                this.policy
            );
        }

        CompoundTag save() {
            TagValueOutput output = newOutput();
            PortConfigurationSerializer.save(output, KEY, this.configuration);
            return output.buildResult();
        }

        void load(CompoundTag root) {
            PortConfigurationSerializer.load(
                newInput(root),
                KEY,
                this.rules,
                this.configuration,
                this.policy
            );
        }
    }
}
