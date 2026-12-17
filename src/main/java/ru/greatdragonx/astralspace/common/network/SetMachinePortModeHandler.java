package ru.greatdragonx.astralspace.common.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.menu.PortConfigurableMenu;

/**
 * Серверный обработчик запросов на изменение
 * режимов ресурсных портов механизмов.
 *
 * <p>Передаёт запрос открытому меню механизма
 * после проверки допустимости его обработки.</p>
 *
 * <p>Не зависит от конкретных типов механизмов
 * и не изменяет конфигурацию портов самостоятельно.</p>
 *
 * @see SetMachinePortModePayload
 * @see PortConfigurableMenu
 */
public final class SetMachinePortModeHandler {
    private SetMachinePortModeHandler() {}

    /**
     * Обрабатывает запрос на изменение режима
     * ресурсного порта механизма.
     *
     * <p>Запрос игнорируется, если:</p>
     *
     * <ul>
     *     <li>отправитель не является серверным игроком;</li>
     *     <li>открытое меню не реализует
     *         {@link PortConfigurableMenu};</li>
     *     <li>открытое меню больше не является
     *         допустимым для игрока.</li>
     * </ul>
     *
     * <p>При успешном прохождении проверок запрос
     * передаётся соответствующему меню механизма.</p>
     *
     * @param payload пакет с запрошенным режимом порта
     * @param context контекст обработки сетевого пакета
     */
    public static void handle(
        @NonNull SetMachinePortModePayload payload,
        @NonNull IPayloadContext context
    )
    {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        if (!(player.containerMenu instanceof PortConfigurableMenu menu)) {
            return;
        }
        if (!player.containerMenu.stillValid(player)) {
            return;
        }

        menu.setPortMode(player, payload.side(), payload.portType(), payload.modeId());
    }
}
