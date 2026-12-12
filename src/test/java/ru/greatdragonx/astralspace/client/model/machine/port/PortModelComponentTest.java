package ru.greatdragonx.astralspace.client.model.machine.port;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayoutPreset;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class PortModelComponentTest {
    private static final PortModelKey KEY = new PortModelKey(
        VisualPortType.ENERGY,
        MachineSide.BACK,
        new PortLayoutPreset(0.0f, 0.0f, 1.0f)
    );
    private static final BlockModelPart PART = new UnusedPart();
    private static final ModelBaker BAKER = new UnusedBaker();

    @Test
    void shouldAcceptEmptyResolvedResult() {
        assertEmpty(new PortModelComponent.ResolvedPorts(List.of(), Set.of()));
    }

    @Test
    void shouldPreserveResolvedPartAndKey() {
        var result = new PortModelComponent.ResolvedPorts(List.of(PART), Set.of(KEY));
        assertAll(
            () -> assertSame(PART, result.parts().getFirst()),
            () -> assertEquals(Set.of(KEY), result.selectedKeys())
        );
    }

    @Test
    void shouldCreateImmutableResolvedSnapshots() {
        List<BlockModelPart> parts = new ArrayList<>(List.of(PART));
        Set<PortModelKey> keys = new HashSet<>(Set.of(KEY));
        var result = new PortModelComponent.ResolvedPorts(parts, keys);
        parts.clear();
        keys.clear();
        assertAll(
            () -> assertEquals(List.of(PART), result.parts()),
            () -> assertEquals(Set.of(KEY), result.selectedKeys()),
            () -> assertThrows(UnsupportedOperationException.class, () -> result.parts().clear()),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> result.selectedKeys().clear()
            )
        );
    }

    @Test
    void shouldRejectMismatchedResolvedCounts() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new PortModelComponent.ResolvedPorts(List.of(PART), Set.of())
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> new PortModelComponent.ResolvedPorts(List.of(), Set.of(KEY))
            )
        );
    }

    @Test
    void shouldRejectNullResolvedArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelComponent.ResolvedPorts(null, Set.of())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelComponent.ResolvedPorts(List.of(), null)
            )
        );
    }

    @Test
    void shouldRejectNullResolvedElements() {
        List<BlockModelPart> parts = new ArrayList<>();
        parts.add(null);
        Set<PortModelKey> keys = new HashSet<>();
        keys.add(null);
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelComponent.ResolvedPorts(parts, Set.of(KEY))
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelComponent.ResolvedPorts(List.of(PART), keys)
            )
        );
    }

    @Test
    void shouldRejectNullBakeArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> PortModelComponent.bake(null, BlockModelRotation.IDENTITY, Map.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> PortModelComponent.bake(BAKER, null, Map.of())
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> PortModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, null)
            )
        );
    }

    @Test
    void shouldRejectNullDefinitionEntriesBeforeBaking() {
        var definition = new PortModelDefinition(
            Identifier.fromNamespaceAndPath(
                "astralspace",
                "block/test"
            ), Set.of(MachineSide.BACK)
        );
        Map<VisualPortType, PortModelDefinition> nullKey = new HashMap<>();
        nullKey.put(null, definition);
        Map<VisualPortType, PortModelDefinition> nullValue = new HashMap<>();
        nullValue.put(VisualPortType.ITEM, definition);
        nullValue.put(VisualPortType.ENERGY, null);
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> PortModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, nullKey)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> PortModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, nullValue)
            )
        );
    }

    @Test
    void shouldResolveEmptyComponentWithoutBaking() {
        assertEmpty(emptyComponent().resolve(List.of()));
    }

    @Test
    void shouldIgnoreAllTypesAndSidesWhenDefinitionsAreEmpty() {
        var component = emptyComponent();
        List<VisualPort> ports = new ArrayList<>();
        for (VisualPortType type : VisualPortType.values()) {
            for (MachineSide side : MachineSide.values()) {
                ports.add(port(type.name() + "." + side.name(), type, side));
            }
        }
        assertEmpty(component.resolve(ports));
    }

    @Test
    void shouldFilterUnsupportedPortsBeforeLayoutValidation() {
        var duplicate = port("duplicate", VisualPortType.ENERGY, MachineSide.BACK);
        var ports = List.of(
            duplicate,
            duplicate,
            port("third", VisualPortType.ITEM, MachineSide.BACK)
        );
        // If unsupported ports reached PortLayout, this list would be rejected.
        assertEmpty(emptyComponent().resolve(ports));
    }

    @Test
    void shouldNotModifyInputPorts() {
        var component = emptyComponent();
        List<VisualPort> ports = new ArrayList<>(List.of(
            port(
                "item",
                VisualPortType.ITEM,
                MachineSide.TOP
            ),
            port("energy", VisualPortType.ENERGY, MachineSide.BACK)
        ));
        List<VisualPort> snapshot = List.copyOf(ports);
        assertEmpty(component.resolve(ports));
        assertEquals(snapshot, ports);
    }

    @Test
    void shouldRejectNullVisualPortsList() {
        var component = emptyComponent();
        assertThrows(NullPointerException.class, () -> component.resolve(null));
    }

    @Test
    void shouldRejectNullVisualPortEvenWhenNothingIsSupported() {
        var component = emptyComponent();
        List<VisualPort> ports = new ArrayList<>();
        ports.add(port("ignored", VisualPortType.ENERGY, MachineSide.BACK));
        ports.add(null);
        assertThrows(NullPointerException.class, () -> component.resolve(ports));
    }

    @Test
    void shouldNotRetainMutableDefinitions() {
        Map<VisualPortType, PortModelDefinition> definitions = new HashMap<>();
        var component = PortModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, definitions);
        definitions.put(
            VisualPortType.ENERGY,
            new PortModelDefinition(
                Identifier.fromNamespaceAndPath("astralspace", "block/test"),
                Set.of(MachineSide.BACK)
            )
        );
        assertEmpty(component.resolve(List.of(port(
            "energy",
            VisualPortType.ENERGY,
            MachineSide.BACK
        ))));
    }

    private static PortModelComponent emptyComponent() {
        return PortModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, Map.of());
    }

    private static VisualPort port(String id, VisualPortType type, MachineSide side) {
        return new VisualPort(new VisualPortId(id), type, side);
    }

    private static void assertEmpty(PortModelComponent.ResolvedPorts result) {
        assertAll(
            () -> assertTrue(result.parts().isEmpty()),
            () -> assertTrue(result.selectedKeys().isEmpty())
        );
    }

    // These stand-ins deliberately fail if rendering or baking is invoked.
    // They exercise only collection contracts and the empty-component path.
    private static final class UnusedPart implements BlockModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            throw new AssertionError("Unexpected geometry access");
        }

        @Override
        public boolean useAmbientOcclusion() {
            throw new AssertionError("Unexpected ambient occlusion access");
        }

        @Override
        public TextureAtlasSprite particleIcon() {
            throw new AssertionError("Unexpected particle sprite access");
        }
    }

    private static final class UnusedBaker implements ModelBaker {
        @Override
        public ResolvedModel getModel(Identifier id) {
            throw new AssertionError("Unexpected model lookup");
        }

        @Override
        public BlockModelPart missingBlockModelPart() {
            throw new AssertionError("Unexpected missing model access");
        }

        @Override
        public SpriteGetter sprites() {
            throw new AssertionError("Unexpected sprite lookup");
        }

        @Override
        public PartCache parts() {
            throw new AssertionError("Unexpected part cache access");
        }

        @Override
        public <T> T compute(SharedOperationKey<T> key) {
            throw new AssertionError("Unexpected shared operation");
        }
    }
}
