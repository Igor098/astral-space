package ru.greatdragonx.astralspace.common.machine.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VisualVariantIdTest {
    @Test
    void shouldPreserveValueWithoutNormalization() {
        String value = "Mixed Case\tinternal\u2003space";

        assertEquals(value, new VisualVariantId(value).value());
    }

    @Test
    void shouldCompareIdsByValue() {
        VisualVariantId first = new VisualVariantId("off");
        VisualVariantId second = new VisualVariantId("off");

        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode()),
            () -> assertNotEquals(first, new VisualVariantId("off_other")),
            () -> assertNotEquals(first, new VisualVariantId("OFF"))
        );
    }

    @Test
    void shouldDistinguishIdentifierTypes() {
        assertAll(
            () -> assertNotEquals(new VisualVariantId("off"), new VisualSlotId("off")),
            () -> assertNotEquals(new VisualVariantId("off"), new VisualPortId("off"))
        );
    }

    @Test
    void shouldRejectNullValue() {
        assertThrows(NullPointerException.class, () -> new VisualVariantId(null));
    }

    @Test
    void shouldRejectBlankValues() {
        for (String value : List.of("", "   ", "\t\n", "\u2003")) {
            assertThrows(IllegalArgumentException.class, () -> new VisualVariantId(value));
        }
    }

    @Test
    void shouldRejectWhitespaceAtEdges() {
        for (String value : List.of(" off", "off ", "\toff", "off\n", "\u2003off", "off\u2003")) {
            assertThrows(IllegalArgumentException.class, () -> new VisualVariantId(value));
        }
    }

    @Test
    void shouldDecodeStringIdentifier() {
        DataResult<VisualVariantId> result = VisualVariantId.CODEC.parse(
            JsonOps.INSTANCE,
            new JsonPrimitive("off")
        );

        assertEquals(new VisualVariantId("off"), result.result().orElseThrow());
    }

    @Test
    void shouldEncodeIdentifierAsString() {
        VisualVariantId id = new VisualVariantId("off");
        JsonElement encoded = VisualVariantId.CODEC.encodeStart(JsonOps.INSTANCE, id)
            .result()
            .orElseThrow();

        assertEquals(new JsonPrimitive("off"), encoded);
    }

    @Test
    void shouldPreserveIdentifierAfterEncodingAndDecoding() {
        for (String value : List.of("off", "Mixed_Case", "internal space", "internal\tspace")) {
            VisualVariantId original = new VisualVariantId(value);
            JsonElement encoded = VisualVariantId.CODEC.encodeStart(JsonOps.INSTANCE, original)
                .result()
                .orElseThrow();

            assertEquals(
                original, VisualVariantId.CODEC.parse(JsonOps.INSTANCE, encoded)
                    .result()
                    .orElseThrow()
            );
        }
    }

    @Test
    void shouldRejectInvalidStringsDuringDecodingWithoutPartialResult() {
        for (String value : List.of("", "   ", " off", "off ", "\u2003off")) {
            DataResult<VisualVariantId> result = VisualVariantId.CODEC.parse(
                JsonOps.INSTANCE,
                new JsonPrimitive(value)
            );

            assertAll(
                () -> assertTrue(result.isError()),
                () -> assertTrue(result.result().isEmpty()),
                () -> assertTrue(result.resultOrPartial(message -> {
                }).isEmpty())
            );
        }
    }

    @Test
    void shouldRejectObjectDuringDecoding() {
        DataResult<VisualVariantId> result = VisualVariantId.CODEC.parse(
            JsonOps.INSTANCE,
            new JsonObject()
        );

        assertTrue(result.isError());
        assertTrue(result.resultOrPartial(message -> {
        }).isEmpty());
    }
}
