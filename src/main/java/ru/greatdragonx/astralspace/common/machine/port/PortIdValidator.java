package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Валидатор строковых значений идентификаторов
 * логических ресурсных портов.
 *
 * <p>Определяет общие требования к значениям
 * идентификаторов независимо от типа ресурса.</p>
 *
 * <p>Не нормализует значения и не проверяет
 * уникальность идентификаторов.</p>
 *
 * @see PortId
 */
public final class PortIdValidator {
    private PortIdValidator() {}

    /**
     * Проверяет корректность строкового значения
     * идентификатора ресурсного порта.
     *
     * <p>Сохраняет регистр символов и допускает
     * пробельные символы внутри строки.</p>
     *
     * @param value проверяемое строковое значение
     * @throws NullPointerException     если value
     *                                  равен {@code null}
     * @throws IllegalArgumentException если значение
     *                                  пустое, состоит только
     *                                  из пробельных символов
     *                                  или содержит пробельные
     *                                  символы по краям
     */
    public static void validate(@NonNull String value) {
        Objects.requireNonNull(value, "Port value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Port value cannot be blank");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalArgumentException(
                "Port value must not have leading or trailing whitespace");
        }
    }
}
