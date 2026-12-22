package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Неизменяемое описание локальной физической
 * точки подключения ресурсного порта механизма.
 *
 * <p>Связывает логический идентификатор порта
 * с локальным смещением относительно опорной
 * позиции механизма и направлением внешней грани.</p>
 *
 * <p>Локальные координаты и направления задаются
 * относительно исходной ориентации механизма
 * {@link Direction#NORTH}.</p>
 *
 * <p>Допускаются любые целочисленные смещения
 * и все шесть направлений внешней грани.</p>
 *
 * <p>Точка не определяет текущую мировую позицию,
 * ориентацию механизма, режим, маршрутизацию
 * или доступность порта.</p>
 *
 * @param <I>              тип идентификаторов ресурсных портов
 * @param portId           логический идентификатор порта
 * @param localOffset      локальное смещение
 *                         относительно опорной позиции
 * @param localOutwardFace локальное направление
 *                         внешней грани
 */
public record PortPoint<I extends PortId<?>>(
    @NonNull I portId, @NonNull BlockPos localOffset, @NonNull Direction localOutwardFace
)
{
    /**
     * Создаёт неизменяемую локальную физическую
     * точку ресурсного порта.
     *
     * <p>Локальное смещение сохраняется в неизменяемом
     * представлении посредством {@link BlockPos#immutable()},
     * исключая последующее изменение координат
     * через исходный объект.</p>
     *
     * @throws NullPointerException если любой обязательный
     *                              аргумент равен {@code null}
     */
    public PortPoint {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(localOffset, "localOffset cannot be null");
        Objects.requireNonNull(localOutwardFace, "localOutwardFace cannot be null");

        localOffset = localOffset.immutable();
    }
}
