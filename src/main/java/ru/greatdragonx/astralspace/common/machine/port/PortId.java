package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;

/**
 * Стабильный идентификатор логического
 * ресурсного порта механизма.
 *
 * <p>Связывает тип идентификатора порта
 * с соответствующим типом режимов работы.</p>
 *
 * <p>Не определяет текущий режим, физическое
 * расположение или доступность порта.</p>
 *
 * @param <M> тип режимов работы порта
 */
public interface PortId<M extends Enum<M> & PortMode> {
    /**
     * Возвращает строковое обозначение порта.
     *
     * @return стабильное строковое значение
     * идентификатора
     */
    @NonNull String value();
}
