package ru.greatdragonx.astralspace.modules.energy.menus;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.fluid.port.FluidPortMode;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.menu.PortConfigurableMenu;
import ru.greatdragonx.astralspace.common.machine.menu.RedstoneConfigurableMenu;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.serialization.MachinePortDataCodec;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlocks;
import ru.greatdragonx.astralspace.modules.energy.blockentities.LavaGeneratorBlockEntity;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.LavaGeneratorFrontState;

import java.util.Objects;
import java.util.function.Consumer;

public class LavaGeneratorMenu extends AbstractContainerMenu implements RedstoneConfigurableMenu,
    PortConfigurableMenu
{
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public LavaGeneratorMenu(int containerId, Inventory playerInventory)
    {
        this(
            containerId,
            playerInventory,
            ContainerLevelAccess.NULL,
            new SimpleContainerData(LavaGeneratorBlockEntity.DATA_COUNT)
        );
    }

    public LavaGeneratorMenu(
        int containerId,
        Inventory playerInventory,
        ContainerLevelAccess access,
        ContainerData data
    )
    {
        super(EnergyMenus.LAVA_GENERATOR_MENU.get(), containerId);

        this.access = access;

        this.addInventoryExtendedSlots(playerInventory, 9, 107);

        this.addInventoryHotbarSlots(playerInventory, 9, 169);

        AbstractContainerMenu.checkContainerDataCount(data, LavaGeneratorBlockEntity.DATA_COUNT);

        this.addDataSlots(data);
        this.data = data;
    }

    @Override
    public boolean stillValid(@NonNull Player player) {
        return AbstractContainerMenu.stillValid(
            this.access,
            player,
            EnergyBlocks.LAVA_GENERATOR.get()
        );
    }

    @Override
    public @NonNull ItemStack quickMoveStack(@NonNull Player player, int index)
    {
        return ItemStack.EMPTY;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Поддерживает изменение режимов энергетических
     * и жидкостных портов лавового генератора.</p>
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
            case FLUID -> this.setFluidPortMode(side, modeId);
            case ITEM, GAS -> {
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
        this.withGenerator(entity -> entity.setRedstoneControlMode(mode));
    }

    public int getLavaStored() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_LAVA_STORED);
    }

    public long getEnergyStored() {
        long low = this.data.get(LavaGeneratorBlockEntity.DATA_ENERGY_LOW) & 0xFFFFL;
        long high = this.data.get(LavaGeneratorBlockEntity.DATA_ENERGY_HIGH) & 0xFFFFL;

        return (high << 16) | low;
    }

    public long getEnergyCapacity() {
        return LavaGeneratorBlockEntity.ENERGY_CAPACITY;
    }

    public int getBurnTime() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_BURN_TIME);
    }

    public int getBurnDuration() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_BURN_DURATION);
    }

    public int getCurrentProductionRate() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_PRODUCTION);
    }

    public int getCurrentTransferRate() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_TRANSFER);
    }

    public LavaGeneratorFrontState getFrontState() {
        int value = this.data.get(LavaGeneratorBlockEntity.DATA_FRONT_STATE);

        LavaGeneratorFrontState[] states = LavaGeneratorFrontState.values();

        if (value < 0 || value >= states.length) {
            return LavaGeneratorFrontState.OFF;
        }

        return states[value];
    }

    public @Nullable EnergyPortMode getEnergyPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        int offset = MachinePortDataCodec.encodeSide(side);
        int index = LavaGeneratorBlockEntity.DATA_ENERGY_PORT_START + offset;
        int code = this.data.get(index);

        return MachinePortDataCodec.decodeEnergy(code);
    }

    public @Nullable FluidPortMode getFluidPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        int offset = MachinePortDataCodec.encodeSide(side);
        int index = LavaGeneratorBlockEntity.DATA_FLUID_PORT_START + offset;
        int code = this.data.get(index);

        return MachinePortDataCodec.decodeFluid(code);
    }

    public boolean hasRedstoneSignal() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_REDSTONE_SIGNAL) == 1;
    }

    public boolean isRedstoneBlocked() {
        return this.data.get(LavaGeneratorBlockEntity.DATA_REDSTONE_BLOCKED) == 1;
    }

    public RedstoneControlMode getRedstoneControlMode() {
        int value = this.data.get(LavaGeneratorBlockEntity.DATA_REDSTONE_MODE);

        RedstoneControlMode[] modes = RedstoneControlMode.values();

        if (value < 0 || value >= modes.length) {
            return RedstoneControlMode.IGNORE;
        }

        return modes[value];
    }

    /**
     * Выполняет действие над актуальной блок-сущностью
     * лавового генератора, связанного с меню.
     *
     * <p>Если соответствующая блок-сущность отсутствует,
     * действие не выполняется.</p>
     *
     * @param action выполняемое действие
     * @throws NullPointerException если action равен null
     */
    private void withGenerator(Consumer<LavaGeneratorBlockEntity> action) {
        Objects.requireNonNull(action, "action cannot be null");

        this.access.execute((level, pos) -> {
            if (level.getBlockEntity(pos) instanceof LavaGeneratorBlockEntity entity) {
                action.accept(entity);
            }
        });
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

    private void setFluidPortMode(@NonNull MachineSide side, @NonNull String modeId) {
        FluidPortMode mode = switch (modeId) {
            case "disabled" -> FluidPortMode.DISABLED;
            case "input" -> FluidPortMode.INPUT;
            case "service" -> FluidPortMode.SERVICE;
            default -> null;
        };

        if (mode == null) {
            return;
        }

        this.withGenerator(entity -> entity.changeFluidPortMode(side, mode));
    }
}
