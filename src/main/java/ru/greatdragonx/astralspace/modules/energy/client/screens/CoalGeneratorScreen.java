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
import ru.greatdragonx.astralspace.modules.energy.menus.CoalGeneratorMenu;

import java.util.*;

public class CoalGeneratorScreen extends AbstractContainerScreen<CoalGeneratorMenu> {
    private static final int MENU_WIDTH = 176;
    private static final int MENU_HEIGHT = 166;

    private static final int ENERGY_BAR_WIDTH = 96;

    private static final int FLAME_WIDTH = 14;
    private static final int FLAME_HEIGHT = 14;

    private static final int FLAME_X = 24;
    private static final int FLAME_Y = 55;

    private static final int STATUS_ICON_SIZE = 8;
    private static final int STATUS_ICON_GAP = 3;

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

    private static final Identifier STATUS_ICONS =
        Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "textures/gui/coal_generator/status_icons.png"
        );
    private static final Identifier BACKGROUND = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/coal_generator.png"
    );
    private static final Identifier FLAME_EMPTY =
        Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "textures/gui/coal_generator/flame_empty.png"
        );
    private static final Identifier FLAME_FULL = Identifier.fromNamespaceAndPath(
        AstralSpace.MOD_ID,
        "textures/gui/coal_generator/flame_full.png"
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
        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            BACKGROUND,
            this.leftPos,
            this.topPos,
            0,
            0,
            MENU_WIDTH,
            MENU_HEIGHT,
            MENU_WIDTH,
            MENU_HEIGHT
        );
        this.inventoryLabelY = 74;
        this.drawEnergyBar(graphics);
        this.drawBurningFlame(graphics);
        this.drawEnergyText(graphics);
        this.drawGeneratorStatus(graphics);
        this.drawFuelLabel(graphics);
        this.drawEnergyLabel(graphics);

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
        float scale = 0.75f;

        this.drawScaledText(
            graphics,
            this.title,
            this.titleLabelX + 1,
            this.titleLabelY + 2,
            scale,
            0xFFE4E8EC
        );

        this.drawScaledText(
            graphics,
            this.playerInventoryTitle,
            this.inventoryLabelX,
            this.inventoryLabelY + 1,
            scale,
            0xFFD6DCE1
        );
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

    private void drawScaledText(
        @NonNull GuiGraphics graphics,
        Component text,
        float x,
        float y,
        float scale,
        int color
    )
    {
        graphics.pose().pushMatrix();

        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);

        graphics.drawString(this.font, text, 0, 0, color, false);

        graphics.pose().popMatrix();
    }

    private void drawEnergyBar(@NonNull GuiGraphics graphics) {
        int barX = this.leftPos + 65;
        int barY = this.topPos + 36;

        graphics.fill(barX, barY, barX + ENERGY_BAR_WIDTH, barY + 10, 0xFF33363B);

        int filledWidth = this.getEnergyBarWidth(ENERGY_BAR_WIDTH);
        graphics.fill(barX, barY, barX + filledWidth, barY + 10, 0xFF48A878);
    }

    private void drawBurningFlame(@NonNull GuiGraphics graphics) {
        int x = this.leftPos + FLAME_X;
        int y = this.topPos + FLAME_Y;

        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            FLAME_EMPTY,
            x,
            y,
            0,
            0,
            FLAME_WIDTH,
            FLAME_HEIGHT,
            FLAME_WIDTH,
            FLAME_HEIGHT
        );

        int filledHeight = this.getBurnFillHeight(FLAME_HEIGHT);
        if (filledHeight <= 0) {
            return;
        }

        int offset = FLAME_HEIGHT - filledHeight;

        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            FLAME_FULL,
            x,
            y + offset,
            0,
            offset,
            FLAME_WIDTH,
            filledHeight,
            FLAME_WIDTH,
            FLAME_HEIGHT
        );
    }

    private void drawEnergyText(@NonNull GuiGraphics graphics) {
        int amount = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();

        Component label = Component.literal(amount + " / " + capacity + " FE");

        float scale = 0.5f;

        float textWidth = this.font.width(label) * scale;
        float textX = this.leftPos + 65 + (ENERGY_BAR_WIDTH - textWidth) / 2;

        float textY = this.topPos + 49;

        this.drawScaledText(graphics, label, textX, textY, scale, 0xFFE4E8EC);
    }

    private void drawFuelLabel(@NonNull GuiGraphics graphics) {
        Component label = Component.translatable("gui.astralspace.coal_generator.fuel");

        float scale = 0.75f;

        float textWidth = this.font.width(label) * scale;
        float textX = this.leftPos + 8 + (46 - textWidth) / 2;
        float textY = this.topPos + 25;

        this.drawScaledText(graphics, label, textX, textY, scale, 0xFFE4E8EC);
    }

    private void drawEnergyLabel(@NonNull GuiGraphics graphics) {
        Component label = Component.translatable("gui.astralspace.coal_generator.energy");

        float scale = 0.75f;

        float textX = this.leftPos + 65;
        float textY = this.topPos + 25;

        this.drawScaledText(graphics, label, textX, textY, scale, 0xFFE4E8EC);
    }

    private void drawGeneratorStatus(@NonNull GuiGraphics graphics) {
        CoalGeneratorGuiStatus status = this.getGeneratorStatus();
        Component label = status.getLabel();
        int color = status.getColor();

        float scale = 0.6f;

        float textWidth = this.font.width(label) * scale;
        float totalWidth = STATUS_ICON_SIZE + STATUS_ICON_GAP + textWidth;

        float startX = this.leftPos + 60 + (108 - totalWidth) / 2;
        float textY = this.topPos + 61;

        int iconX = (int) startX;
        int iconY = this.topPos + 59;

        graphics.blit(
            RenderPipelines.GUI_TEXTURED,
            STATUS_ICONS,
            iconX,
            iconY,
            status.getIconU(),
            status.getIconV(),
            8,
            8,
            8,
            8,
            40,
            8
        );

        float textX = startX + STATUS_ICON_SIZE + STATUS_ICON_GAP;

        this.drawScaledText(graphics, label, textX, textY, scale, color);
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

    private int getEnergyBarWidth(int maxWidth) {
        int amount = this.menu.getEnergyStored();
        int capacity = this.menu.getEnergyCapacity();

        if (capacity <= 0) {
            return 0;
        }

        int width = amount * maxWidth / capacity;
        return Math.clamp(width, 0, maxWidth);
    }

    private int getBurnFillHeight(int maxHeight) {
        int burnTime = this.menu.getBurnTime();
        int burnDuration = this.menu.getBurnDuration();

        if (burnDuration <= 0) {
            return 0;
        }

        int height = burnTime * maxHeight / burnDuration;
        return Math.clamp(height, 0, maxHeight);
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

    private int getRightTabsX() {
        return this.leftPos + this.imageWidth;
    }

    private int getRightTabsY() {
        return this.topPos + 2;
    }

    private int getLeftTabsY() {
        return this.topPos + 2;
    }
}
