package ru.greatdragonx.astralspace.common.machine.visual;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Неизменяемый логический идентификатор
 * варианта сменной визуальной области.
 *
 * <p>Используется для выбора геометрии
 * в контексте конкретной визуальной области.</p>
 *
 * <p>Не определяет принадлежность к области,
 * геометрию варианта или рабочее состояние
 * механизма.</p>
 *
 * <p>Идентификатор представлен непустой строкой
 * без начальных и конечных пробельных символов.
 * Регистр символов имеет значение.
 * Автоматическая нормализация не выполняется.</p>
 *
 * @param value строковое значение идентификатора
 * @see VisualSlotId
 */
public record VisualVariantId(String value) {
    /**
     * Кодек строкового представления
     * идентификатора визуального варианта.
     *
     * <p>При декодировании проверяет допустимость
     * значения согласно контракту идентификатора.</p>
     *
     * <p>Недопустимые значения возвращаются
     * в виде ошибки декодирования.</p>
     */
    public static final Codec<VisualVariantId> CODEC =
        Codec.STRING.comapFlatMap(VisualVariantId::decode, VisualVariantId::value);

    /**
     * Создаёт идентификатор визуального варианта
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
    public VisualVariantId {
        Objects.requireNonNull(value, "Visual variant value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Visual variant value cannot be blank");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalArgumentException(
                "Visual variant value must not contain leading or trailing whitespace");
        }
    }

    private static @NonNull DataResult<VisualVariantId> decode(
        @NonNull String value
    )
    {
        try {
            return DataResult.success(new VisualVariantId(value));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}
