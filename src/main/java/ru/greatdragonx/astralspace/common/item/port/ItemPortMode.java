package ru.greatdragonx.astralspace.common.item.port;

/**
 * Определяет режим внешнего доступа к предметам
 * через предметный порт механизма.
 */
public enum ItemPortMode {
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
    public boolean allowsInsert() {
        return this == INPUT;
    }

    /**
     * Проверяет, разрешено ли извлечение предметов через порт.
     *
     * @return {@code true}, если выбран режим
     * {@link #OUTPUT} или {@link #SERVICE}
     */
    public boolean allowsExtract() {
        return this == OUTPUT || this == SERVICE;
    }
}
