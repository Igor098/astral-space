package ru.greatdragonx.astralspace.common.energy.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.component.EnergyComponent;
import ru.greatdragonx.astralspace.common.energy.port.*;
import ru.greatdragonx.astralspace.common.energy.runtime.EnergyRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.blockentities.AbstractMachineBlockEntity;

import java.util.Collections;
import java.util.Objects;
import java.util.Optional;


public abstract class AbstractEnergyMachineBlockEntity extends AbstractMachineBlockEntity {
    private final EnergyRuntimeParticipant energyParticipant;

    protected AbstractEnergyMachineBlockEntity(
        @NonNull BlockEntityType<?> type,
        @NonNull BlockPos pos,
        @NonNull BlockState blockState,
        long energyCapacity
    )
    {
        this(
            type,
            pos,
            blockState,
            energyCapacity,
            new EnergyPortRules(EnergyPortRules.ConfigurationType.FIXED, Collections.emptyList()),
            new EnergyPortTopology(Collections.emptyList())
        );
    }

    protected AbstractEnergyMachineBlockEntity(
        @NonNull BlockEntityType<?> type,
        @NonNull BlockPos pos,
        @NonNull BlockState blockState,
        long energyCapacity,
        @NonNull EnergyPortRules portRules,
        @NonNull EnergyPortTopology portTopology
    )
    {
        super(type, pos, blockState);
        this.energyParticipant = new EnergyRuntimeParticipant(
            this.getRuntimeContext(),
            energyCapacity,
            portRules,
            portTopology,
            this::isStructureReady,
            this::isEnergyPortPhysicallyAvailable,
            this::isEnergyEndpointPresent,
            this::onEnergyChanged,
            this::onEnergyPortConfigurationChanged,
            this::synchronizeEnergyTransferPorts
        );

        this.registerRuntimeParticipant(this.energyParticipant);
    }

    public final long getStoredEnergy() {
        return this.getEnergyComponent().getStoredEnergy();
    }

    public final long getEnergyCapacity() {
        return this.getEnergyComponent().getCapacity();
    }

    public final @NonNull EnergyPortMode getEnergyPortMode(@NonNull EnergyPortId portId) {
        return this.energyParticipant.getPortMode(portId);
    }

    public final @Nullable EnergyHandler getEnergyHandlerForSide(@Nullable Direction side) {
        return this.energyParticipant.getHandlerForSide(side);
    }

    public final @Nullable EnergyHandler getEnergyHandlerAt(
        @NonNull BlockPos worldPos,
        @Nullable Direction side
    )
    {
        return this.energyParticipant.getHandlerAt(worldPos, side);
    }

    public final boolean changeEnergyPortMode(
        @NonNull EnergyPortId portId,
        @NonNull EnergyPortMode newMode
    )
    {
        return this.energyParticipant.changePortMode(portId, newMode);
    }

    protected final @NonNull EnergyComponent getEnergyComponent() {
        return this.energyParticipant.getEnergyComponent();
    }

    protected final @NonNull EnergyPortPolicy getEnergyPortPolicy() {
        return this.energyParticipant.getPortPolicy();
    }

    protected final @NonNull EnergyPortRules getEnergyPortRules() {
        return this.energyParticipant.getPortRules();
    }

    protected final @NonNull EnergyPortTopology getEnergyPortTopology() {
        return this.energyParticipant.getPortTopology();
    }

    protected final boolean isEnergyRuntimeReady() {
        return this.energyParticipant.isRuntimeReady();
    }

    protected final @NonNull Optional<WorldPortPoint> resolveEnergyPort(@NonNull EnergyPortId portId) {
        return this.energyParticipant.resolvePort(portId);
    }

    protected final void bindEnergyPortOperations(@NonNull EnergyPortOperations operations) {
        this.energyParticipant.bindPortOperations(operations);
    }

    protected final void onEnergyPortAvailabilityChanged() {
        this.energyParticipant.onPortAvailabilityChanged();
    }

    protected final void onEnergyPortEndpointChanged(@NonNull EnergyPortId portId) {
        this.energyParticipant.onPortEndpointChanged(portId);
    }

    protected final long getCurrentGameTime() {
        if (!isEnergyRuntimeReady()) {
            throw new IllegalStateException("Energy runtime is not ready");
        }
        return Objects.requireNonNull(this.level, "level cannot be null").getGameTime();
    }

    @Override
    protected void validateRuntimeDependencies() {
        super.validateRuntimeDependencies();
        this.energyParticipant.validateRuntimeDependencies();
    }

    @Override
    protected void saveAdditional(
        @NonNull ValueOutput output
    )
    {
        Objects.requireNonNull(output, "output cannot be null");
        super.saveAdditional(output);

        this.energyParticipant.save(output);
    }

    @Override
    protected void loadAdditional(
        @NonNull ValueInput input
    )
    {
        Objects.requireNonNull(input, "input cannot be null");
        super.loadAdditional(input);

        this.energyParticipant.load(input);
    }

    protected boolean isStructureReady() {
        return true;
    }

    protected boolean isEnergyPortPhysicallyAvailable(@NonNull EnergyPortPoint point) {
        Objects.requireNonNull(point, "point cannot be null");
        return point.localOffset().equals(BlockPos.ZERO);
    }

    protected boolean isEnergyEndpointPresent(
        @NonNull EnergyPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
        return this.getBlockPos().equals(worldPoint.worldPos());
    }

    protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId) {}

    protected void synchronizeEnergyTransferPorts() {}

    protected void onEnergyChanged() {}
}
