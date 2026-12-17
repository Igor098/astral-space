package ru.greatdragonx.astralspace.client.model.machine.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayoutPreset;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortPlacement;

import java.util.Objects;

/**
 * Неизменяемый ключ запечённой модели
 * визуального порта механизма.
 *
 * <p>Определяет геометрию визуального порта
 * посредством его типа, логической стороны
 * и шаблона размещения.</p>
 *
 * <p>Используется для идентификации заранее
 * запечённых частей в пределах конкретной
 * динамической модели механизма.</p>
 *
 * <p>Не зависит от идентификатора конкретного
 * визуального порта, его текущего режима
 * и мировой позиции механизма.</p>
 *
 * <p>Не определяет допустимость размещения
 * порта для конкретной модели механизма.</p>
 *
 * @param type   тип визуального порта
 * @param side   логическая сторона механизма
 * @param preset шаблон размещения порта
 * @see VisualPortType
 * @see MachineSide
 * @see PortLayoutPreset
 * @see PortPlacement
 */
public record PortModelKey(
    @NonNull VisualPortType type, @NonNull MachineSide side, @NonNull PortLayoutPreset preset
)
{
    /**
     * Создаёт ключ запечённой модели
     * визуального порта.
     *
     * <p>Все компоненты ключа являются обязательными.
     * Допустимость геометрических параметров
     * обеспечивается контрактом
     * {@link PortLayoutPreset}.</p>
     *
     * @param type   тип визуального порта
     * @param side   логическая сторона механизма
     * @param preset шаблон размещения порта
     * @throws NullPointerException если любой
     *                              аргумент равен
     *                              {@code null}
     */
    public PortModelKey {
        Objects.requireNonNull(type, "type cannot be null");
        Objects.requireNonNull(side, "side cannot be null");
        Objects.requireNonNull(preset, "preset cannot be null");
    }

    /**
     * Создаёт ключ запечённой модели
     * на основании рассчитанного размещения
     * визуального порта.
     *
     * <p>Использует тип и логическую сторону
     * размещаемого порта, а также его координатные
     * смещения и коэффициент масштабирования.</p>
     *
     * <p>Идентификатор конкретного визуального
     * порта не включается в результирующий ключ.</p>
     *
     * @param placement рассчитанное размещение
     *                  визуального порта
     * @return ключ соответствующей запечённой
     * модели порта
     * @throws NullPointerException если placement
     *                              равен {@code null}
     */
    public static @NonNull PortModelKey fromPlacement(
        @NonNull PortPlacement placement
    )
    {
        Objects.requireNonNull(placement, "placement cannot be null");

        VisualPort port = placement.port();
        PortLayoutPreset preset = new PortLayoutPreset(
            placement.offsetU(),
            placement.offsetV(),
            placement.scale()
        );

        return new PortModelKey(port.type(), port.side(), preset);
    }
}
