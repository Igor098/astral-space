package ru.greatdragonx.astralspace.client.model.machine.port;

import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayout;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayoutPreset;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortPlacement;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PortModelKeyTest {
    private static final PortLayout LAYOUT = new PortLayout();
    private static final PortLayoutPreset CENTER = new PortLayoutPreset(0.0f, 0.0f, 1.0f);
    private static final PortLayoutPreset UPPER = new PortLayoutPreset(0.0f, 0.1375f, 0.6f);
    private static final PortLayoutPreset LOWER = new PortLayoutPreset(0.0f, -0.1375f, 0.6f);

    @Test
    void shouldPreserveKeyComponents() {
        var key = new PortModelKey(VisualPortType.ENERGY, MachineSide.FRONT, UPPER);
        assertAll(
            () -> assertEquals(VisualPortType.ENERGY, key.type()),
            () -> assertEquals(MachineSide.FRONT, key.side()),
            () -> assertEquals(UPPER, key.preset())
        );
    }

    @Test
    void shouldRejectNullComponents() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelKey(null, MachineSide.BACK, CENTER)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelKey(VisualPortType.ENERGY, null, CENTER)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelKey(VisualPortType.ENERGY, MachineSide.BACK, null)
            )
        );
    }

    @Test
    void shouldRejectNullPlacement() {
        assertThrows(NullPointerException.class, () -> PortModelKey.fromPlacement(null));
    }

    @Test
    void shouldPreserveAllPlacementParameters() {
        var port = port("test", VisualPortType.ITEM, MachineSide.TOP);
        var placement = new PortPlacement(port, -0.25f, 0.125f, 0.75f);
        assertEquals(
            new PortModelKey(
                VisualPortType.ITEM,
                MachineSide.TOP,
                new PortLayoutPreset(-0.25f, 0.125f, 0.75f)
            ),
            PortModelKey.fromPlacement(placement)
        );
    }

    @Test
    void shouldIgnoreVisualPortIdentity() {
        var first = new PortPlacement(
            port("first", VisualPortType.ENERGY, MachineSide.BACK),
            0.0f,
            0.0f,
            1.0f
        );
        var second = new PortPlacement(
            port("second", VisualPortType.ENERGY, MachineSide.BACK),
            0.0f,
            0.0f,
            1.0f
        );
        assertEquals(PortModelKey.fromPlacement(first), PortModelKey.fromPlacement(second));
    }

    @Test
    void shouldUseValueEqualityForPresetsAndMapLookup() {
        var first = new PortModelKey(VisualPortType.ENERGY, MachineSide.BACK, CENTER);
        var second = new PortModelKey(
            VisualPortType.ENERGY,
            MachineSide.BACK,
            new PortLayoutPreset(0.0f, 0.0f, 1.0f)
        );
        Map<PortModelKey, String> models = new HashMap<>();
        models.put(first, "model");
        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode()),
            () -> assertEquals("model", models.get(second))
        );
    }

    @Test
    void shouldDistinguishTypeSideAndEachGeometricParameter() {
        var base = new PortModelKey(VisualPortType.ENERGY, MachineSide.BACK, CENTER);
        assertAll(
            () -> assertNotEquals(
                base,
                new PortModelKey(VisualPortType.ITEM, MachineSide.BACK, CENTER)
            ),
            () -> assertNotEquals(
                base,
                new PortModelKey(VisualPortType.ENERGY, MachineSide.FRONT, CENTER)
            ),
            () -> assertNotEquals(
                base,
                new PortModelKey(
                    VisualPortType.ENERGY,
                    MachineSide.BACK,
                    new PortLayoutPreset(0.1f, 0.0f, 1.0f)
                )
            ),
            () -> assertNotEquals(
                base,
                new PortModelKey(
                    VisualPortType.ENERGY,
                    MachineSide.BACK,
                    new PortLayoutPreset(0.0f, 0.1f, 1.0f)
                )
            ),
            () -> assertNotEquals(
                base,
                new PortModelKey(
                    VisualPortType.ENERGY,
                    MachineSide.BACK,
                    new PortLayoutPreset(0.0f, 0.0f, 0.6f)
                )
            )
        );
    }

    @Test
    void shouldCreateDistinctKeysForAllSupportedCombinations() {
        Set<PortModelKey> keys = new HashSet<>();
        for (VisualPortType type : VisualPortType.values()) {
            for (MachineSide side : MachineSide.values()) {
                for (PortLayoutPreset preset : LAYOUT.supportedPresets()) {
                    assertTrue(keys.add(new PortModelKey(type, side, preset)));
                }
            }
        }
        assertEquals(
            VisualPortType.values().length *
                MachineSide.values().length *
                LAYOUT.supportedPresets().size(), keys.size()
        );
    }

    @Test
    void shouldMatchBakedKeysForSinglePortOnEverySideAndType() {
        for (VisualPortType type : VisualPortType.values()) {
            for (MachineSide side : MachineSide.values()) {
                var placements = LAYOUT.arrange(List.of(port("single", type, side)));
                assertEquals(1, placements.size());
                assertEquals(
                    new PortModelKey(type, side, CENTER),
                    PortModelKey.fromPlacement(placements.getFirst())
                );
            }
        }
    }

    @Test
    void shouldMatchUpperAndLowerKeysRegardlessOfInputOrder() {
        var energy = port("energy", VisualPortType.ENERGY, MachineSide.BACK);
        var item = port("item", VisualPortType.ITEM, MachineSide.BACK);
        var expected = List.of(
            new PortModelKey(VisualPortType.ENERGY, MachineSide.BACK, UPPER),
            new PortModelKey(VisualPortType.ITEM, MachineSide.BACK, LOWER)
        );
        assertAll(
            () -> assertEquals(
                expected, LAYOUT.arrange(List.of(energy, item))
                    .stream()
                    .map(PortModelKey::fromPlacement)
                    .toList()
            ), () -> assertEquals(
                expected, LAYOUT.arrange(List.of(item, energy))
                    .stream()
                    .map(PortModelKey::fromPlacement)
                    .toList()
            )
        );
    }

    @Test
    void shouldDistinguishTwoPlacementsOfSameType() {
        var first = port("a", VisualPortType.ITEM, MachineSide.TOP);
        var second = port("b", VisualPortType.ITEM, MachineSide.TOP);
        var placements = LAYOUT.arrange(List.of(second, first));
        assertEquals(
            List.of(
                new PortModelKey(VisualPortType.ITEM, MachineSide.TOP, UPPER),
                new PortModelKey(VisualPortType.ITEM, MachineSide.TOP, LOWER)
            ), placements.stream().map(PortModelKey::fromPlacement).toList()
        );
    }

    private static VisualPort port(String id, VisualPortType type, MachineSide side) {
        return new VisualPort(new VisualPortId(id), type, side);
    }
}
