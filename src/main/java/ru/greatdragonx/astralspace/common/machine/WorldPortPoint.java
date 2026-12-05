package ru.greatdragonx.astralspace.common.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Неизменяемое представление физической точки порта
 * механизма в мировых координатах.
 *
 * <p>Определяется позицией блока, содержащего порт,
 * и направлением его внешней грани.</p>
 *
 * <p>Используется ресурсными подсистемами для определения
 * мирового расположения портов независимо от типа
 * передаваемого ресурса.</p>
 *
 * <p>Не содержит информации о логическом идентификаторе
 * порта, его режиме, владельце или доступности.
 * Наличие точки не гарантирует предоставление capability
 * или действительность физической привязки.</p>
 *
 * <p>Равенство точек определяется значениями обоих
 * компонентов. Переданная позиция блока приводится
 * к неизменяемому представлению.</p>
 *
 * @param worldPos    мировая позиция блока, содержащего порт,
 *                    а не соседнего блока
 * @param outwardFace направление внешней грани порта;
 *                    допускается любое из шести направлений
 */
public record WorldPortPoint(
    @NonNull BlockPos worldPos, @NonNull Direction outwardFace
)
{
    /**
     * Создаёт неизменяемую мировую точку порта.
     *
     * @throws NullPointerException если позиция блока
     *                              или направление равны {@code null}
     */
    public WorldPortPoint {
        Objects.requireNonNull(worldPos, "worldPos cannot be null");
        Objects.requireNonNull(outwardFace, "outwardFace cannot be null");
        worldPos = worldPos.immutable();
    }
}
