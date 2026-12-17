package ru.greatdragonx.astralspace.common.serialization;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StrictMapCodecTest {
    private static final String ERROR_MESSAGE = "Invalid value";

    private record Configuration(int required, Map<String, Integer> optional) {}

    @Test
    void shouldRejectNullMapCodec() {
        NullPointerException exception = assertThrows(
            NullPointerException.class,
            () -> StrictCodecs.rejectPartialMapCodec(null)
        );

        assertEquals("codec cannot be null", exception.getMessage());
    }

    @Test
    void shouldPreserveSuccessfulDecoding() {
        MapCodec<Integer> codec = Codec.INT.fieldOf("value");
        MapCodec<Integer> strict = StrictCodecs.rejectPartialMapCodec(codec);
        JsonObject input = field("value", new JsonPrimitive(42));
        MapLike<JsonElement> fields = JsonOps.INSTANCE.getMap(input).result().orElseThrow();
        DataResult<Integer> original = codec.decode(JsonOps.INSTANCE, fields);
        DataResult<Integer> result = strict.decode(JsonOps.INSTANCE, fields);

        assertAll(
            () -> assertFalse(result.isError()),
            () -> assertEquals(Optional.of(42), result.result()),
            () -> assertEquals(original.lifecycle(), result.lifecycle()),
            () -> assertEquals(
                Optional.of(42),
                strict.codec().parse(JsonOps.INSTANCE, input).result()
            )
        );
    }

    @Test
    void shouldPreserveErrorWithoutPartialResult() {
        MapCodec<Integer> codec =
            Codec.INT.flatXmap(
                value -> DataResult.<Integer>error(() -> ERROR_MESSAGE, Lifecycle.stable()),
                DataResult::success
            ).fieldOf("value");
        JsonObject input = field("value", new JsonPrimitive(42));
        DataResult<Integer> original = codec.codec().parse(JsonOps.INSTANCE, input);
        DataResult<Integer> strict =
            StrictCodecs.rejectPartialMapCodec(codec).codec().parse(JsonOps.INSTANCE, input);

        assertTrue(original.resultOrPartial(message -> {
        }).isEmpty());
        assertRejected(original, strict);
    }

    @Test
    void shouldRejectPartialDecodingResult() {
        MapCodec<Integer> codec = Codec.INT.flatXmap(
            value -> DataResult.error(() -> ERROR_MESSAGE, value, Lifecycle.experimental()),
            DataResult::success
        ).fieldOf("value");
        JsonObject input = field("value", new JsonPrimitive(42));
        MapLike<JsonElement> fields = JsonOps.INSTANCE.getMap(input).result().orElseThrow();
        MapCodec<Integer> strict = StrictCodecs.rejectPartialMapCodec(codec);
        DataResult<Integer> original = codec.decode(JsonOps.INSTANCE, fields);

        assertEquals(
            Optional.of(42), original.resultOrPartial(message -> {
            })
        );
        assertRejected(original, strict.decode(JsonOps.INSTANCE, fields));
        assertRejected(
            codec.codec().parse(JsonOps.INSTANCE, input),
            strict.codec().parse(JsonOps.INSTANCE, input)
        );
    }

    @Test
    void shouldPreserveMissingOptionalFieldDefault() {
        MapCodec<Integer> codec = Codec.INT.optionalFieldOf("value", 7);
        MapCodec<Integer> strict = StrictCodecs.rejectPartialMapCodec(codec);
        JsonObject input = new JsonObject();
        DataResult<Integer> original = codec.codec().parse(JsonOps.INSTANCE, input);
        DataResult<Integer> result = strict.codec().parse(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertFalse(result.isError()),
            () -> assertEquals(Optional.of(7), result.result()),
            () -> assertEquals(original.lifecycle(), result.lifecycle()),
            () -> assertEquals(
                Optional.of(12),
                strict.codec()
                    .parse(JsonOps.INSTANCE, field("value", new JsonPrimitive(12)))
                    .result()
            )
        );
    }

    @Test
    void shouldRejectPartialDefaultFromMalformedOptionalField() {
        MapCodec<Integer> codec = StrictCodecs.rejectPartial(Codec.INT).optionalFieldOf("value", 7);
        JsonObject input = field("value", new JsonPrimitive("invalid"));
        DataResult<Integer> original = codec.codec().parse(JsonOps.INSTANCE, input);
        DataResult<Integer> strict =
            StrictCodecs.rejectPartialMapCodec(codec).codec().parse(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertTrue(original.isError()), () -> assertEquals(
                Optional.of(7), original.resultOrPartial(message -> {
                })
            )
        );
        assertRejected(original, strict);
    }

    @Test
    void shouldRejectPartialConfigurationCreatedByOptionalMapField() {
        Codec<Map<String, Integer>> valuesCodec = StrictCodecs.rejectPartial(Codec.unboundedMap(Codec.STRING,
            Codec.INT
        ));
        MapCodec<Configuration> codec =
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("required")
                    .forGetter(Configuration::required),
                valuesCodec.optionalFieldOf("optional", Map.of()).forGetter(Configuration::optional)
            ).apply(instance, Configuration::new));
        MapCodec<Configuration> strict = StrictCodecs.rejectPartialMapCodec(codec);
        JsonObject values = new JsonObject();
        values.addProperty("valid", 12);
        values.addProperty("invalid", "not an integer");
        JsonObject input = field("required", new JsonPrimitive(42));
        input.add("optional", values);
        DataResult<Configuration> original = codec.codec().parse(JsonOps.INSTANCE, input);

        assertAll(
            () -> assertTrue(original.isError()), () -> assertEquals(
                Optional.of(new Configuration(42, Map.of())), original.resultOrPartial(message -> {
                })
            )
        );
        assertRejected(original, strict.codec().parse(JsonOps.INSTANCE, input));

        values.remove("invalid");
        assertEquals(
            Optional.of(new Configuration(42, Map.of("valid", 12))),
            strict.codec().parse(JsonOps.INSTANCE, input).result()
        );
        input.remove("optional");
        assertEquals(
            Optional.of(new Configuration(42, Map.of())),
            strict.codec().parse(JsonOps.INSTANCE, input).result()
        );
    }

    @Test
    void shouldPreserveSuccessfulEncoding() {
        MapCodec<Integer> codec = Codec.INT.fieldOf("value");
        DataResult<JsonElement> original = codec.codec().encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartialMapCodec(codec).codec().encodeStart(JsonOps.INSTANCE, 42);

        assertAll(
            () -> assertFalse(strict.isError()),
            () -> assertEquals(Optional.of(field("value", new JsonPrimitive(42))), strict.result()),
            () -> assertEquals(original.result(), strict.result()),
            () -> assertEquals(original.lifecycle(), strict.lifecycle())
        );
    }

    @Test
    void shouldPreserveEncodingError() {
        MapCodec<Integer> codec = Codec.INT.flatXmap(
                DataResult::success,
                value -> DataResult.error(() -> ERROR_MESSAGE, Lifecycle.stable())
            )
            .fieldOf("value");
        DataResult<JsonElement> original = codec.codec().encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartialMapCodec(codec).codec().encodeStart(JsonOps.INSTANCE, 42);

        assertSameEncodingError(original, strict);
    }

    @Test
    void shouldPreservePartialEncodingResult() {
        MapCodec<Integer> codec = Codec.INT.flatXmap(
            DataResult::success,
            value -> DataResult.error(() -> ERROR_MESSAGE, value, Lifecycle.experimental())
        ).fieldOf("value");
        DataResult<JsonElement> original = codec.codec().encodeStart(JsonOps.INSTANCE, 42);
        DataResult<JsonElement> strict =
            StrictCodecs.rejectPartialMapCodec(codec).codec().encodeStart(JsonOps.INSTANCE, 42);

        assertEquals(
            Optional.of(field("value", new JsonPrimitive(42))),
            original.resultOrPartial(message -> {
            })
        );
        assertSameEncodingError(original, strict);
    }

    @Test
    void shouldPreserveMapCodecKeys() {
        MapCodec<Integer> codec = Codec.INT.optionalFieldOf("value", 7);
        MapCodec<Integer> strict = StrictCodecs.rejectPartialMapCodec(codec);

        assertEquals(codec.keys(JsonOps.INSTANCE).toList(), strict.keys(JsonOps.INSTANCE).toList());
    }

    private static JsonObject field(String name, JsonElement value) {
        JsonObject object = new JsonObject();
        object.add(name, value);
        return object;
    }

    private static <A> void assertRejected(DataResult<A> original, DataResult<A> strict) {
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

    private static void assertSameEncodingError(
        DataResult<JsonElement> original,
        DataResult<JsonElement> strict
    )
    {
        assertAll(
            () -> assertTrue(original.isError()),
            () -> assertTrue(strict.isError()),
            () -> assertEquals(original.result(), strict.result()),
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
