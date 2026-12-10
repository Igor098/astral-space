package ru.greatdragonx.astralspace.common.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.jspecify.annotations.NonNull;

/**
 * Логическая сторона механизма относительно
 * его собственной ориентации.
 *
 * <p>Используется для описания расположения
 * портов, элементов конфигурации и визуальных
 * компонентов независимо от ориентации
 * механизма в игровом мире.</p>
 *
 * <p>Логическая сторона не является абсолютным
 * мировым направлением. При повороте механизма
 * соответствующее мировое направление изменяется,
 * а логическая сторона сохраняется.</p>
 *
 * <p>Верхняя и нижняя стороны сохраняют свои
 * мировые направления при горизонтальном
 * повороте механизма.</p>
 *
 * <p>Преобразование между логическими сторонами
 * и мировыми направлениями выполняется
 * посредством {@link MachineSideDirections}.</p>
 *
 * @see MachineSideDirections
 */
public enum MachineSide {
    /**
     * Передняя сторона механизма.
     *
     * <p>Соответствует направлению его ориентации.</p>
     */
    FRONT("front"),
    /**
     * Задняя сторона механизма.
     *
     * <p>Соответствует направлению, противоположному
     * направлению ориентации механизма.</p>
     */
    BACK("back"),
    /**
     * Левая сторона механизма.
     *
     * <p>Соответствует направлению, полученному
     * поворотом направления ориентации механизма
     * на 90 градусов по часовой стрелке.</p>
     */
    LEFT("left"),
    /**
     * Правая сторона механизма.
     *
     * <p>Соответствует направлению, полученному
     * поворотом направления ориентации механизма
     * на 90 градусов против часовой стрелки.</p>
     */
    RIGHT("right"),
    /**
     * Верхняя сторона механизма.
     *
     * <p>Соответствует мировому направлению UP
     * независимо от горизонтальной ориентации.</p>
     */
    TOP("top"),
    /**
     * Нижняя сторона механизма.
     *
     * <p>Соответствует мировому направлению DOWN
     * независимо от горизонтальной ориентации.</p>
     */
    BOTTOM("bottom");

    private final String serializedName;

    /**
     * Кодек строкового представления
     * логической стороны механизма.
     *
     * <p>Использует явно определённые строковые
     * идентификаторы сторон.</p>
     *
     * <p>Регистр символов имеет значение.
     * Неизвестные идентификаторы возвращаются
     * в виде ошибки декодирования.</p>
     */
    public static final Codec<MachineSide> CODEC = Codec.STRING.comapFlatMap(
        MachineSide::decode,
        side -> side.serializedName
    );

    MachineSide(String serializedName) {
        this.serializedName = serializedName;
    }

    private static @NonNull DataResult<MachineSide> decode(
        @NonNull String value
    )
    {
        for (MachineSide side : MachineSide.values()) {
            if (side.serializedName.equals(value)) {
                return DataResult.success(side);
            }
        }

        return DataResult.error(() -> "Unknown machine side: " + value);
    }
}
