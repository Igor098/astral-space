package ru.greatdragonx.astralspace.client.model.machine.port;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.MachineSide;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PortModelDefinitionTest {
    private static final Identifier MODEL = Identifier.fromNamespaceAndPath(
        "astralspace",
        "block/common/energy_port/model"
    );
    private static final String VALID_JSON = """
        {"model":"astralspace:block/common/energy_port/model","sides":["back","top"]}
        """;

    @Test
    void shouldCreateDefinition() {
        PortModelDefinition definition = new PortModelDefinition(
            MODEL,
            Set.of(MachineSide.BACK, MachineSide.TOP)
        );

        assertAll(
            () -> assertEquals(MODEL, definition.model()),
            () -> assertEquals(Set.of(MachineSide.BACK, MachineSide.TOP), definition.sides())
        );
    }

    @Test
    void shouldSupportEachLogicalSideIndividually() {
        for (MachineSide side : MachineSide.values()) {
            assertEquals(Set.of(side), new PortModelDefinition(MODEL, Set.of(side)).sides());
        }
    }

    @Test
    void shouldSupportAllLogicalSides() {
        Set<MachineSide> sides = Set.of(MachineSide.values());
        assertEquals(sides, new PortModelDefinition(MODEL, sides).sides());
    }

    @Test
    void shouldCreateImmutableSideSnapshot() {
        Set<MachineSide> source = new HashSet<>(Set.of(MachineSide.BACK));
        PortModelDefinition definition = new PortModelDefinition(MODEL, source);
        source.clear();
        source.add(MachineSide.FRONT);

        assertAll(
            () -> assertEquals(Set.of(MachineSide.BACK), definition.sides()),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> definition.sides().add(MachineSide.TOP)
            )
        );
    }

    @Test
    void shouldRejectNullArguments() {
        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelDefinition(null, Set.of(MachineSide.BACK))
            ),
            () -> assertThrows(
                NullPointerException.class,
                () -> new PortModelDefinition(MODEL, null)
            )
        );
    }

    @Test
    void shouldRejectNullSide() {
        Set<MachineSide> sides = new HashSet<>();
        sides.add(MachineSide.BACK);
        sides.add(null);

        assertThrows(NullPointerException.class, () -> new PortModelDefinition(MODEL, sides));
    }

    @Test
    void shouldRejectEmptySides() {
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> new PortModelDefinition(MODEL, Set.of())
        );

        assertEquals("Port model sides cannot be empty", exception.getMessage());
    }

    @Test
    void shouldDecodeDefinition() {
        assertEquals(
            new PortModelDefinition(MODEL, Set.of(MachineSide.BACK, MachineSide.TOP)),
            decode(VALID_JSON)
        );
    }

    @Test
    void shouldDecodeFrontSide() {
        assertEquals(Set.of(MachineSide.FRONT), decode(jsonWithSides("[\"front\"]")).sides());
    }

    @Test
    void shouldDecodeAllSidesRegardlessOfInputOrder() {
        String sides = "[\"bottom\",\"top\",\"right\",\"left\",\"back\",\"front\"]";

        assertEquals(Set.of(MachineSide.values()), decode(jsonWithSides(sides)).sides());
    }

    @Test
    void shouldEncodeSidesInEnumDeclarationOrder() {
        Set<MachineSide> source = new LinkedHashSet<>(List.of(
            MachineSide.BOTTOM,
            MachineSide.TOP,
            MachineSide.RIGHT,
            MachineSide.LEFT,
            MachineSide.BACK,
            MachineSide.FRONT
        ));
        PortModelDefinition definition = new PortModelDefinition(MODEL, source);
        JsonElement encoded = PortModelDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition)
            .result()
            .orElseThrow();

        assertEquals(
            JsonParser.parseString(jsonWithSides(
                "[\"front\",\"back\",\"left\",\"right\",\"top\",\"bottom\"]")), encoded
        );
    }

    @Test
    void shouldPreserveDefinitionAfterRoundTrip() {
        PortModelDefinition definition = new PortModelDefinition(
            MODEL,
            Set.of(MachineSide.values())
        );
        JsonElement encoded = PortModelDefinition.CODEC.encodeStart(JsonOps.INSTANCE, definition)
            .result()
            .orElseThrow();

        assertEquals(
            definition, PortModelDefinition.CODEC.parse(JsonOps.INSTANCE, encoded)
                .result()
                .orElseThrow()
        );
    }

    @Test
    void shouldRejectMissingRequiredFields() {
        assertAll(
            () -> assertRejected("""
                {"sides":["back"]}
                """), () -> assertRejected("""
                {"model":"astralspace:block/common/energy_port/model"}
                """)
        );
    }

    @Test
    void shouldRejectEmptySidesDuringDecoding() {
        DataResult<PortModelDefinition> result = assertRejected(jsonWithSides("[]"));

        assertTrue(result.error()
            .orElseThrow()
            .message()
            .contains("Port model sides cannot be empty"));
    }

    @Test
    void shouldRejectDuplicateSidesDuringDecoding() {
        DataResult<PortModelDefinition> result = assertRejected(jsonWithSides(
            "[\"back\",\"top\",\"back\"]"));

        assertTrue(result.error()
            .orElseThrow()
            .message()
            .contains("Port model sides must not contain duplicates"));
    }

    @Test
    void shouldRejectPartiallyDecodedSides() {
        assertAll(
            () -> assertRejected(jsonWithSides("[\"back\",\"unknown\",\"top\"]")),
            () -> assertRejected(jsonWithSides("[\"back\",\"TOP\"]")),
            () -> assertRejected(jsonWithSides("[\"back\",0]"))
        );
    }

    @Test
    void shouldRejectInvalidSidesFieldType() {
        assertAll(
            () -> assertRejected(jsonWithSides("\"back\"")),
            () -> assertRejected(jsonWithSides("{}")),
            () -> assertRejected(jsonWithSides("null"))
        );
    }

    @Test
    void shouldRejectInvalidModelIdentifier() {
        assertRejected("""
            {"model":"astralspace:block/INVALID","sides":["back"]}
            """);
    }

    private static String jsonWithSides(String sides) {
        return "{\"model\":\"astralspace:block/common/energy_port/model\",\"sides\":" + sides + "}";
    }

    private static PortModelDefinition decode(String json) {
        return PortModelDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json))
            .result()
            .orElseThrow();
    }

    private static DataResult<PortModelDefinition> assertRejected(String json) {
        DataResult<PortModelDefinition> result = PortModelDefinition.CODEC.parse(
            JsonOps.INSTANCE,
            JsonParser.parseString(json)
        );
        assertAll(
            () -> assertTrue(result.isError()),
            () -> assertTrue(result.result().isEmpty()),
            () -> assertTrue(result.resultOrPartial(message -> {
            }).isEmpty())
        );
        return result;
    }
}
