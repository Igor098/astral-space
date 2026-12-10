package ru.greatdragonx.astralspace.modules.energy.menus;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ResourceHandlerSlot;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.item.port.ItemPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.SideConfiguration;
import ru.greatdragonx.astralspace.common.machine.menu.PortConfigurableMenu;
import ru.greatdragonx.astralspace.common.machine.menu.RedstoneConfigurableMenu;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.serialization.MachinePortDataCodec;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;
import ru.greatdragonx.astralspace.modules.energy.config.CoalGeneratorEnergyOutputMapper;

import java.util.Objects;
import java.util.function.Consumer;

public class CoalGeneratorMenu extends AbstractContainerMenu implements RedstoneConfigurableMenu,
    PortConfigurableMenu
{
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public CoalGeneratorMenu(int containerId, Inventory playerInventory) {
        this(
            containerId,
            playerInventory,
            new ItemStacksResourceHandler(1),
            ContainerLevelAccess.NULL,
            new SimpleContainerData(CoalGeneratorBlockEntity.DATA_COUNT)
        );
    }

    public CoalGeneratorMenu(
        int containerId,
        Inventory playerInventory,
        ItemStacksResourceHandler fuelInventory,
        ContainerLevelAccess access,
        ContainerData data
    )
    {
        super(EnergyMenus.COAL_GENERATOR_MENU.get(), containerId);

        this.access = access;
        this.addSlot(new ResourceHandlerSlot(
            fuelInventory,
            fuelInventory::set,
            CoalGeneratorBlockEntity.FUEL_SLOT,
            23,
            36
        ));
        this.addStandardInventorySlots(playerInventory, 8, 84);

        AbstractContainerMenu.checkContainerDataCount(data, CoalGeneratorBlockEntity.DATA_COUNT);

        this.addDataSlots(data);
        this.data = data;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Поддерживает изменение режимов энергетических
     * и предметных портов угольного генератора.</p>
     */
    @Override
    public void setPortMode(
        @NonNull ServerPlayer player,
        @NonNull MachineSide side,
        @NonNull VisualPortType portType,
        @NonNull String modeId
    )
    {
        Objects.requireNonNull(player, "player cannot be null");
        Objects.requireNonNull(side, "side cannot be null");
        Objects.requireNonNull(portType, "portType cannot be null");
        Objects.requireNonNull(modeId, "modeId cannot be null");

        if (!this.stillValid(player)) {
            return;
        }

        switch (portType) {
            case ENERGY -> this.setEnergyPortMode(side, modeId);
            case ITEM -> this.setItemPortMode(side, modeId);
            case FLUID, GAS -> {
            }
        }
    }

    @Override
    public void setRedstoneControlMode(
        @NonNull ServerPlayer player,
        @NonNull RedstoneControlMode mode
    )
    {
        Objects.requireNonNull(player, "player cannot be null");
        Objects.requireNonNull(mode, "mode cannot be null");

        if (!this.stillValid(player)) {
            return;
        }
        this.withGenerator(entity -> entity.changeRedstoneControlMode(mode));
    }

    public int getEnergyStored() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_ENERGY);
    }

    public int getBurnTime() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_BURN_TIME);
    }

    public int getBurnDuration() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_BURN_DURATION);
    }

    public CoalGeneratorFrontState getFrontState() {
        int value = this.data.get(CoalGeneratorBlockEntity.DATA_FRONT_STATE);

        return switch (value) {
            case 1 -> CoalGeneratorFrontState.RUNNING_NORMAL;
            case 2 -> CoalGeneratorFrontState.RUNNING_LOW_FUEL;
            default -> CoalGeneratorFrontState.OFF;
        };
    }

    public int getEnergyCapacity() {
        return CoalGeneratorBlockEntity.ENERGY_CAPACITY;
    }

    public int getCurrentProductionRate() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_PRODUCTION);
    }

    public int getCurrentTransferRate() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_TRANSFER);
    }

    /**
     * Возвращает синхронизированный режим энергетического
     * порта указанной логической стороны генератора.
     *
     * @param side логическая сторона генератора
     * @return текущий режим или {@code null}
     * при отсутствии порта
     * @throws NullPointerException если side равен null
     */
    public @Nullable EnergyPortMode getEnergyPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        int offset = MachinePortDataCodec.encodeSide(side);
        int index = CoalGeneratorBlockEntity.DATA_ENERGY_PORT_START + offset;
        int code = this.data.get(index);

        return MachinePortDataCodec.decodeEnergy(code);
    }

    /**
     * Возвращает синхронизированный режим предметного
     * порта указанной логической стороны генератора.
     *
     * @param side логическая сторона генератора
     * @return текущий режим или {@code null}
     * при отсутствии порта
     * @throws NullPointerException если side равен null
     */
    public @Nullable ItemPortMode getItemPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        int offset = MachinePortDataCodec.encodeSide(side);
        int index = CoalGeneratorBlockEntity.DATA_ITEM_PORT_START + offset;
        int code = this.data.get(index);

        return MachinePortDataCodec.decodeItem(code);
    }

    public int getEnergyOutputMask() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_OUTPUT_MASK);
    }

    public boolean isRedstoneBlocked() {
        int blocked = this.data.get(CoalGeneratorBlockEntity.DATA_REDSTONE_BLOCKED);
        return blocked == 1;
    }

    public boolean hasRedstoneSignal() {
        return this.data.get(CoalGeneratorBlockEntity.DATA_REDSTONE_SIGNAL) == 1;
    }

    public RedstoneControlMode getRedstoneControlMode() {
        int mode = this.data.get(CoalGeneratorBlockEntity.DATA_REDSTONE_MODE);
        RedstoneControlMode[] modeValues = RedstoneControlMode.values();
        if (mode >= 0 && mode < modeValues.length) {
            return modeValues[mode];
        }

        return RedstoneControlMode.IGNORE;
    }

    public SideConfiguration getEnergySideConfiguration() {
        int mask = this.getEnergyOutputMask();

        return CoalGeneratorEnergyOutputMapper.fromMask(mask);
    }

    /**
     * Выполняет действие над актуальной блок-сущностью
     * угольного генератора, связанного с меню.
     *
     * <p>Если соответствующая блок-сущность отсутствует,
     * действие не выполняется.</p>
     *
     * @param action выполняемое действие
     * @throws NullPointerException если action равен null
     */
    public void withGenerator(@NonNull Consumer<CoalGeneratorBlockEntity> action) {
        Objects.requireNonNull(action, "action cannot be null");

        this.access.execute((level, pos) -> {
            if (level.getBlockEntity(pos) instanceof CoalGeneratorBlockEntity entity) {
                action.accept(entity);
            }
        });
    }

    @Override
    public boolean stillValid(@NonNull Player player) {
        return AbstractContainerMenu.stillValid(
            this.access,
            player,
            EnergyBlocks.COAL_GENERATOR.get()
        );
    }

    @Override
    public @NonNull ItemStack quickMoveStack(@NonNull Player player, int index) {
        Slot slot = this.slots.get(index);

        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        ItemStack originalStack = stack.copy();

        boolean hasMoved;
        if (index == CoalGeneratorBlockEntity.FUEL_SLOT) {
            hasMoved = this.moveItemStackTo(stack, 1, 37, true);
        } else {
            hasMoved = this.moveItemStackTo(stack, 0, 1, false);
        }
        if (!hasMoved) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        slot.onTake(player, stack);

        return originalStack;
    }

    private void setEnergyPortMode(@NonNull MachineSide side, @NonNull String modeId) {
        EnergyPortMode mode = switch (modeId) {
            case "disabled" -> EnergyPortMode.DISABLED;
            case "output" -> EnergyPortMode.OUTPUT;
            default -> null;
        };

        if (mode == null) {
            return;
        }

        this.withGenerator(entity -> entity.changeEnergyPortMode(side, mode));
    }

    private void setItemPortMode(@NonNull MachineSide side, @NonNull String modeId) {
        ItemPortMode mode = switch (modeId) {
            case "disabled" -> ItemPortMode.DISABLED;
            case "input" -> ItemPortMode.INPUT;
            case "service" -> ItemPortMode.SERVICE;
            default -> null;
        };

        if (mode == null) {
            return;
        }

        this.withGenerator(entity -> entity.changeItemPortMode(side, mode));
    }
}
