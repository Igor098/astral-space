package ru.greatdragonx.astralspace.modules.energy.client.screens;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.lwjgl.glfw.GLFW;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.client.gui.components.*;
import ru.greatdragonx.astralspace.client.gui.render.GuiStatusIconRenderer;
import ru.greatdragonx.astralspace.client.gui.render.GuiTextRenderer;
import ru.greatdragonx.astralspace.client.gui.tabs.*;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.network.SetMachinePortModePayload;
import ru.greatdragonx.astralspace.common.network.SetMachineRedstoneModePayload;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.CoalGeneratorBlock;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;
import ru.greatdragonx.astralspace.modules.energy.menus.CoalGeneratorMenu;

import java.util.*;

public class CoalGeneratorScreen extends AbstractContainerScreen<CoalGeneratorMenu> {
    private static final int MENU_WIDTH = 176;
    private static final int MENU_HEIGHT = 196;

    private static final int TEXTURE_WIDTH = 704;
    private static final int TEXTURE_HEIGHT = 784;

    private static final int FLAME_WIDTH = 14;
    private static final int FLAME_HEIGHT = 14;
    private static final int FLAME_X = 22;
    private static final int FLAME_Y = 54;

    private static final int ENERGY_MAX_HEIGHT = 44;
    private static final int ENERGY_BOTTOM_Y = 71;
    private static final int ENERGY_LEFT_X = 135;
    private static final int ENERGY_RIGHT_X = 160;

    private static final int COMBUSTION_FRAME_COUNT = 16;
    private static final int COMBUSTION_FRAME_TICKS = 4;

    private static final int STATUS_ICON_SIZE = 6;
    private static final int STATUS_ICON_GAP = 2;
    private static final int STATUS_ICON_Y = 79;
    private static final float STATUS_TEXT_Y = 80.0f;

    private static final float STATUS_PANEL_WIDTH = 62.0f;

    private static final List<GuiPortModeOption> ENERGY_MODE_OPTIONS = List.of(
        new GuiPortModeOption(
            "disabled",
            Component.translatable("gui.astralspace.port_mode.disabled")
        ),
        new GuiPortModeOption("output", Component.translatable("gui.astralspace.port_mode.output"))
    );
    private static final List<GuiPortModeOption> ITEM_MODE_OPTIONS = List.of(
        new GuiPortModeOption(
            "disabled",
            Component.translatable("gui.astralspace.port_mode.disabled")
        ),
        new GuiPortModeOption("input", Component.translatable("gui.astralspace.port_mode.input")),
        new GuiPortModeOption(
            "service",
            Component.translatable("gui.astralspace.port_mode.service")
        )
    );

    private static final Identifier SHELL = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/coal_generator/shell.png"
    );
    private static final Identifier WELLS = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/coal_generator/wells.png"
    );
    private static final Identifier ENERGY_FILL =
        Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "textures/gui/coal_generator/energy_fill.png"
        );
    private static final Identifier BURN_FILL = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/coal_generator/burn_fill.png"
    );

    private static final Identifier ENERGY_ICON =
        Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "textures/gui/common/tabs/energy_statistics.png"
        );
    private static final Identifier SIDE_CONFIG_ICON =
        Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "textures/gui/common/tabs/side_configuration.png"
        );

    private static final Identifier[] COMBUSTION_FRAMES = createCombustionFrames();

    private final GuiTabGroup leftTabs;
    private final GuiTabGroup rightTabs;

    private final List<GuiInfoEntry> infoEntries;
    private final GuiMachineInfoTab machineInfoTab;
    private final GuiStatisticsTab statisticsTab;
    private final GuiSideConfigTab sideConfigTab;
    private final GuiRedstoneControlTab redstoneControlTab;
    private GuiSideConfigData sideConfigData;

    public CoalGeneratorScreen(CoalGeneratorMenu menu, Inventory playerInventory, Component title)
    {
        super(menu, playerInventory, title);

        this.imageWidth = MENU_WIDTH;
        this.imageHeight = MENU_HEIGHT;

        this.sideConfigData = this.buildSideConfigData();

        infoEntries = this.createInfoEntries();

        this.machineInfoTab = new GuiMachineInfoTab(this.font);

        this.statisticsTab = new GuiStatisticsTab(this.font, ENERGY_ICON);

        this.sideConfigTab = new GuiSideConfigTab(
            this.font,
            SIDE_CONFIG_ICON,
            (side, portType, modeId) -> ClientPacketDistributor.sendToServer(new SetMachinePortModePayload(
                side,
                portType,
                modeId
            ))
        );

        this.redstoneControlTab = new GuiRedstoneControlTab(this.font);

        this.leftTabs = new GuiTabGroup(List.of(this.machineInfoTab, this.statisticsTab));

        this.rightTabs = new GuiTabGroup(List.of(this.sideConfigTab, this.redstoneControlTab));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        this.sideConfigData = this.buildSideConfigData();
        this.machineInfoTab.tick();
        this.statisticsTab.tick();
        this.sideConfigTab.tick();
        this.redstoneControlTab.tick();
    }

    @Override
    public void render(@NonNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        super.render(graphics, mouseX, mouseY, partialTick);

        this.sideConfigTab.renderDropdownOverlay(
            graphics,
            mouseX,
            mouseY,
            this.getRightTabsX(),
            this.getRightTabsY(),
            this.height,
            this.sideConfigData
        );

        this.renderTooltip(graphics, mouseX, mouseY);
        this.renderEnergyTooltip(graphics, mouseX, mouseY);
        this.renderBurnTooltip(graphics, mouseX, mouseY);

        Component tooltip = Component.translatable(
            "gui.astralspace.energy_statistics.rate.tooltip",
            this.menu.getCurrentProductionRate()
        );

        int statisticsTabY = this.leftTabs.getTabY(this.statisticsTab, this.getLeftTabsY());

        this.statisticsTab.renderTooltip(
            graphics,
            mouseX,
            mouseY,
            this.leftPos,
            statisticsTabY,
            tooltip
        );

        int redstoneTabY = this.rightTabs.getTabY(this.redstoneControlTab, this.getRightTabsY());

        this.redstoneControlTab.renderTooltip(
            graphics,
            mouseX,
            mouseY,
            this.getRightTabsX(),
            redstoneTabY,
            this.menu.getRedstoneControlMode()
        );

        int machineInfoTabY = this.leftTabs.getTabY(this.machineInfoTab, this.getLeftTabsY());

        this.machineInfoTab.renderTooltip(graphics, mouseX, mouseY, this.leftPos, machineInfoTabY);
    }

    @Override
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubled)
    {
        if (this.sideConfigTab.handleDropdownClick(
            event,
            this.getRightTabsX(),
            this.getRightTabsY(),
            this.height,
            this.sideConfigData
        ))
        {
            return true;
        }

        boolean isLeftGroupClicked = this.leftTabs.mouseClicked(
            event,
            this.leftPos,
            this.getLeftTabsY()
        );
        if (isLeftGroupClicked) {
            return true;
        }

        boolean isRightGroupClicked = this.rightTabs.mouseClicked(
            event,
            this.getRightTabsX(),
            this.getRightTabsY()
        );

        if (isRightGroupClicked) {
            return true;
        }

        int machineTabY = this.leftTabs.getTabY(this.machineInfoTab, this.getLeftTabsY());
        boolean isMachineTabInfoScrollClicked = this.machineInfoTab.mouseClicked(
            event.x(),
            event.y(),
            event.button(),
            this.leftPos,
            machineTabY,
            this.infoEntries
        );

        if (isMachineTabInfoScrollClicked) {
            return true;
        }

        if (this.sideConfigTab.mouseClicked(
            event,
            this.getRightTabsX(),
            this.getRightTabsY(),
            this.sideConfigData
        ))
        {
            return true;
        }

        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int redstoneTabY = this.rightTabs.getTabY(
                this.redstoneControlTab,
                this.getRightTabsY()
            );

            RedstoneControlMode clickedMode = this.redstoneControlTab.getHoveredMode(
                event.x(),
                event.y(),
                this.getRightTabsX(),
                redstoneTabY
            );

            if (clickedMode != null) {
                ClientPacketDistributor.sendToServer(new SetMachineRedstoneModePayload(clickedMode));
                return true;
            }
        }

        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dragX, double dragY)
    {
        boolean isMachineTabInfoTextDragged = this.machineInfoTab.mouseDragged(
            event.y(),
            event.button(),
            this.infoEntries
        );

        if (isMachineTabInfoTextDragged) {
            return true;
        }

        if (this.sideConfigTab.mouseDragged(event, dragX, dragY)) {
            return true;
        }

        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        boolean isMachineTabInfoTextReleased = this.machineInfoTab.mouseReleased(event.button());

        if (isMachineTabInfoTextReleased) {
            return true;
        }

        BlockState blockState = this.getPreviewBlockState();
        Direction facing = blockState.getValue(CoalGeneratorBlock.FACING);

        if (this.sideConfigTab.mouseReleased(
            event,
            this.minecraft.getWindow().getGuiScale(),
            facing
        ))
        {
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY)
    {
        if (this.sideConfigTab.mouseScrolled(
            mouseX,
            mouseY,
            scrollY,
            this.getRightTabsX(),
            this.getRightTabsY(),
            this.sideConfigData
        ))
        {
            return true;
        }

        int machineTabY = this.leftTabs.getTabY(this.machineInfoTab, this.getLeftTabsY());

        boolean isMachineTabMouseScrolled = this.machineInfoTab.mouseScrolled(
            mouseX,
            mouseY,
            scrollY,
            this.leftPos,
            machineTabY,
            this.infoEntries
        );

        if (isMachineTabMouseScrolled) {
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void renderBg(
        @NonNull GuiGraphics graphics,
        float partialTick,
        int mouseX,
        int mouseY
    )
    {
        this.drawGuiLayer(graphics, WELLS);
        this.drawEnergyFill(graphics);
        this.drawCombustion(graphics);
        this.drawGuiLayer(graphics, SHELL);

        this.drawBurningFlame(graphics);

        this.drawBurnTime(graphics);
        this.drawEnergyAmount(graphics);
        this.drawGeneratorStatus(graphics);

        int machineInfoTabY = this.getLeftTabsY();

        this.machineInfoTab.render(
            graphics,
            this.infoEntries,
            this.leftPos,
            machineInfoTabY,
            partialTick
        );

        int statisticsTabY = this.leftTabs.getTabY(this.statisticsTab, machineInfoTabY);

        this.statisticsTab.render(
            graphics,
            this.leftPos,
            statisticsTabY,
            partialTick,
            this.createStatisticsData()
        );

        this.sideConfigTab.render(
            this.getRightTabsX(),
            this.getRightTabsY(),
            partialTick,
            graphics,
            Component.translatable("gui.astralspace.side_config.title"),
            this.getPreviewBlockState(),
            this.sideConfigData
        );

        int redstoneTabY = this.rightTabs.getTabY(this.redstoneControlTab, this.getRightTabsY());

        this.redstoneControlTab.render(
            graphics,
            this.menu.getRedstoneControlMode(),
            this.menu.isRedstoneBlocked(),
            this.menu.hasRedstoneSignal(),
            this.getRightTabsX(),
            redstoneTabY,
            partialTick
        );
    }

    @Override
    protected void renderLabels(@NonNull GuiGraphics graphics, int mouseX, int mouseY)
    {
        float scale = Math.min(0.65f, 112.0f / Math.max(1, this.font.width(this.title)));

        float textWidth = this.font.width(this.title) * scale;
        float x = (MENU_WIDTH - textWidth) / 2.0f;
        float y = 6.0f;

        GuiTextRenderer.drawScaledText(graphics, this.font, this.title, x, y, scale, 0xFFE4E8EC);
    }

    private @NonNull GuiStatisticsData createStatisticsData() {
        Component title = Component.translatable("gui.astralspace.energy_statistics.title");
        List<GuiStatisticEntry> entries = List.of(
            new GuiStatisticEntry(
                Component.translatable(
                    "gui.astralspace.energy_statistics.generation"),
                Component.literal(this.menu.getCurrentProductionRate() + " FE/t")
            ),
            new GuiStatisticEntry(
                Component.translatable("gui.astralspace.energy_statistics.max_generation"),
                Component.literal(CoalGeneratorBlockEntity.ENERGY_GENERATION_PER_TICK + " FE/t")
            ),
            new GuiStatisticEntry(
                Component.translatable("gui.astralspace.energy_statistics.transfer"),
                Component.literal(this.menu.getCurrentTransferRate() + " FE/t")
            )
        );
        return new GuiStatisticsData(title, entries);
    }

    /**
     * Отрисовывает полноразмерный графический слой
     * в пределах основного интерфейса генератора.
     *
     * @param graphics контекст отрисовки
     * @param texture  текстура графического слоя
     */
    private void drawGuiLayer(@NonNull GuiGraphics graphics, @NonNull Identifier texture) {
        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            texture,
            this.leftPos,
            this.topPos,
            0.0f,
            0.0f,
            MENU_WIDTH,
            MENU_HEIGHT,
            TEXTURE_WIDTH,
            TEXTURE_HEIGHT,
            TEXTURE_WIDTH,
            TEXTURE_HEIGHT
        );
    }

    /**
     * Отрисовывает заполнение энергетической шкалы
     * пропорционально накопленной энергии.
     *
     * @param graphics контекст отрисовки
     */
    private void drawEnergyFill(@NonNull GuiGraphics graphics) {
        int energyStored = this.menu.getEnergyStored();
        int energyCapacity = this.menu.getEnergyCapacity();

        int height = (int) (
            (long) energyStored * ENERGY_MAX_HEIGHT / energyCapacity
        );
        if (height <= 0) {
            return;
        }

        height = Math.min(height, ENERGY_MAX_HEIGHT);

        int x1 = this.leftPos + ENERGY_LEFT_X;
        int x2 = this.leftPos + ENERGY_RIGHT_X;

        int y1 = this.topPos + ENERGY_BOTTOM_Y - height;
        int y2 = this.topPos + ENERGY_BOTTOM_Y;

        graphics.enableScissor(x1, y1, x2, y2);

        this.drawGuiLayer(graphics, ENERGY_FILL);

        graphics.disableScissor();
    }

    /**
     * Отрисовывает анимированную камеру сгорания
     * во время производства энергии.
     *
     * @param graphics контекст отрисовки
     */
    private void drawCombustion(@NonNull GuiGraphics graphics) {
        if (this.menu.getFrontState() == CoalGeneratorFrontState.OFF) {
            return;
        }

        this.drawGuiLayer(graphics, this.getCombustionFrameTexture());
    }

    /**
     * Отрисовывает заполнение индикатора горения
     * пропорционально оставшейся длительности
     * текущего топливного цикла.
     *
     * @param graphics контекст отрисовки
     */
    private void drawBurningFlame(@NonNull GuiGraphics graphics) {
        int height = this.getBurnFillHeight(FLAME_HEIGHT);
        if (height <= 0) {
            return;
        }

        int x = this.leftPos + FLAME_X;
        int y = this.topPos + FLAME_Y;

        graphics.enableScissor(x, y + FLAME_HEIGHT - height, x + FLAME_WIDTH, y + FLAME_HEIGHT);

        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            BURN_FILL,
            x,
            y,
            0.0f,
            0.0f,
            FLAME_WIDTH,
            FLAME_HEIGHT,
            56,
            56,
            56,
            56
        );

        graphics.disableScissor();
    }

    /**
     * Отрисовывает оставшееся время текущего
     * топливного цикла в формате MM:SS.
     *
     * @param graphics контекст отрисовки
     */
    private void drawBurnTime(@NonNull GuiGraphics graphics) {
        long seconds = (Math.max(0, this.menu.getBurnTime()) + 19L) / 20;

        Component label = Component.literal(String.format(
            Locale.ROOT,
            "%02d:%02d",
            seconds / 60,
            seconds % 60
        ));

        float scale = Math.min(0.52f, 24.0f / Math.max(1, this.font.width(label)));

        float textWidth = this.font.width(label) * scale;
        float x = this.leftPos + 30 - textWidth / 2;
        float y = this.topPos + 80;

        GuiTextRenderer.drawScaledText(graphics, this.font, label, x, y, scale, 0xFFE4E8EC);
    }

    /**
     * Отрисовывает компактное представление
     * накопленной энергии и ёмкости буфера.
     *
     * @param graphics контекст отрисовки
     */
    private void drawEnergyAmount(@NonNull GuiGraphics graphics) {
        int amount = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();

        Component label = Component.literal(String.format(
            Locale.ROOT,
            "%.0fk / %.0fk",
            amount / 1000.0,
            capacity / 1000.0
        ));

        float scale = Math.min(0.54f, 24.0f / Math.max(1, this.font.width(label)));

        float textWidth = this.font.width(label) * scale;
        float x = this.leftPos + 147 - textWidth / 2;
        float y = this.topPos + 80;

        GuiTextRenderer.drawScaledText(graphics, this.font, label, x, y, scale, 0xFFE4E8EC);
    }

    private void drawGeneratorStatus(@NonNull GuiGraphics graphics) {
        CoalGeneratorGuiStatus status = this.getGeneratorStatus();
        Component label = status.getLabel();

        float scale = Math.min(
            0.50f,
            (STATUS_PANEL_WIDTH - STATUS_ICON_SIZE - STATUS_ICON_GAP) /
                Math.max(1, this.font.width(label))
        );

        float textWidth = this.font.width(label) * scale;
        float totalWidth = STATUS_ICON_SIZE + STATUS_ICON_GAP + textWidth;

        float startX = this.leftPos + (MENU_WIDTH - totalWidth) / 2.0f;
        int iconX = Math.round(startX);
        int iconY = this.topPos + STATUS_ICON_Y;

        float textX = startX + STATUS_ICON_SIZE + STATUS_ICON_GAP;
        float textY = this.topPos + STATUS_TEXT_Y;
        int color = status.getColor();

        GuiStatusIconRenderer.draw(graphics, status.getIcon(), iconX, iconY, STATUS_ICON_SIZE);
        GuiTextRenderer.drawScaledText(graphics, this.font, label, textX, textY, scale, color);
    }

    private void renderEnergyTooltip(@NonNull GuiGraphics graphics, int mouseX, int mouseY) {
        if (!this.isEnergyTankHovered(mouseX, mouseY)) {
            return;
        }

        Component tooltip = Component.translatable(
            "gui.astralspace.tooltip.energy",
            this.menu.getEnergyStored(),
            this.menu.getEnergyCapacity()
        );

        graphics.setTooltipForNextFrame(this.font, tooltip, mouseX, mouseY);
    }

    private void renderBurnTooltip(@NonNull GuiGraphics graphics, int mouseX, int mouseY) {
        if (!this.isBurnIndicatorHovered(mouseX, mouseY)) {
            return;
        }

        Component tooltip = Component.translatable(
            "gui.astralspace.tooltip.burn_time",
            this.menu.getBurnTime(),
            this.menu.getBurnDuration()
        );

        graphics.setTooltipForNextFrame(this.font, tooltip, mouseX, mouseY);
    }

    /**
     * Определяет отображаемый статус генератора
     * на основании синхронизированных данных меню.
     *
     * <p>Блокировка редстоуном и недостаточная
     * свободная ёмкость энергетического буфера
     * имеют приоритет над состоянием топливного цикла.</p>
     *
     * @return текущий статус генератора
     */
    private CoalGeneratorGuiStatus getGeneratorStatus() {
        if (this.menu.isRedstoneBlocked()) {
            return CoalGeneratorGuiStatus.REDSTONE_DISABLED;
        }

        int freeSpace = this.menu.getEnergyCapacity() - this.menu.getEnergyStored();
        if (freeSpace < CoalGeneratorBlockEntity.ENERGY_GENERATION_PER_TICK) {
            return CoalGeneratorGuiStatus.BUFFER_FULL;
        }

        return switch (this.menu.getFrontState()) {
            case RUNNING_NORMAL -> CoalGeneratorGuiStatus.RUNNING;
            case RUNNING_LOW_FUEL -> CoalGeneratorGuiStatus.LOW_FUEL;
            case OFF -> this.menu.getBurnTime() > 0 ? CoalGeneratorGuiStatus.RUNNING :
                CoalGeneratorGuiStatus.NO_FUEL;
        };
    }

    private int getBurnFillHeight(int maxHeight) {
        int burnTime = this.menu.getBurnTime();
        int burnDuration = this.menu.getBurnDuration();

        if (burnDuration <= 0) {
            return 0;
        }

        int height = (int) (
            (long) burnTime * maxHeight / burnDuration
        );
        return Math.clamp(height, 0, maxHeight);
    }

    private boolean isEnergyTankHovered(int mouseX, int mouseY) {
        int x1 = this.leftPos + ENERGY_LEFT_X;
        int y1 = this.topPos + ENERGY_BOTTOM_Y - ENERGY_MAX_HEIGHT;
        int x2 = this.leftPos + ENERGY_RIGHT_X;
        int y2 = this.topPos + ENERGY_BOTTOM_Y;

        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
    }

    private boolean isBurnIndicatorHovered(int mouseX, int mouseY) {
        int x1 = this.leftPos + FLAME_X;
        int y1 = this.topPos + FLAME_Y;

        int x2 = x1 + FLAME_WIDTH;
        int y2 = y1 + FLAME_HEIGHT;

        return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
    }

    private @NonNull @Unmodifiable List<GuiInfoEntry> createInfoEntries() {
        return List.of(
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.name"),
                true
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.description"), false
            ),
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.fuel.title"),
                true
            ),
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.fuel.description"),
                false
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.specs.title"), true
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.specs.generation",
                    CoalGeneratorBlockEntity.ENERGY_GENERATION_PER_TICK
                ), false
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.specs.capacity",
                    CoalGeneratorBlockEntity.ENERGY_CAPACITY
                ), false
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.specs.transfer",
                    CoalGeneratorBlockEntity.MAX_EXTRACT
                ), false
            ),
            new GuiInfoEntry(
                Component.translatable(
                    "gui.astralspace.coal_generator.info.features.title"), true
            ),
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.features.pause"),
                false
            ),
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.features.outputs"),
                false
            ),
            new GuiInfoEntry(
                Component.translatable("gui.astralspace.coal_generator.info.features.redstone"),
                false
            )
        );
    }

    /**
     * Формирует снимок конфигурации ресурсных
     * портов генератора на основании данных меню.
     *
     * <p>Включает доступные энергетические и
     * предметные порты каждой логической стороны,
     * в том числе отключённые порты.</p>
     *
     * @return данные для вкладки настройки сторон
     */
    private @NonNull GuiSideConfigData buildSideConfigData() {
        Map<MachineSide, List<GuiPortEntry>> data = new HashMap<>();

        for (MachineSide side : MachineSide.values()) {
            List<GuiPortEntry> entries = new ArrayList<>();

            EnergyPortMode energyMode = this.menu.getEnergyPortMode(side);
            if (energyMode != null) {
                String currentModeId = energyMode.name().toLowerCase(Locale.ROOT);

                entries.add(new GuiPortEntry(
                    VisualPortType.ENERGY,
                    currentModeId,
                    ENERGY_MODE_OPTIONS
                ));
            }

            ItemPortMode itemMode = this.menu.getItemPortMode(side);
            if (itemMode != null) {
                String currentModeId = itemMode.name().toLowerCase(Locale.ROOT);
                entries.add(new GuiPortEntry(
                    VisualPortType.ITEM,
                    currentModeId,
                    ITEM_MODE_OPTIONS
                ));
            }

            data.put(side, entries);
        }

        return new GuiSideConfigData(data);
    }

    /**
     * Возвращает исходное состояние блока
     * для отображения генератора
     * во вкладке настройки сторон.
     *
     * @return состояние блока для превью
     */
    private @NonNull BlockState getPreviewBlockState() {
        return EnergyBlocks.COAL_GENERATOR.get().defaultBlockState();
    }

    /**
     * Возвращает текущий кадр циклической анимации
     * камеры сгорания на основании игрового времени.
     *
     * @return текстура текущего кадра
     */
    private @NonNull Identifier getCombustionFrameTexture() {
        long gameTime = this.minecraft.level == null ? 0L : this.minecraft.level.getGameTime();

        int frameIndex = (int) Math.floorMod(
            gameTime / COMBUSTION_FRAME_TICKS,
            (long) COMBUSTION_FRAMES.length
        );

        return COMBUSTION_FRAMES[frameIndex];
    }

    private int getRightTabsX() {
        return this.leftPos + this.imageWidth;
    }

    private int getRightTabsY() {
        return this.topPos + 2;
    }

    private int getLeftTabsY() {
        return this.topPos + 2;
    }

    /**
     * Формирует массив идентификаторов для кадров
     * анимации камеры сгорания.
     *
     * @return кадры в порядке воспроизведения
     */
    private static Identifier @NonNull [] createCombustionFrames() {
        Identifier[] frames = new Identifier[COMBUSTION_FRAME_COUNT];

        for (int index = 0; index < frames.length; index++) {
            frames[index] = Identifier.fromNamespaceAndPath(
                AstralSpace.MOD_ID, String.format(
                    java.util.Locale.ROOT,
                    "textures/gui/coal_generator/animated/combustion_%02d.png",
                    index
                )
            );
        }

        return frames;
    }
}
