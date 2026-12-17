package ru.greatdragonx.astralspace.client.model.machine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.math.Quadrant;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.client.model.machine.MachineBlockStateModel.Unbaked;
import ru.greatdragonx.astralspace.client.model.machine.port.PortModelDefinition;
import ru.greatdragonx.astralspace.client.model.machine.variant.VariantSlotDefinition;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MachineBlockStateModelTest {
    private static final Identifier BODY = id("block/test/body");
    private static final Identifier FRONT_OFF = id("block/test/front_off");
    private static final Identifier FRONT_RUNNING = id("block/test/front_running");
    private static final Identifier INDICATOR_OFF = id("block/test/indicator_off");
    private static final Identifier ENERGY_MODEL = id("block/common/energy_port/model");
    private static final Identifier ITEM_MODEL = id("block/common/item_port/model");
    private static final VisualSlotId FRONT = new VisualSlotId("front");
    private static final VisualSlotId INDICATOR = new VisualSlotId("indicator");
    private static final VisualVariantId OFF = new VisualVariantId("off");
    private static final VisualVariantId RUNNING = new VisualVariantId("running");
    private static final VariantSlotDefinition FRONT_DEFINITION = new VariantSlotDefinition(
        OFF,
        Map.of(OFF, FRONT_OFF, RUNNING, FRONT_RUNNING)
    );
    private static final VariantSlotDefinition INDICATOR_DEFINITION = new VariantSlotDefinition(
        OFF,
        Map.of(OFF, INDICATOR_OFF)
    );
    private static final PortModelDefinition ENERGY_DEFINITION = new PortModelDefinition(
        ENERGY_MODEL,
        Set.of(MachineSide.BACK, MachineSide.TOP)
    );
    private static final PortModelDefinition ITEM_DEFINITION = new PortModelDefinition(
        ITEM_MODEL,
        Set.of(MachineSide.FRONT)
    );
    private static final Map<VisualSlotId, VariantSlotDefinition> VARIANTS = Map.of(
        FRONT,
        FRONT_DEFINITION,
        INDICATOR,
        INDICATOR_DEFINITION
    );
    private static final Map<VisualPortType, PortModelDefinition> PORTS =
        Map.of(VisualPortType.ENERGY, ENERGY_DEFINITION, VisualPortType.ITEM, ITEM_DEFINITION);
    private static final String MINIMAL_JSON = """
        {"body":"astralspace:block/test/body","rotation_y":0}
        """;
    private static final String FULL_JSON = """
        {
          "body":"astralspace:block/test/body",
          "rotation_y":90,
          "variant_slots":{
            "front":{
              "default":"off",
              "variants":{
                "off":"astralspace:block/test/front_off",
                "running":"astralspace:block/test/front_running"
              }
            },
            "indicator":{
              "default":"off",
              "variants":{"off":"astralspace:block/test/indicator_off"}
            }
          },
          "ports":{
            "energy":{
              "model":"astralspace:block/common/energy_port/model",
              "sides":["back","top"]
            },
            "item":{
              "model":"astralspace:block/common/item_port/model",
              "sides":["front"]
            }
          }
        }
        """;

    @Test
    void shouldExposeStableLoaderIdentifierAndCodec() {
        Unbaked definition = minimal();

        assertAll(
            () -> assertEquals(id("machine_dynamic"), Unbaked.ID),
            () -> assertSame(Unbaked.CODEC, definition.codec())
        );
    }

    @Test
    void shouldCreateMinimalDefinition() {
        Unbaked definition = minimal();

        assertAll(
            () -> assertEquals(BODY, definition.body()),
            () -> assertEquals(Quadrant.R0, definition.rotationY()),
            () -> assertTrue(definition.variantSlots().isEmpty()),
            () -> assertTrue(definition.ports().isEmpty())
        );
    }

    @Test
    void shouldCreateFullDefinition() {
        Unbaked definition = full();

        assertAll(
            () -> assertEquals(BODY, definition.body()),
            () -> assertEquals(Quadrant.R90, definition.rotationY()),
            () -> assertEquals(VARIANTS, definition.variantSlots()),
            () -> assertEquals(PORTS, definition.ports())
        );
    }

    @Test
    void shouldCreateImmutableDefinitionSnapshots() {
        Map<VisualSlotId, VariantSlotDefinition> slots = new HashMap<>(VARIANTS);
        Map<VisualPortType, PortModelDefinition> ports = new HashMap<>(PORTS);
        Unbaked definition = new Unbaked(BODY, Quadrant.R0, slots, ports);

        slots.clear();
        ports.clear();

        assertAll(
            () -> assertEquals(VARIANTS, definition.variantSlots()),
            () -> assertEquals(PORTS, definition.ports()),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> definition.variantSlots().clear()
            ),
            () -> assertThrows(
                UnsupportedOperationException.class,
                () -> definition.ports().clear()
            )
        );
    }

    @Test
    void shouldRejectNullConstructorArguments() {
        assertAll(
            () -> assertEquals(
                "body cannot be null", assertThrows(
                    NullPointerException.class,
                    () -> new Unbaked(null, Quadrant.R0, Map.of(), Map.of())
                ).getMessage()
            ), () -> assertEquals(
                "rotationY cannot be null", assertThrows(
                    NullPointerException.class,
                    () -> new Unbaked(BODY, null, Map.of(), Map.of())
                ).getMessage()
            ), () -> assertEquals(
                "variantSlots cannot be null", assertThrows(
                    NullPointerException.class,
                    () -> new Unbaked(BODY, Quadrant.R0, null, Map.of())
                ).getMessage()
            ), () -> assertEquals(
                "ports cannot be null", assertThrows(
                    NullPointerException.class,
                    () -> new Unbaked(BODY, Quadrant.R0, Map.of(), null)
                ).getMessage()
            )
        );
    }

    @Test
    void shouldRejectNullVariantSlotEntries() {
        Map<VisualSlotId, VariantSlotDefinition> nullKey = new HashMap<>();
        nullKey.put(null, FRONT_DEFINITION);
        Map<VisualSlotId, VariantSlotDefinition> nullValue = new HashMap<>();
        nullValue.put(FRONT, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new Unbaked(BODY, Quadrant.R0, nullKey, Map.of())
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new Unbaked(BODY, Quadrant.R0, nullValue, Map.of())
            )
        );
    }

    @Test
    void shouldRejectNullPortEntries() {
        Map<VisualPortType, PortModelDefinition> nullKey = new HashMap<>();
        nullKey.put(null, ENERGY_DEFINITION);
        Map<VisualPortType, PortModelDefinition> nullValue = new HashMap<>();
        nullValue.put(VisualPortType.ENERGY, null);

        assertAll(
            () -> assertThrows(
                NullPointerException.class,
                () -> new Unbaked(BODY, Quadrant.R0, Map.of(), nullKey)
            ), () -> assertThrows(
                NullPointerException.class,
                () -> new Unbaked(BODY, Quadrant.R0, Map.of(), nullValue)
            )
        );
    }

    @Test
    void shouldDecodeMinimalConfigurationWithEmptyDefaults() {
        assertEquals(minimal(), decode(MINIMAL_JSON));
    }

    @Test
    void shouldDecodeExplicitEmptyMaps() {
        JsonObject json = minimalJson();
        json.add("variant_slots", new JsonObject());
        json.add("ports", new JsonObject());

        assertEquals(minimal(), decode(json));
    }

    @Test
    void shouldDecodeFullConfiguration() {
        assertEquals(full(), decode(FULL_JSON));
    }

    @Test
    void shouldDecodeOptionalComponentsIndependently() {
        JsonObject variantsOnly = fullJson();
        variantsOnly.remove("ports");
        JsonObject portsOnly = fullJson();
        portsOnly.remove("variant_slots");

        assertAll(
            () -> assertEquals(
                new Unbaked(BODY, Quadrant.R90, VARIANTS, Map.of()),
                decode(variantsOnly)
            ),
            () -> assertEquals(new Unbaked(BODY, Quadrant.R90, Map.of(), PORTS), decode(portsOnly))
        );
    }

    @Test
    void shouldDecodeAllSupportedRotations() {
        Map<Integer, Quadrant> rotations = Map.of(
            0,
            Quadrant.R0,
            90,
            Quadrant.R90,
            180,
            Quadrant.R180,
            270,
            Quadrant.R270
        );

        rotations.forEach((angle, rotation) -> {
            JsonObject json = minimalJson();
            json.addProperty("rotation_y", angle);
            assertEquals(rotation, decode(json).rotationY());
        });
    }

    @Test
    void shouldRejectMissingRequiredFields() {
        JsonObject noBody = minimalJson();
        noBody.remove("body");
        JsonObject noRotation = minimalJson();
        noRotation.remove("rotation_y");

        assertAll(() -> assertRejected(noBody), () -> assertRejected(noRotation));
    }

    @Test
    void shouldRejectInvalidBodyIdentifier() {
        JsonObject json = minimalJson();
        json.addProperty("body", "astralspace:Invalid Model");

        assertRejected(json);
    }

    @Test
    void shouldRejectInvalidRotation() {
        JsonObject angle = minimalJson();
        angle.addProperty("rotation_y", 45);
        JsonObject type = minimalJson();
        type.add("rotation_y", new JsonObject());

        assertAll(() -> assertRejected(angle), () -> assertRejected(type));
    }

    @Test
    void shouldRejectMalformedOptionalMapsInsteadOfUsingDefaults() {
        JsonObject badSlots = minimalJson();
        badSlots.addProperty("variant_slots", "invalid");
        JsonObject badPorts = minimalJson();
        badPorts.addProperty("ports", "invalid");

        assertAll(() -> assertRejected(badSlots), () -> assertRejected(badPorts));
    }

    @Test
    void shouldRejectInvalidSlotKeyWithoutPartialConfiguration() {
        JsonObject json = fullJson();
        JsonObject slots = json.getAsJsonObject("variant_slots");
        slots.add(" ", slots.get("front").deepCopy());

        assertRejected(json);
    }

    @Test
    void shouldRejectInvalidSlotDefinitionWithoutPartialConfiguration() {
        JsonObject json = fullJson();
        json.getAsJsonObject("variant_slots").getAsJsonObject("indicator").addProperty(
            "default",
            "unknown"
        );

        assertRejected(json);
    }

    @Test
    void shouldRejectPartiallyDecodedNestedVariants() {
        JsonObject json = fullJson();
        json.getAsJsonObject("variant_slots")
            .getAsJsonObject("front")
            .getAsJsonObject("variants")
            .addProperty("broken", "astralspace:Invalid Model");

        assertRejected(json);
    }

    @Test
    void shouldRejectUnknownPortTypeWithoutPartialConfiguration() {
        JsonObject json = fullJson();
        JsonObject ports = json.getAsJsonObject("ports");
        ports.add("unknown", ports.get("energy").deepCopy());

        assertRejected(json);
    }

    @Test
    void shouldRejectInvalidPortDefinitionWithoutPartialConfiguration() {
        JsonObject missingModel = fullJson();
        missingModel.getAsJsonObject("ports").getAsJsonObject("item").remove("model");
        JsonObject emptySides = fullJson();
        emptySides.getAsJsonObject("ports").getAsJsonObject("item").add(
            "sides",
            JsonParser.parseString("[]")
        );
        JsonObject duplicateSides = fullJson();
        duplicateSides.getAsJsonObject("ports").getAsJsonObject("item").add(
            "sides",
            JsonParser.parseString("[\"front\",\"front\"]")
        );

        assertAll(
            () -> assertRejected(missingModel),
            () -> assertRejected(emptySides),
            () -> assertRejected(duplicateSides)
        );
    }

    @Test
    void shouldRejectPartiallyDecodedNestedPortSides() {
        JsonObject json = fullJson();
        json.getAsJsonObject("ports").getAsJsonObject("energy").add(
            "sides",
            JsonParser.parseString("[\"back\",\"unknown\",\"top\"]")
        );

        assertRejected(json);
    }

    @Test
    void shouldEncodeMinimalConfigurationWithoutDefaultMaps() {
        assertEquals(minimalJson(), encode(minimal()));
    }

    @Test
    void shouldEncodeFullConfigurationWithExpectedFieldNames() {
        assertEquals(fullJson(), encode(full()));
    }

    @Test
    void shouldPreserveConfigurationAfterRoundTrip() {
        for (Quadrant rotation : Quadrant.values()) {
            Unbaked definition = new Unbaked(BODY, rotation, VARIANTS, PORTS);
            assertEquals(definition, decode(encode(definition)));
        }
        assertEquals(minimal(), decode(encode(minimal())));
    }

    @Test
    void shouldRegisterOnlyBodyForMinimalConfiguration() {
        List<Identifier> dependencies = new ArrayList<>();
        minimal().resolveDependencies(dependencies::add);

        assertEquals(List.of(BODY), dependencies);
    }

    @Test
    void shouldRegisterAllDeclaredModelDependencies() {
        List<Identifier> dependencies = new ArrayList<>();
        full().resolveDependencies(dependencies::add);

        assertAll(
            () -> assertEquals(
                Set.of(BODY, FRONT_OFF, FRONT_RUNNING, INDICATOR_OFF, ENERGY_MODEL, ITEM_MODEL),
                new HashSet<>(dependencies)
            ),
            () -> assertEquals(6, dependencies.size()),
            () -> assertEquals(BODY, dependencies.getFirst())
        );
    }

    @Test
    void shouldRejectNullBakerBeforeBaking() {
        NullPointerException exception = assertThrows(
            NullPointerException.class,
            () -> full().bake(null)
        );

        assertEquals("baker cannot be null", exception.getMessage());
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("astralspace", path);
    }

    private static Unbaked minimal() {
        return new Unbaked(BODY, Quadrant.R0, Map.of(), Map.of());
    }

    private static Unbaked full() {
        return new Unbaked(BODY, Quadrant.R90, VARIANTS, PORTS);
    }

    private static JsonObject minimalJson() {
        return JsonParser.parseString(MINIMAL_JSON).getAsJsonObject();
    }

    private static JsonObject fullJson() {
        return JsonParser.parseString(FULL_JSON).getAsJsonObject();
    }

    private static Unbaked decode(String json) {
        return decode(JsonParser.parseString(json));
    }

    private static Unbaked decode(JsonElement json) {
        return Unbaked.CODEC.codec().parse(JsonOps.INSTANCE, json).result().orElseThrow();
    }

    private static JsonElement encode(Unbaked definition) {
        return Unbaked.CODEC.codec()
            .encodeStart(JsonOps.INSTANCE, definition)
            .result()
            .orElseThrow();
    }

    private static void assertRejected(JsonElement json) {
        DataResult<Unbaked> result = Unbaked.CODEC.codec().parse(JsonOps.INSTANCE, json);

        assertAll(
            () -> assertTrue(result.error().isPresent(), json::toString),
            () -> assertTrue(result.result().isEmpty(), json::toString),
            () -> assertTrue(
                result.resultOrPartial(message -> {
                }).isEmpty(), json::toString
            )
        );
    }
}
