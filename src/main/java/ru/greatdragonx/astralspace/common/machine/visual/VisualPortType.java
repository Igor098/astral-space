package ru.greatdragonx.astralspace.common.machine.visual;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.jspecify.annotations.NonNull;

/**
 * Тип визуального порта механизма.
 *
 * <p>Определяет категорию ресурса,
 * для которого предназначено визуальное
 * представление порта.</p>
 *
 * <p>Используется для выбора соответствующего
 * визуального представления ресурсного
 * подключения механизма.</p>
 *
 * <p>Не определяет направление передачи ресурса,
 * текущий режим работы, физическое расположение
 * и доступность порта.</p>
 *
 * <p>Наличие визуального порта определённого типа
 * само по себе не гарантирует поддержку передачи
 * соответствующего ресурса механизмом.</p>
 *
 * @see VisualPort
 */
public enum VisualPortType {
    /**
     * Визуальный порт энергетического подключения.
     *
     * <p>Представляет порт, предназначенный
     * для передачи энергии.</p>
     */
    ENERGY("energy"),
    /**
     * Визуальный порт жидкостного подключения.
     *
     * <p>Представляет порт, предназначенный
     * для передачи жидкостей.</p>
     */
    FLUID("fluid"),
    /**
     * Визуальный порт предметного подключения.
     *
     * <p>Представляет порт, предназначенный
     * для передачи предметов.</p>
     */
    ITEM("item"),
    /**
     * Визуальный порт газового подключения.
     *
     * <p>Представляет порт, предназначенный
     * для передачи газообразных ресурсов.</p>
     */
    GAS("gas");

    private final String serializedName;

    /**
     * Кодек строкового представления
     * типа визуального порта.
     *
     * <p>Использует явно определённые строковые
     * идентификаторы типов ресурсов.</p>
     *
     * <p>Регистр символов имеет значение.
     * Неизвестные идентификаторы возвращаются
     * в виде ошибки декодирования.</p>
     */
    public static final Codec<VisualPortType> CODEC =
        Codec.STRING.comapFlatMap(VisualPortType::decode, type -> type.serializedName);

    VisualPortType(String serializedName) {
        this.serializedName = serializedName;
    }

    private static @NonNull DataResult<VisualPortType> decode(
        @NonNull String value
    )
    {
        for (VisualPortType type : VisualPortType.values()) {
            if (type.serializedName.equals(value)) {
                return DataResult.success(type);
            }
        }

        return DataResult.error(() -> "Unknown visual port type: " + value);
    }
}
