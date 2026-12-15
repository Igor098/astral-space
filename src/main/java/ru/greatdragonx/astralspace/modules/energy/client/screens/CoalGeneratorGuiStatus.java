package ru.greatdragonx.astralspace.modules.energy.client.screens;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.client.gui.components.GuiStatusIcon;

import java.util.Objects;

/**
 * Отображаемые состояния угольного генератора.
 *
 * <p>Определяет текстовую подпись, цвет текста
 * и статусную иконку для каждого состояния.</p>
 */
public enum CoalGeneratorGuiStatus {
    RUNNING(
        "gui.astralspace.coal_generator.status.running",
        0xFF388A54,
        GuiStatusIcon.ENERGY_GENERATION
    ),
    LOW_FUEL(
        "gui.astralspace.coal_generator.status.low_fuel",
        0xFFE99142,
        GuiStatusIcon.SOLID_FUEL_LOW
    ),
    BUFFER_FULL(
        "gui.astralspace.coal_generator.status.buffer_full",
        0xFFB8C0C8,
        GuiStatusIcon.ENERGY_BUFFER_FULL
    ),
    NO_FUEL(
        "gui.astralspace.coal_generator.status.no_fuel",
        0xFFB84444,
        GuiStatusIcon.SOLID_FUEL_EMPTY
    ),
    REDSTONE_DISABLED(
        "gui.astralspace.coal_generator.status.redstone_disabled",
        0xFF8A98A6,
        GuiStatusIcon.REDSTONE_DISABLED
    );

    private final String translationKey;
    private final int color;
    private final GuiStatusIcon icon;

    /**
     * Создаёт описание отображаемого статуса.
     *
     * @param translationKey ключ локализации статуса
     * @param color          цвет текста в формате ARGB
     * @param icon           статусная иконка
     * @throws NullPointerException если icon равен null
     */
    CoalGeneratorGuiStatus(String translationKey, int color, @NonNull GuiStatusIcon icon)
    {
        this.translationKey = translationKey;
        this.color = color;
        this.icon = Objects.requireNonNull(icon, "icon cannot be null");
    }

    public @NonNull Component getLabel() {
        return Component.translatable(this.translationKey);
    }

    public int getColor() {
        return this.color;
    }

    public @NonNull GuiStatusIcon getIcon() {
        return this.icon;
    }
}
