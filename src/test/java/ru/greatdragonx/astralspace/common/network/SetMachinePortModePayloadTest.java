package ru.greatdragonx.astralspace.common.network;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import org.junit.jupiter.api.Test;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SetMachinePortModePayloadTest {
    @Test
    void shouldPreservePayloadAfterEncodingAndDecoding() {
        List<SetMachinePortModePayload> payloads = List.of(
            new SetMachinePortModePayload(MachineSide.RIGHT, VisualPortType.ENERGY, "output"),
            new SetMachinePortModePayload(MachineSide.BACK, VisualPortType.FLUID, "service"),
            new SetMachinePortModePayload(MachineSide.TOP, VisualPortType.FLUID, "input"),
            new SetMachinePortModePayload(MachineSide.BOTTOM, VisualPortType.ENERGY, "disabled")
        );

        for (SetMachinePortModePayload original : payloads) {
            assertEquals(original, roundTrip(original));
        }
    }

    @Test
    void shouldSupportAllMachineSides() {
        for (MachineSide side : MachineSide.values()) {
            SetMachinePortModePayload original = new SetMachinePortModePayload(
                side,
                VisualPortType.ENERGY,
                "output"
            );

            assertEquals(original, roundTrip(original));
        }
    }

    @Test
    void shouldReturnCorrectPayloadType() {
        SetMachinePortModePayload payload = new SetMachinePortModePayload(
            MachineSide.RIGHT,
            VisualPortType.FLUID,
            "input"
        );

        assertEquals(SetMachinePortModePayload.TYPE, payload.type());
    }

    @Test
    void shouldUseStablePayloadIdentifier() {
        assertEquals(
            Identifier.fromNamespaceAndPath("astralspace", "set_machine_port_mode"),
            SetMachinePortModePayload.TYPE.id()
        );
    }

    @Test
    void shouldSupportAllVisualPortTypes() {
        for (VisualPortType portType : VisualPortType.values()) {
            SetMachinePortModePayload original = new SetMachinePortModePayload(
                MachineSide.BACK,
                portType,
                "disabled"
            );

            assertEquals(original, roundTrip(original));
        }
    }

    @Test
    void shouldPreserveItemModeIdentifiers() {
        for (String modeId : List.of("disabled", "input", "service")) {
            SetMachinePortModePayload original = new SetMachinePortModePayload(
                MachineSide.TOP,
                VisualPortType.ITEM,
                modeId
            );

            assertEquals(original, roundTrip(original));
        }
    }

    @Test
    void shouldPreserveUnknownAndUnsupportedModeIdentifiers() {
        assertAll(
            () -> assertRoundTrip(MachineSide.FRONT, VisualPortType.ITEM, "output"),
            () -> assertRoundTrip(MachineSide.BACK, VisualPortType.ENERGY, "input"),
            () -> assertRoundTrip(MachineSide.LEFT, VisualPortType.GAS, "unknown_mode"),
            () -> assertRoundTrip(MachineSide.RIGHT, VisualPortType.FLUID, "INPUT"),
            () -> assertRoundTrip(MachineSide.TOP, VisualPortType.ITEM, "")
        );
    }

    @Test
    void shouldAcceptModeIdentifierAtLengthLimit() {
        assertRoundTrip(MachineSide.TOP, VisualPortType.ITEM, "a".repeat(32));
    }

    @Test
    void shouldRejectOversizedModeIdentifierOnEncode() {
        SetMachinePortModePayload payload = new SetMachinePortModePayload(
            MachineSide.TOP,
            VisualPortType.ITEM,
            "a".repeat(33)
        );
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        try {
            assertThrows(
                EncoderException.class,
                () -> SetMachinePortModePayload.STREAM_CODEC.encode(buffer, payload)
            );
        } finally {
            buffer.release();
        }
    }

    @Test
    void shouldRejectOversizedModeIdentifierOnDecode() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        try {
            NeoForgeStreamCodecs.enumCodec(MachineSide.class).encode(buffer, MachineSide.TOP);
            NeoForgeStreamCodecs.enumCodec(VisualPortType.class).encode(
                buffer,
                VisualPortType.ITEM
            );
            ByteBufCodecs.stringUtf8(33).encode(buffer, "a".repeat(33));

            assertThrows(
                DecoderException.class,
                () -> SetMachinePortModePayload.STREAM_CODEC.decode(buffer)
            );
        } finally {
            buffer.release();
        }
    }

    private static void assertRoundTrip(MachineSide side, VisualPortType portType, String modeId) {
        SetMachinePortModePayload original = new SetMachinePortModePayload(side, portType, modeId);
        assertEquals(original, roundTrip(original));
    }

    private static SetMachinePortModePayload roundTrip(SetMachinePortModePayload original) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());

        try {
            SetMachinePortModePayload.STREAM_CODEC.encode(buffer, original);
            SetMachinePortModePayload decoded =
                SetMachinePortModePayload.STREAM_CODEC.decode(buffer);
            assertEquals(0, buffer.readableBytes());
            return decoded;
        } finally {
            buffer.release();
        }
    }
}
