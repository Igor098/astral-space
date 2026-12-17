package ru.greatdragonx.astralspace.client.model.machine.variant;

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
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class VariantModelComponentTest {
    private static final VisualSlotId FRONT = new VisualSlotId("front");
    private static final VisualVariantId OFF = new VisualVariantId("off");
    private static final BlockModelPart PART = new UnusedPart();
    private static final ModelBaker BAKER = new UnusedBaker();

    @Test
    void shouldAcceptEmptyResolvedResult() {
        var result = new VariantModelComponent.ResolvedVariants(List.of(), Map.of());

        assertAll(
            () -> assertTrue(result.parts().isEmpty()),
            () -> assertTrue(result.selectedVariants().isEmpty())
        );
    }

    @Test
    void shouldPreserveResolvedPartAndSelectedVariant() {
        var result = new VariantModelComponent.ResolvedVariants(List.of(PART), Map.of(FRONT, OFF));

        assertAll(
            () -> assertSame(PART, result.parts().getFirst()),
            () -> assertEquals(Map.of(FRONT, OFF), result.selectedVariants())
        );
    }

    @Test
    void shouldCreateImmutableResolvedSnapshots() {
        List<BlockModelPart> parts = new ArrayList<>(List.of(PART));
        Map<VisualSlotId, VisualVariantId> variants = new HashMap<>(Map.of(FRONT, OFF));
        var result = new VariantModelComponent.ResolvedVariants(parts, variants);

        parts.clear();
        variants.clear();

        assertAll(
            () -> assertEquals(List.of(PART), result.parts()),
            () -> assertEquals(Map.of(FRONT, OFF), result.selectedVariants()),
            () -> assertThrows(UnsupportedOperationException.class, () -> result.parts().clear()),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> result.selectedVariants().clear()
            )
        );
    }

    @Test
    void shouldRejectMismatchedResolvedCounts() {
        assertAll(
            () -> assertThrows(
                IllegalArgumentException.class,
                () -> new VariantModelComponent.ResolvedVariants(List.of(PART), Map.of())
            ), () -> assertThrows(
                IllegalArgumentException.class,
                () -> new VariantModelComponent.ResolvedVariants(List.of(), Map.of(FRONT, OFF))
            )
        );
    }

    @Test
    void shouldRejectNullResolvedArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantModelComponent.ResolvedVariants(null, Map.of())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new VariantModelComponent.ResolvedVariants(List.of(), null)
            )
        );
    }

    @Test
    void shouldRejectNullResolvedCollectionElements() {
        List<BlockModelPart> parts = new ArrayList<>();
        parts.add(null);
        Map<VisualSlotId, VisualVariantId> nullKey = new HashMap<>();
        nullKey.put(null, OFF);
        Map<VisualSlotId, VisualVariantId> nullValue = new HashMap<>();
        nullValue.put(FRONT, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantModelComponent.ResolvedVariants(parts, Map.of(FRONT, OFF))
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new VariantModelComponent.ResolvedVariants(List.of(PART), nullKey)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new VariantModelComponent.ResolvedVariants(List.of(PART), nullValue)
            )
        );
    }

    @Test
    void shouldRejectNullBakeArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> VariantModelComponent.bake(null, BlockModelRotation.IDENTITY, Map.of())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> VariantModelComponent.bake(BAKER, null, Map.of())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> VariantModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, null)
            )
        );
    }

    @Test
    void shouldRejectNullDefinitionsBeforeBaking() {
        VariantSlotDefinition definition = new VariantSlotDefinition(
            OFF,
            Map.of(OFF, Identifier.fromNamespaceAndPath("astralspace", "block/test"))
        );
        Map<VisualSlotId, VariantSlotDefinition> nullKey = new HashMap<>();
        nullKey.put(null, definition);
        Map<VisualSlotId, VariantSlotDefinition> nullValue = new HashMap<>();
        nullValue.put(FRONT, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> VariantModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, nullKey)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> VariantModelComponent.bake(BAKER, BlockModelRotation.IDENTITY, nullValue)
            )
        );
    }

    @Test
    void shouldResolveEmptyComponentWithoutBakingModels() {
        VariantModelComponent component = VariantModelComponent.bake(
            BAKER,
            BlockModelRotation.IDENTITY,
            Map.of()
        );
        var result = component.resolve(Map.of());

        assertAll(
            () -> assertTrue(result.parts().isEmpty()),
            () -> assertTrue(result.selectedVariants().isEmpty())
        );
    }

    @Test
    void shouldIgnoreUnknownSlotsInEmptyComponent() {
        VariantModelComponent component = VariantModelComponent.bake(
            BAKER,
            BlockModelRotation.IDENTITY,
            Map.of()
        );
        var result = component.resolve(Map.of(FRONT, OFF));

        assertAll(
            () -> assertTrue(result.parts().isEmpty()),
            () -> assertTrue(result.selectedVariants().isEmpty())
        );
    }

    @Test
    void shouldRejectNullVisualVariants() {
        VariantModelComponent component = VariantModelComponent.bake(
            BAKER,
            BlockModelRotation.IDENTITY,
            Map.of()
        );

        assertThrows(NullPointerException.class, () -> component.resolve(null));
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
