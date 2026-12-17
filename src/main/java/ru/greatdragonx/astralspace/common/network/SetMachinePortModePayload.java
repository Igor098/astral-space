package ru.greatdragonx.astralspace.common.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.menu.PortConfigurableMenu;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;

/**
 * Сетевой пакет запроса на изменение режима
 * ресурсного порта механизма.
 *
 * <p>Передаётся от клиента к серверу.
 * Запрос применяется к механизму,
 * обслуживаемому текущим открытым меню игрока.</p>
 *
 * <p>Пакет не определяет допустимость
 * запрашиваемого режима для конкретного механизма
 * и не изменяет конфигурацию самостоятельно.</p>
 *
 * @param side     логическая сторона механизма
 * @param portType тип ресурсного порта
 * @param modeId   идентификатор запрашиваемого режима
 * @see SetMachinePortModeHandler
 * @see PortConfigurableMenu
 */
public record SetMachinePortModePayload(
    MachineSide side, VisualPortType portType, String modeId
) implements CustomPacketPayload
{
    /**
     * Тип сетевого пакета изменения режима
     * ресурсного порта механизма.
     */
    public static final Type<SetMachinePortModePayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, "set_machine_port_mode"));

    /**
     * Сетевой кодек пакета изменения режима
     * ресурсного порта механизма.
     *
     * <p>Кодирует логическую сторону и тип порта
     * посредством кодеков перечислений NeoForge,
     * а идентификатор режима — строкой UTF-8
     * с ограничением длины в 32 символа.</p>
     */
    public static final StreamCodec<FriendlyByteBuf, SetMachinePortModePayload> STREAM_CODEC =
        StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(MachineSide.class),
            SetMachinePortModePayload::side,

            NeoForgeStreamCodecs.enumCodec(VisualPortType.class),
            SetMachinePortModePayload::portType,

            ByteBufCodecs.stringUtf8(32),
            SetMachinePortModePayload::modeId,

            SetMachinePortModePayload::new
        );

    /**
     * Возвращает зарегистрированный тип данного
     * сетевого пакета.
     *
     * @return тип сетевого пакета
     */
    @Override
    public @NonNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
