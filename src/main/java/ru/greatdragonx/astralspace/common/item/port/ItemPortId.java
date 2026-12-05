package ru.greatdragonx.astralspace.common.item.port;

import java.util.Objects;

/**
 * Уникальный идентификатор предметного порта
 * в пределах одного механизма.
 *
 * <p>Используется для идентификации портов,
 * управления их конфигурацией и применения
 * ограничений доступа к предметным слотам.</p>
 *
 * <p>Идентификатор не определяет физическое направление
 * порта, его режим работы или тип предмета.
 * Не является глобальным идентификатором
 * в пределах Minecraft-мира.</p>
 *
 * @param value стабильное непустое строковое
 *              обозначение предметного порта
 */
public record ItemPortId(String value) {
    /**
     * Создаёт идентификатор логического
     * предметного порта.
     *
     * <p>Строковое значение должно быть непустым
     * и не должно содержать пробельных символов
     * в начале или конце строки.</p>
     *
     * <p>Переданное значение сохраняется без
     * нормализации и дополнительных преобразований.</p>
     *
     * <p>Уникальность идентификатора в пределах
     * механизма проверяется компонентами,
     * использующими данный идентификатор,
     * а не самим идентификатором.</p>
     *
     * @param value строковое обозначение
     *              предметного порта
     * @throws NullPointerException     если value
     *                                  равен {@code null}
     * @throws IllegalArgumentException если value
     *                                  пуст, состоит
     *                                  только из пробельных
     *                                  символов или содержит
     *                                  пробельные символы
     *                                  в начале или конце
     */
    public ItemPortId {
        Objects.requireNonNull(value, "Item port value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Item port value cannot be blank");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalArgumentException(
                "Item port value must not have leading or trailing whitespace");
        }
    }
}
