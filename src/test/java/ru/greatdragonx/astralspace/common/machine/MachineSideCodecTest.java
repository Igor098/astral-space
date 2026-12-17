package ru.greatdragonx.astralspace.common.machine;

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

class MachineSideCodecTest {
    private static final Map<MachineSide, String> NAMES = Map.of(
        MachineSide.FRONT,
        "front",
        MachineSide.BACK,
        "back",
        MachineSide.LEFT,
        "left",
        MachineSide.RIGHT,
        "right",
        MachineSide.TOP,
        "top",
        MachineSide.BOTTOM,
        "bottom"
    );

    @Test
    void shouldCoverAllEnumConstants() {
        assertEquals(Set.of(MachineSide.values()), NAMES.keySet());
        assertEquals(NAMES.size(), Set.copyOf(NAMES.values()).size());
    }

    @Test
    void shouldDecodeAllDeclaredNames() {
        NAMES.forEach((value, name) -> assertSame(
            value, MachineSide.CODEC.parse(
                    JsonOps.INSTANCE,
                    new JsonPrimitive(name)
                )
                .result()
                .orElseThrow()
        ));
    }

    @Test
    void shouldEncodeAllDeclaredNames() {
        NAMES.forEach((value, name) -> assertEquals(
            new JsonPrimitive(name),
            MachineSide.CODEC.encodeStart(JsonOps.INSTANCE, value)
                .result()
                .orElseThrow()
        ));
    }

    @Test
    void shouldPreserveAllValuesAfterRoundTrip() {
        for (MachineSide value : MachineSide.values()) {
            JsonElement encoded = MachineSide.CODEC.encodeStart(JsonOps.INSTANCE, value)
                .result()
                .orElseThrow();
            assertSame(
                value, MachineSide.CODEC.parse(JsonOps.INSTANCE, encoded)
                    .result()
                    .orElseThrow()
            );
        }
    }

    @Test
    void shouldRejectUnknownNameWithExpectedMessage() {
        DataResult<MachineSide> result = assertRejected(new JsonPrimitive("north"));

        assertTrue(result.error().orElseThrow().message().contains("Unknown machine side: north"));
    }

    @Test
    void shouldRejectDifferentCaseAndWhitespace() {
        assertAll(
            () -> assertRejected(new JsonPrimitive("FRONT")),
            () -> assertRejected(new JsonPrimitive("Front")),
            () -> assertRejected(new JsonPrimitive(" front")),
            () -> assertRejected(new JsonPrimitive("front ")),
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

    private static DataResult<MachineSide> assertRejected(JsonElement input) {
        DataResult<MachineSide> result = MachineSide.CODEC.parse(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertTrue(result.isError()),
            () -> assertTrue(result.result().isEmpty()),
            () -> assertTrue(result.resultOrPartial(message -> {
            }).isEmpty())
        );
        return result;
    }
}
