package ru.greatdragonx.astralspace.client.gui.components;

import ru.greatdragonx.astralspace.client.gui.render.GuiStatusIconRenderer;

/**
 * Иконки статусов механизмов,
 * размещённые в общем графическом атласе.
 *
 * <p>Каждая иконка определяет координаты
 * исходной области текстуры в пикселях.</p>
 *
 * <p>Координаты существующих иконок должны
 * сохраняться при расширении атласа.</p>
 *
 * @see GuiStatusIconRenderer
 */
public enum GuiStatusIcon {
    ENERGY_GENERATION(0, 0),
    ENERGY_BUFFER_FULL(32, 0),
    REDSTONE_DISABLED(64, 0),
    SOLID_FUEL_LOW(96, 0),
    SOLID_FUEL_EMPTY(128, 0),
    LIQUID_FUEL_LOW(160, 0),
    LIQUID_FUEL_EMPTY(192, 0);

    private final int u;
    private final int v;

    /**
     * Создаёт описание области иконки в атласе.
     *
     * @param u горизонтальная координата
     * @param v вертикальная координата
     */
    GuiStatusIcon(int u, int v) {
        this.u = u;
        this.v = v;
    }

    public int getU() {
        return this.u;
    }

    public int getV() {
        return this.v;
    }
}
