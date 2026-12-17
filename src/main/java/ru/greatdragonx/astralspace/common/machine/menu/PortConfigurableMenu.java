package ru.greatdragonx.astralspace.common.machine.menu;

import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;

/**
 * Контракт меню механизма, поддерживающего
 * изменение режимов ресурсных портов.
 *
 * <p>Предоставляет единый способ обработки
 * запросов на изменение конфигурации портов
 * независимо от конкретного типа механизма
 * и реализации его меню.</p>
 *
 * <p>Изменение конфигурации выполняется
 * на серверной стороне в контексте
 * соответствующего игрока.</p>
 *
 * <p>Конкретная реализация отвечает за проверку
 * допустимости запроса и его применение
 * к обслуживаемому механизму.</p>
 *
 * @see MachineSide
 * @see VisualPortType
 */
public interface PortConfigurableMenu {
    /**
     * Обрабатывает запрос игрока на изменение
     * режима ресурсного порта механизма.
     *
     * <p>Метод предназначен для вызова
     * на серверной стороне.</p>
     *
     * <p>Конкретная реализация определяет
     * поддерживаемые типы ресурсов, допустимые
     * режимы и порядок применения запроса
     * к обслуживаемому механизму.</p>
     *
     * <p>Недопустимый запрос не должен приводить
     * к изменению конфигурации механизма.</p>
     *
     * @param player   серверный игрок
     * @param side     логическая сторона механизма
     * @param portType тип ресурсного порта
     * @param modeId   идентификатор запрашиваемого режима
     * @throws NullPointerException если любой аргумент равен null
     */
    void setPortMode(
        @NonNull ServerPlayer player,
        @NonNull MachineSide side,
        @NonNull VisualPortType portType,
        @NonNull String modeId
    );
}
