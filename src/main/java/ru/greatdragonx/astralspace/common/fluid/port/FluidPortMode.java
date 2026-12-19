package ru.greatdragonx.astralspace.common.fluid.port;

import ru.greatdragonx.astralspace.common.machine.port.PortMode;

/**
 * Определяет режим внешнего доступа к жидкости
 * через жидкостный порт механизма.
 */
public enum FluidPortMode implements PortMode {
    /**
     * Разрешает подачу жидкости во входной резервуар.
     */
    INPUT,

    /**
     * Разрешает извлечение жидкости из выходного резервуара.
     */
    OUTPUT,

    /**
     * Запрещает передачу жидкости через порт.
     */
    DISABLED,

    /**
     * Разрешает сервисное извлечение жидкости
     * из специально разрешённого входного резервуара.
     */
    SERVICE;

    /**
     * Проверяет, разрешена ли подача жидкости через порт.
     *
     * @return {@code true}, если выбран режим {@link #INPUT}
     */
    @Override
    public boolean allowsInsert() {
        return this == INPUT;
    }

    /**
     * Проверяет, разрешено ли извлечение жидкости через порт.
     *
     * @return {@code true}, если выбран режим
     * {@link #OUTPUT} или {@link #SERVICE}
     */
    @Override
    public boolean allowsExtract() {
        return this == OUTPUT || this == SERVICE;
    }
}
