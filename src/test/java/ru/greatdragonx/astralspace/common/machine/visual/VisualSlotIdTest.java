package ru.greatdragonx.astralspace.common.machine.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VisualSlotIdTest {
    @Test
    void shouldPreserveValueWithoutNormalization() {
        String value = "Mixed Case\tinternal\u2003space";

        assertEquals(value, new VisualSlotId(value).value());
    }

    @Test
    void shouldCompareIdsByValue() {
        VisualSlotId first = new VisualSlotId("front");
        VisualSlotId second = new VisualSlotId("front");

        assertAll(
            () -> assertEquals(first, second),
            () -> assertEquals(first.hashCode(), second.hashCode()),
            () -> assertNotEquals(first, new VisualSlotId("front_other")),
            () -> assertNotEquals(first, new VisualSlotId("FRONT"))
        );
    }

    @Test
    void shouldDistinguishIdentifierTypes() {
        assertAll(
            () -> assertNotEquals(new VisualSlotId("front"), new VisualVariantId("front")),
            () -> assertNotEquals(new VisualSlotId("front"), new VisualPortId("front"))
        );
    }

    @Test
    void shouldRejectNullValue() {
        assertThrows(NullPointerException.class, () -> new VisualSlotId(null));
    }

    @Test
    void shouldRejectBlankValues() {
        for (String value : List.of("", "   ", "\t\n", "\u2003")) {
            assertThrows(IllegalArgumentException.class, () -> new VisualSlotId(value));
        }
    }

    @Test
    void shouldRejectWhitespaceAtEdges() {
        for (String value : List.of(
            " front",
            "front ",
            "\tfront",
            "front\n",
            "\u2003front",
            "front\u2003"
        )) {
            assertThrows(IllegalArgumentException.class, () -> new VisualSlotId(value));
        }
    }

    @Test
    void shouldDecodeStringIdentifier() {
        DataResult<VisualSlotId> result = VisualSlotId.CODEC.parse(
            JsonOps.INSTANCE,
            new JsonPrimitive("front")
        );

        assertEquals(new VisualSlotId("front"), result.result().orElseThrow());
    }

    @Test
    void shouldEncodeIdentifierAsString() {
        VisualSlotId id = new VisualSlotId("front");
        JsonElement encoded = VisualSlotId.CODEC.encodeStart(JsonOps.INSTANCE, id)
            .result()
            .orElseThrow();

        assertEquals(new JsonPrimitive("front"), encoded);
    }

    @Test
    void shouldPreserveIdentifierAfterEncodingAndDecoding() {
        for (String value : List.of("front", "Mixed_Case", "internal space", "internal\tspace")) {
            VisualSlotId original = new VisualSlotId(value);
            JsonElement encoded = VisualSlotId.CODEC.encodeStart(JsonOps.INSTANCE, original)
                .result()
                .orElseThrow();

            assertEquals(
                original, VisualSlotId.CODEC.parse(JsonOps.INSTANCE, encoded)
                    .result()
                    .orElseThrow()
            );
        }
    }

    @Test
    void shouldRejectInvalidStringsDuringDecodingWithoutPartialResult() {
        for (String value : List.of("", "   ", " front", "front ", "\u2003front")) {
            DataResult<VisualSlotId> result = VisualSlotId.CODEC.parse(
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
        DataResult<VisualSlotId> result = VisualSlotId.CODEC.parse(
            JsonOps.INSTANCE,
            new JsonObject()
        );

        assertTrue(result.isError());
        assertTrue(result.resultOrPartial(message -> {
        }).isEmpty());
    }
}
