package ru.greatdragonx.astralspace.common.serialization;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StrictCodecsTest {
    private static final String ERROR_MESSAGE = "Invalid value";

    @Test
    void shouldRejectNullCodec() {
        assertThrows(NullPointerException.class, () -> StrictCodecs.rejectPartial(null));
    }

    @Test
    void shouldPreserveSuccessfulDecoding() {
        JsonPrimitive input = new JsonPrimitive(42);
        DataResult<Pair<Integer, JsonElement>> original = Codec.INT.decode(JsonOps.INSTANCE, input);
        DataResult<Pair<Integer, JsonElement>> strict =
            StrictCodecs.rejectPartial(Codec.INT).decode(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertEquals(original.result(), strict.result()),
            () -> assertEquals(
                Optional.of(42),
                StrictCodecs.rejectPartial(Codec.INT).parse(JsonOps.INSTANCE, input).result()
            ),
            () -> assertFalse(strict.isError()),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldPreserveErrorWithoutPartialResult() {
        Codec<Integer> codec = Codec.INT.flatXmap(
            value -> DataResult.error(
                () -> ERROR_MESSAGE,
                Lifecycle.stable()
            ),
            DataResult::success
        );
        JsonPrimitive input = new JsonPrimitive(42);
        DataResult<Integer> original = codec.parse(JsonOps.INSTANCE, input);
        DataResult<Integer> strict = StrictCodecs.rejectPartial(codec).parse(
            JsonOps.INSTANCE,
            input
        );

        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertTrue(strict.isError()),
            () -> assertTrue(strict.result().isEmpty()),
            () -> assertTrue(strict.resultOrPartial(message -> {
            }).isEmpty()),
            () -> assertEquals(
                original.error().orElseThrow().message(),
                strict.error().orElseThrow().message()
            ),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldRejectPartialDecodingResult() {
        Codec<Integer> codec = Codec.INT.flatXmap(
            value -> DataResult.error(() -> ERROR_MESSAGE, value, Lifecycle.experimental()),
            DataResult::success
        );
        JsonPrimitive input = new JsonPrimitive(42);
        DataResult<Integer> original = codec.parse(JsonOps.INSTANCE, input);
        DataResult<Integer> strict = StrictCodecs.rejectPartial(codec).parse(
            JsonOps.INSTANCE,
            input
        );

        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertEquals(
                Optional.of(42), original.resultOrPartial(message -> {
                })
            ),
            () -> assertTrue(strict.isError()),
            () -> assertTrue(strict.result().isEmpty()),
            () -> assertTrue(strict.resultOrPartial(message -> {
            }).isEmpty()),
            () -> assertEquals(
                original.error().orElseThrow().message(),
                strict.error().orElseThrow().message()
            ),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldRejectPartiallyDecodedList() {
        Codec<List<Integer>> codec = Codec.INT.listOf();
        JsonArray input = new JsonArray();
        input.add(12);
        input.add("invalid");
        input.add(4);

        DataResult<List<Integer>> original = codec.parse(JsonOps.INSTANCE, input);
        DataResult<List<Integer>> strict = StrictCodecs.rejectPartial(codec).parse(
            JsonOps.INSTANCE,
            input
        );

        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertEquals(
                Optional.of(List.of(12, 4)), original.resultOrPartial(message -> {
                })
            ),
            () -> assertTrue(strict.isError()),
            () -> assertTrue(strict.resultOrPartial(message -> {
            }).isEmpty()),
            () -> assertEquals(
                original.error().orElseThrow().message(),
                strict.error().orElseThrow().message()
            )
        );
    }

    @Test
    void shouldPreserveSuccessfullyDecodedList() {
        Codec<List<Integer>> codec = Codec.INT.listOf();
        JsonArray input = new JsonArray();
        input.add(12);
        input.add(4);

        assertEquals(
            Optional.of(List.of(12, 4)),
            StrictCodecs.rejectPartial(codec).parse(JsonOps.INSTANCE, input).result()
        );
    }

    @Test
    void shouldPreserveSuccessfulEncoding() {
        DataResult<JsonElement> original = Codec.INT.encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartial(Codec.INT).encodeStart(JsonOps.INSTANCE, 42);

        assertAll(
            () -> assertEquals(Optional.of(new JsonPrimitive(42)), strict.result()),
            () -> assertEquals(original.result(), strict.result()),
            () -> assertFalse(strict.isError()),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldPreserveEncodingErrorWithoutPartialResult() {
        Codec<Integer> codec = Codec.INT.flatXmap(
            DataResult::success,
            value -> DataResult.error(() -> ERROR_MESSAGE, Lifecycle.stable())
        );
        DataResult<JsonElement> original = codec.encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartial(codec).encodeStart(JsonOps.INSTANCE, 42);

        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertTrue(strict.isError()),
            () -> assertTrue(strict.resultOrPartial(message -> {
            }).isEmpty()),
            () -> assertEquals(
                original.error().orElseThrow().message(),
                strict.error().orElseThrow().message()
            ),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldPreservePartialEncodingResult() {
        Codec<Integer> codec = Codec.INT.flatXmap(
            DataResult::success,
            value -> DataResult.error(() -> ERROR_MESSAGE, value, Lifecycle.experimental())
        );
        DataResult<JsonElement> original = codec.encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartial(codec).encodeStart(JsonOps.INSTANCE, 42);

        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertEquals(
                Optional.of(new JsonPrimitive(42)),
                original.resultOrPartial(message -> {
                })
            ),
            () -> assertTrue(strict.isError()),
            () -> assertEquals(
                original.resultOrPartial(message -> {
                }), strict.resultOrPartial(message -> {
                })
            ),
            () -> assertEquals(
                original.error().orElseThrow().message(),
                strict.error().orElseThrow().message()
            ),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }
}
