package ru.greatdragonx.astralspace.common.item.port;

import ru.greatdragonx.astralspace.common.machine.port.PortMode;

/**
 * Определяет режим внешнего доступа к предметам
 * через предметный порт механизма.
 */
public enum ItemPortMode implements PortMode {
    /**
     * Разрешает вставку предметов во входные слоты.
     */
    INPUT,

    /**
     * Разрешает извлечение предметов из выходных слотов.
     */
    OUTPUT,

    /**
     * Запрещает передачу предметов через порт.
     */
    DISABLED,

    /**
     * Разрешает сервисное извлечение предметов
     * из явно разрешённых входных слотов.
     */
    SERVICE;

    /**
     * Проверяет, разрешена ли вставка предметов через порт.
     *
     * @return {@code true}, если выбран режим {@link #INPUT}
     */
    @Override
    public boolean allowsInsert() {
        return this == INPUT;
    }

    /**
     * Проверяет, разрешено ли извлечение предметов через порт.
     *
     * @return {@code true}, если выбран режим
     * {@link #OUTPUT} или {@link #SERVICE}
     */
    @Override
    public boolean allowsExtract() {
        return this == OUTPUT || this == SERVICE;
    }
}
