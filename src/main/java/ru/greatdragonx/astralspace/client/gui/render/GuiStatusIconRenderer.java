package ru.greatdragonx.astralspace.client.gui.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.client.gui.components.GuiStatusIcon;

import java.util.Objects;

/**
 * Выполняет отрисовку статусных иконок
 * механизмов из общего графического атласа.
 *
 * <p>Размер исходной области иконки фиксирован,
 * а размер её отображения определяется
 * вызывающим кодом.</p>
 *
 * @see GuiStatusIcon
 */
public final class GuiStatusIconRenderer {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/common/status_icons.png"
    );
    private static final int ATLAS_WIDTH = 256;
    private static final int ATLAS_HEIGHT = 256;
    private static final int ICON_SIZE = 32;

    private GuiStatusIconRenderer() {}

    /**
     * Отрисовывает указанную статусную иконку
     * из общего графического атласа.
     *
     * @param graphics контекст отрисовки
     * @param icon     отображаемая иконка
     * @param x        горизонтальная координата
     * @param y        вертикальная координата
     * @param size     размер отображаемой иконки
     * @throws NullPointerException     если graphics
     *                                  или icon равен null
     * @throws IllegalArgumentException если size
     *                                  не является положительным
     */
    public static void draw(
        @NonNull GuiGraphics graphics,
        @NonNull GuiStatusIcon icon,
        int x,
        int y,
        int size
    )
    {
        Objects.requireNonNull(graphics, "graphics cannot be null");
        Objects.requireNonNull(icon, "icon cannot be null");

        if (size <= 0) {
            throw new IllegalArgumentException("Icon size must be positive");
        }

        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            ATLAS,
            x,
            y,
            icon.getU(),
            icon.getV(),
            size,
            size,
            ICON_SIZE,
            ICON_SIZE,
            ATLAS_WIDTH,
            ATLAS_HEIGHT
        );
    }
}
