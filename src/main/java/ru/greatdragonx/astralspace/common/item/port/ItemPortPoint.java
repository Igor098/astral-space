package ru.greatdragonx.astralspace.common.item.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Описывает локальную физическую точку
 * подключения предметного порта механизма.
 *
 * <p>Точка определяется логическим идентификатором
 * порта, смещением относительно опорной позиции
 * механизма и направлением внешней грани.</p>
 *
 * <p>Локальные координаты и направления задаются
 * для исходной ориентации механизма NORTH.</p>
 *
 * <p>Допускаются любые целочисленные смещения
 * и все шесть направлений внешней грани.</p>
 *
 * <p>Точка не зависит от текущей мировой позиции,
 * ориентации, режима и доступности порта.</p>
 *
 * @param portId           логический идентификатор предметного порта
 * @param localOffset      локальное смещение относительно опорной позиции
 * @param localOutwardFace локальное направление внешней грани
 */
public record ItemPortPoint(
    @NonNull ItemPortId portId, @NonNull BlockPos localOffset, @NonNull Direction localOutwardFace
)
{
    /**
     * Создаёт неизменяемую локальную физическую
     * точку предметного порта.
     *
     * <p>Локальное смещение сохраняется
     * в неизменяемом представлении, исключая
     * последующее изменение координат через
     * исходный объект.</p>
     *
     * @throws NullPointerException если любой обязательный
     *                              аргумент равен {@code null}
     */
    public ItemPortPoint {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(localOffset, "localOffset cannot be null");
        Objects.requireNonNull(localOutwardFace, "localOutwardFace cannot be null");
        localOffset = localOffset.immutable();
    }
}
