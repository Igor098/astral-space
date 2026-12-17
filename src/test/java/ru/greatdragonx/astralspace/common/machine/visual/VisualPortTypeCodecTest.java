package ru.greatdragonx.astralspace.common.machine.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class VisualPortTypeCodecTest {
    private static final Map<VisualPortType, String> NAMES = Map.of(
        VisualPortType.ENERGY,
        "energy",
        VisualPortType.FLUID,
        "fluid",
        VisualPortType.ITEM,
        "item",
        VisualPortType.GAS,
        "gas"
    );

    @Test
    void shouldCoverAllEnumConstants() {
        assertEquals(Set.of(VisualPortType.values()), NAMES.keySet());
        assertEquals(NAMES.size(), Set.copyOf(NAMES.values()).size());
    }

    @Test
    void shouldDecodeAllDeclaredNames() {
        NAMES.forEach((value, name) -> assertSame(
            value,
            VisualPortType.CODEC.parse(JsonOps.INSTANCE, new JsonPrimitive(name))
                .result()
                .orElseThrow()
        ));
    }

    @Test
    void shouldEncodeAllDeclaredNames() {
        NAMES.forEach((value, name) -> assertEquals(
            new JsonPrimitive(name),
            VisualPortType.CODEC.encodeStart(JsonOps.INSTANCE, value)
                .result()
                .orElseThrow()
        ));
    }

    @Test
    void shouldPreserveAllValuesAfterRoundTrip() {
        for (VisualPortType value : VisualPortType.values()) {
            JsonElement encoded = VisualPortType.CODEC.encodeStart(JsonOps.INSTANCE, value)
                .result()
                .orElseThrow();
            assertSame(
                value, VisualPortType.CODEC.parse(JsonOps.INSTANCE, encoded)
                    .result()
                    .orElseThrow()
            );
        }
    }

    @Test
    void shouldRejectUnknownNameWithExpectedMessage() {
        DataResult<VisualPortType> result = assertRejected(new JsonPrimitive("power"));

        assertTrue(result.error()
            .orElseThrow()
            .message()
            .contains("Unknown visual port type: power"));
    }

    @Test
    void shouldRejectDifferentCaseAndWhitespace() {
        assertAll(
            () -> assertRejected(new JsonPrimitive("ENERGY")),
            () -> assertRejected(new JsonPrimitive("Energy")),
            () -> assertRejected(new JsonPrimitive(" energy")),
            () -> assertRejected(new JsonPrimitive("energy ")),
            () -> assertRejected(new JsonPrimitive("")),
            () -> assertRejected(new JsonPrimitive("   "))
        );
    }

    @Test
    void shouldRejectNonStringJsonValues() {
        assertAll(
            () -> assertRejected(JsonNull.INSTANCE),
            () -> assertRejected(new JsonObject()),
            () -> assertRejected(new JsonPrimitive(0)),
            () -> assertRejected(new JsonPrimitive(true))
        );
    }

    private static DataResult<VisualPortType> assertRejected(JsonElement input) {
        DataResult<VisualPortType> result = VisualPortType.CODEC.parse(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertTrue(result.isError()),
            () -> assertTrue(result.result().isEmpty()),
            () -> assertTrue(result.resultOrPartial(message -> {
            }).isEmpty())
        );
        return result;
    }
}
