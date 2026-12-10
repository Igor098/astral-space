package ru.greatdragonx.astralspace.common.machine.visual;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Неизменяемый логический идентификатор
 * сменной визуальной области механизма.
 *
 * <p>Используется для идентификации независимой
 * области модели, геометрия которой определяется
 * выбранным визуальным вариантом.</p>
 *
 * <p>Не определяет физическое расположение области,
 * её геометрию и набор допустимых вариантов.</p>
 *
 * <p>Идентификатор представлен непустой строкой
 * без начальных и конечных пробельных символов.
 * Регистр символов имеет значение.
 * Автоматическая нормализация не выполняется.</p>
 *
 * @param value строковое значение идентификатора
 * @see VisualVariantId
 */
public record VisualSlotId(String value) {
    /**
     * Кодек строкового представления
     * идентификатора визуальной области.
     *
     * <p>При декодировании проверяет допустимость
     * значения согласно контракту идентификатора.</p>
     *
     * <p>Недопустимые значения возвращаются
     * в виде ошибки декодирования.</p>
     */
    public static final Codec<VisualSlotId> CODEC = Codec.STRING.comapFlatMap(
        VisualSlotId::decode,
        VisualSlotId::value
    );

    /**
     * Создаёт идентификатор сменной визуальной области
     * и проверяет допустимость его значения.
     *
     * <p>Значение не должно быть пустым,
     * состоять только из пробельных символов
     * или содержать пробельные символы
     * в начале и конце строки.</p>
     *
     * <p>Проверка начальных и конечных пробельных
     * символов выполняется посредством
     * {@link String#strip()}.</p>
     *
     * <p>Допустимое значение сохраняется
     * без изменений.</p>
     *
     * @param value строковое значение идентификатора
     * @throws NullPointerException     если value
     *                                  равен {@code null}
     * @throws IllegalArgumentException если value
     *                                  является пустым,
     *                                  состоит только
     *                                  из пробельных символов
     *                                  или содержит их
     *                                  в начале или конце
     */
    public VisualSlotId {
        Objects.requireNonNull(value, "Visual slot value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Visual slot value cannot be blank");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalArgumentException(
                "Visual slot value must not contain leading or trailing whitespace");
        }
    }

    private static @NonNull DataResult<VisualSlotId> decode(
        @NonNull String value
    )
    {
        try {
            return DataResult.success(new VisualSlotId(value));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}
