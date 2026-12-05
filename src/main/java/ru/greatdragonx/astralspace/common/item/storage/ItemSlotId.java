package ru.greatdragonx.astralspace.common.item.storage;

import java.util.Objects;

/**
 * Уникальный идентификатор предметного слота
 * в пределах одного механизма.
 *
 * <p>Используется для независимой идентификации
 * слотов, сопоставления их с внутренними
 * индексами хранилища и последующего сохранения
 * и восстановления содержимого.</p>
 *
 * <p>Идентификатор не зависит от индекса слота,
 * его вместимости, производственной роли
 * или текущего содержимого.</p>
 *
 * <p>Значение должно быть непустым и не должно
 * содержать начальных или конечных пробельных
 * символов. Регистр символов сохраняется.</p>
 *
 * <p>Идентификатор не является глобальным
 * идентификатором в пределах Minecraft-мира.</p>
 *
 * @param value стабильное строковое обозначение
 *              предметного слота
 */
public record ItemSlotId(String value) {
    /**
     * Создаёт идентификатор предметного слота.
     *
     * <p>Значение проверяется на отсутствие
     * {@code null}, пустой строки и пробельных
     * символов по краям.</p>
     *
     * <p>Исходная строка не изменяется
     * и не нормализуется.</p>
     *
     * @throws NullPointerException     если
     *                                  {@code value}
     *                                  равен {@code null}
     * @throws IllegalArgumentException если значение
     *                                  пустое, состоит
     *                                  только из пробельных
     *                                  символов либо
     *                                  содержит их
     *                                  по краям
     */
    public ItemSlotId {
        Objects.requireNonNull(value, "Item slot value cannot be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Item slot value cannot be blank");
        }
        if (!value.equals(value.strip())) {
            throw new IllegalArgumentException(
                "Item slot value must not have leading or trailing whitespace");
        }
    }
}
