package ru.greatdragonx.astralspace.client.model.machine.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class VariantSlotDefinitionTest {
    private static final VisualVariantId OFF = new VisualVariantId("off");
    private static final VisualVariantId RUNNING = new VisualVariantId("running_normal");
    private static final Identifier OFF_MODEL = Identifier.fromNamespaceAndPath(
        "astralspace",
        "block/coal_generator/front_off"
    );
    private static final Identifier RUNNING_MODEL = Identifier.fromNamespaceAndPath(
        "astralspace",
        "block/coal_generator/front_running"
    );
    private static final String VALID_JSON = """
        {
          "default": "off",
          "variants": {
            "off": "astralspace:block/coal_generator/front_off",
            "running_normal": "astralspace:block/coal_generator/front_running"
          }
        }
        """;

    @Test
    void shouldCreateDefinitionWithDeclaredDefault() {
        VariantSlotDefinition definition = createDefinition();

        assertAll(
            () -> assertEquals(OFF, definition.defaultVariant()),
            () -> assertEquals(
                Map.of(OFF, OFF_MODEL, RUNNING, RUNNING_MODEL),
                definition.variants()
            )
        );
    }

    @Test
    void shouldSupportSingleVariant() {
        VariantSlotDefinition definition = new VariantSlotDefinition(OFF, Map.of(OFF, OFF_MODEL));

        assertEquals(Map.of(OFF, OFF_MODEL), definition.variants());
    }

    @Test
    void shouldCreateImmutableSnapshot() {
        Map<VisualVariantId, Identifier> source = new HashMap<>(Map.of(OFF, OFF_MODEL));
        VariantSlotDefinition definition = new VariantSlotDefinition(OFF, source);
        source.clear();
        source.put(RUNNING, RUNNING_MODEL);

        assertAll(
            () -> assertEquals(Map.of(OFF, OFF_MODEL), definition.variants()), () -> assertThrows(
                UnsupportedOperationException.class,
                () -> definition.variants().put(RUNNING, RUNNING_MODEL)
            )
        );
    }

    @Test
    void shouldRejectNullArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantSlotDefinition(null, Map.of(OFF, OFF_MODEL))
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantSlotDefinition(OFF, null)
            )
        );
    }

    @Test
    void shouldRejectNullMapEntries() {
        Map<VisualVariantId, Identifier> nullKey = new HashMap<>(Map.of(OFF, OFF_MODEL));
        nullKey.put(null, RUNNING_MODEL);
        Map<VisualVariantId, Identifier> nullValue = new HashMap<>(Map.of(OFF, OFF_MODEL));
        nullValue.put(RUNNING, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantSlotDefinition(OFF, nullKey)
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new VariantSlotDefinition(OFF, nullValue)
            )
        );
    }

    @Test
    void shouldRejectEmptyVariants() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new VariantSlotDefinition(OFF, Map.of())
        );
    }

    @Test
    void shouldRejectUndefinedDefault() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new VariantSlotDefinition(OFF, Map.of(RUNNING, RUNNING_MODEL))
        );
    }

    @Test
    void shouldDecodeDeclaredVariants() {
        VariantSlotDefinition decoded = VariantSlotDefinition.CODEC.parse(
            JsonOps.INSTANCE,
            JsonParser.parseString(VALID_JSON)
        ).result().orElseThrow();

        assertEquals(createDefinition(), decoded);
    }

    @Test
    void shouldEncodeDefinitionUsingDeclaredJsonFields() {
        JsonElement encoded = VariantSlotDefinition.CODEC.encodeStart(
            JsonOps.INSTANCE,
            createDefinition()
        ).result().orElseThrow();

        assertEquals(JsonParser.parseString(VALID_JSON), encoded);
    }

    @Test
    void shouldPreserveDefinitionAfterEncodingAndDecoding() {
        VariantSlotDefinition original = createDefinition();
        JsonElement encoded = VariantSlotDefinition.CODEC.encodeStart(JsonOps.INSTANCE, original)
            .result()
            .orElseThrow();

        assertEquals(
            original, VariantSlotDefinition.CODEC.parse(JsonOps.INSTANCE, encoded)
                .result()
                .orElseThrow()
        );
    }

    @Test
    void shouldRejectMissingRequiredFields() {
        assertAll(
            () -> assertRejected("""
                {"variants":{"off":"astralspace:block/off"}}
                """), () -> assertRejected("""
                {"default":"off"}
                """)
        );
    }

    @Test
    void shouldRejectEmptyVariantsDuringDecoding() {
        assertRejected("""
            {"default":"off","variants":{}}
            """);
    }

    @Test
    void shouldRejectUndefinedDefaultDuringDecoding() {
        assertRejected("""
            {"default":"missing","variants":{"off":"astralspace:block/off"}}
            """);
    }

    @Test
    void shouldRejectInvalidDefaultIdentifier() {
        assertRejected("""
            {"default":" off","variants":{"off":"astralspace:block/off"}}
            """);
    }

    @Test
    void shouldRejectPartiallyDecodedMapWithInvalidVariantId() {
        assertRejected("""
            {
              "default":"off",
              "variants":{
                "off":"astralspace:block/off",
                " invalid":"astralspace:block/running"
              }
            }
            """);
    }

    @Test
    void shouldRejectPartiallyDecodedMapWithInvalidModelId() {
        assertRejected("""
            {
              "default":"off",
              "variants":{
                "off":"astralspace:block/off",
                "running":"astralspace:block/INVALID"
              }
            }
            """);
    }

    @Test
    void shouldRejectInvalidVariantsFieldType() {
        assertRejected("""
            {"default":"off","variants":[]}
            """);
    }

    private static VariantSlotDefinition createDefinition() {
        return new VariantSlotDefinition(OFF, Map.of(OFF, OFF_MODEL, RUNNING, RUNNING_MODEL));
    }

    private static void assertRejected(String json) {
        DataResult<VariantSlotDefinition> result =
            VariantSlotDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));

        assertAll(
            () -> assertTrue(result.isError()),
            () -> assertTrue(result.result().isEmpty()),
            () -> assertTrue(result.resultOrPartial(message -> {
            }).isEmpty())
        );
    }
}
