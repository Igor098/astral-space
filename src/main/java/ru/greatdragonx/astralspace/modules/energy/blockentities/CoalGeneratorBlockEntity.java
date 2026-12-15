package ru.greatdragonx.astralspace.modules.energy.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.blockentities.AbstractGeneratorBlockEntity;
import ru.greatdragonx.astralspace.common.energy.generation.FuelCycleComponent;
import ru.greatdragonx.astralspace.common.energy.generation.FuelCycleGenerationProcess;
import ru.greatdragonx.astralspace.common.energy.generation.GeneratorConfiguration;
import ru.greatdragonx.astralspace.common.energy.generation.GeneratorEnergySpec;
import ru.greatdragonx.astralspace.common.energy.port.*;
import ru.greatdragonx.astralspace.common.item.port.*;
import ru.greatdragonx.astralspace.common.item.runtime.ItemRuntimeParticipant;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.serialization.MachinePortDataCodec;
import ru.greatdragonx.astralspace.common.machine.visual.*;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlockEntities;
import ru.greatdragonx.astralspace.modules.energy.blocks.state.CoalGeneratorFrontState;
import ru.greatdragonx.astralspace.modules.energy.menus.CoalGeneratorMenu;

import java.util.*;

/**
 * Блок-сущность угольного генератора Mk I.
 *
 * <p>Представляет одноблочный генератор,
 * преобразующий энергию твёрдого топлива
 * в электрическую энергию.</p>
 *
 * <p>Специализация генератора определяет:</p>
 *
 * <ul>
 *     <li>энергетические характеристики;</li>
 *     <li>конфигурацию и топологию ресурсных портов;</li>
 *     <li>предметное хранилище топлива;</li>
 *     <li>правила пригодности и потребления топлива;</li>
 *     <li>состояние лицевой панели;</li>
 *     <li>данные меню и визуального представления.</li>
 * </ul>
 *
 * <p>Управление жизненным циклом механизма,
 * энергетической подсистемой, редстоун-контролем
 * и выполнением производственного процесса
 * делегируется родительской инфраструктуре.</p>
 *
 * <p>Предметная подсистема управляется
 * {@link ItemRuntimeParticipant}, зарегистрированным
 * в общем runtime механизма.</p>
 *
 * <p>Потребление топлива выполняется транзакционно
 * в рамках {@link FuelCycleGenerationProcess}.
 * Состояние оплаченного топливного цикла
 * хранится в {@link FuelCycleComponent}.</p>
 *
 * <p>Энергетические и предметные порты
 * конфигурируются независимо друг от друга.
 * На лицевой стороне генератора ресурсные
 * порты отсутствуют.</p>
 *
 * <p>Визуальное представление формируется
 * на основании состояния лицевой панели
 * и настроенных активных ресурсных портов
 * независимо от готовности runtime.</p>
 *
 * @see AbstractGeneratorBlockEntity
 * @see ItemRuntimeParticipant
 * @see FuelCycleGenerationProcess
 * @see CoalGeneratorMenu
 */
public class CoalGeneratorBlockEntity extends AbstractGeneratorBlockEntity implements MenuProvider {
    public static final int FUEL_SLOT = 0;

    public static final int ENERGY_CAPACITY = 40_000;
    public static final int MAX_EXTRACT = 80;
    public static final int ENERGY_GENERATION_PER_TICK = 40;

    public static final int DATA_ENERGY = 0;
    public static final int DATA_BURN_TIME = 1;
    public static final int DATA_BURN_DURATION = 2;
    public static final int DATA_FRONT_STATE = 3;
    public static final int DATA_PRODUCTION = 4;
    public static final int DATA_TRANSFER = 5;
    public static final int DATA_ENERGY_PORT_START = 6;
    public static final int DATA_ITEM_PORT_START = 12;
    public static final int DATA_REDSTONE_MODE = 18;
    public static final int DATA_REDSTONE_BLOCKED = 19;
    public static final int DATA_REDSTONE_SIGNAL = 20;
    public static final int DATA_COUNT = 21;

    private static final VisualSlotId FRONT_SLOT_ID = new VisualSlotId("front");
    private static final VisualVariantId FRONT_OFF_VARIANT_ID = new VisualVariantId("off");
    private static final VisualVariantId FRONT_RUNNING_NORMAL_VARIANT_ID = new VisualVariantId(
        "running");
    private static final VisualVariantId FRONT_RUNNING_LOW_FUEL_VARIANT_ID = new VisualVariantId(
        "low_fuel");

    private static final long LOW_FUEL_THRESHOLD = 8_000L;
    private static final String FRONT_STATE_KEY = "front_state";

    private static final Map<MachineSide, EnergyPortId> ENERGY_PORT_IDS = Map.of(
        MachineSide.BACK,
        new EnergyPortId("coal_generator.back"),
        MachineSide.LEFT,
        new EnergyPortId("coal_generator.left"),
        MachineSide.RIGHT,
        new EnergyPortId("coal_generator.right"),
        MachineSide.TOP,
        new EnergyPortId("coal_generator.top"),
        MachineSide.BOTTOM,
        new EnergyPortId("coal_generator.bottom")
    );

    private static final GeneratorEnergySpec ENERGY_SPEC = new GeneratorEnergySpec(
        ENERGY_CAPACITY,
        MAX_EXTRACT,
        ENERGY_GENERATION_PER_TICK
    );

    private static final Set<EnergyPortMode> ALLOWED_ENERGY_PORT_MODES =
        Set.of(EnergyPortMode.OUTPUT, EnergyPortMode.DISABLED);
    private static final EnergyPortRules ENERGY_PORT_RULES = new EnergyPortRules(
        EnergyPortRules.ConfigurationType.CONFIGURABLE, List.of(
        new EnergyPortRule(
            ENERGY_PORT_IDS.get(MachineSide.BACK),
            EnergyPortMode.OUTPUT,
            ALLOWED_ENERGY_PORT_MODES
        ), new EnergyPortRule(
            ENERGY_PORT_IDS.get(MachineSide.LEFT),
            EnergyPortMode.DISABLED,
            ALLOWED_ENERGY_PORT_MODES
        ), new EnergyPortRule(
            ENERGY_PORT_IDS.get(MachineSide.RIGHT),
            EnergyPortMode.DISABLED,
            ALLOWED_ENERGY_PORT_MODES
        ), new EnergyPortRule(
            ENERGY_PORT_IDS.get(MachineSide.TOP),
            EnergyPortMode.DISABLED,
            ALLOWED_ENERGY_PORT_MODES
        ), new EnergyPortRule(
            ENERGY_PORT_IDS.get(MachineSide.BOTTOM),
            EnergyPortMode.DISABLED,
            ALLOWED_ENERGY_PORT_MODES
        )
    )
    );
    private static final EnergyPortTopology ENERGY_PORT_TOPOLOGY = new EnergyPortTopology(List.of(
        new EnergyPortPoint(ENERGY_PORT_IDS.get(MachineSide.BACK), BlockPos.ZERO, Direction.SOUTH),
        new EnergyPortPoint(ENERGY_PORT_IDS.get(MachineSide.LEFT), BlockPos.ZERO, Direction.EAST),
        new EnergyPortPoint(ENERGY_PORT_IDS.get(MachineSide.RIGHT), BlockPos.ZERO, Direction.WEST),
        new EnergyPortPoint(ENERGY_PORT_IDS.get(MachineSide.TOP), BlockPos.ZERO, Direction.UP),
        new EnergyPortPoint(ENERGY_PORT_IDS.get(MachineSide.BOTTOM), BlockPos.ZERO, Direction.DOWN)
    ));

    private static final GeneratorConfiguration GENERATOR_CONFIGURATION =
        new GeneratorConfiguration(ENERGY_SPEC, ENERGY_PORT_RULES, ENERGY_PORT_TOPOLOGY);

    private static final ItemSlotId FUEL_SLOT_ID = new ItemSlotId("fuel");
    private static final int FUEL_SLOT_CAPACITY = 64;

    private static final Map<MachineSide, ItemPortId> ITEM_PORT_IDS = Map.of(
        MachineSide.BACK,
        new ItemPortId("coal_generator.back"),
        MachineSide.LEFT,
        new ItemPortId("coal_generator.left"),
        MachineSide.RIGHT,
        new ItemPortId("coal_generator.right"),
        MachineSide.TOP,
        new ItemPortId("coal_generator.top"),
        MachineSide.BOTTOM,
        new ItemPortId("coal_generator.bottom")
    );

    private static final Set<ItemPortMode> ALLOWED_ITEM_PORT_MODES = Set.of(
        ItemPortMode.INPUT,
        ItemPortMode.SERVICE,
        ItemPortMode.DISABLED
    );
    private static final ItemPortRules ITEM_PORT_RULES = new ItemPortRules(
        ItemPortRules.ConfigurationType.CONFIGURABLE, List.of(
        new ItemPortRule(
            ITEM_PORT_IDS.get(MachineSide.BACK),
            ItemPortMode.DISABLED,
            ALLOWED_ITEM_PORT_MODES
        ),
        new ItemPortRule(
            ITEM_PORT_IDS.get(MachineSide.LEFT),
            ItemPortMode.DISABLED,
            ALLOWED_ITEM_PORT_MODES
        ),
        new ItemPortRule(
            ITEM_PORT_IDS.get(MachineSide.RIGHT),
            ItemPortMode.DISABLED,
            ALLOWED_ITEM_PORT_MODES
        ),
        new ItemPortRule(
            ITEM_PORT_IDS.get(MachineSide.TOP),
            ItemPortMode.INPUT,
            ALLOWED_ITEM_PORT_MODES
        ),
        new ItemPortRule(
            ITEM_PORT_IDS.get(MachineSide.BOTTOM),
            ItemPortMode.DISABLED,
            ALLOWED_ITEM_PORT_MODES
        )
    )
    );

    private static final ItemPortTopology ITEM_PORT_TOPOLOGY = new ItemPortTopology(List.of(
        new ItemPortPoint(ITEM_PORT_IDS.get(MachineSide.BACK), BlockPos.ZERO, Direction.SOUTH),
        new ItemPortPoint(ITEM_PORT_IDS.get(MachineSide.LEFT), BlockPos.ZERO, Direction.EAST),
        new ItemPortPoint(ITEM_PORT_IDS.get(MachineSide.RIGHT), BlockPos.ZERO, Direction.WEST),
        new ItemPortPoint(ITEM_PORT_IDS.get(MachineSide.TOP), BlockPos.ZERO, Direction.UP),
        new ItemPortPoint(ITEM_PORT_IDS.get(MachineSide.BOTTOM), BlockPos.ZERO, Direction.DOWN)
    ));

    private static final ItemPortRoute FUEL_PORT_ROUTE = new ItemPortRoute(
        List.of(FUEL_SLOT_ID),
        List.of(),
        List.of(FUEL_SLOT_ID)
    );
    private static final Map<ItemPortId, ItemPortRoute> ITEM_PORT_ROUTES = Map.of(
        ITEM_PORT_IDS.get(MachineSide.BACK),
        FUEL_PORT_ROUTE,
        ITEM_PORT_IDS.get(MachineSide.LEFT),
        FUEL_PORT_ROUTE,
        ITEM_PORT_IDS.get(MachineSide.RIGHT),
        FUEL_PORT_ROUTE,
        ITEM_PORT_IDS.get(MachineSide.TOP),
        FUEL_PORT_ROUTE,
        ITEM_PORT_IDS.get(MachineSide.BOTTOM),
        FUEL_PORT_ROUTE
    );

    private final ItemRuntimeParticipant itemParticipant;
    private final FuelCycleComponent fuelCycle;
    private CoalGeneratorFrontState frontState = CoalGeneratorFrontState.OFF;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            if (index >= DATA_ENERGY_PORT_START && index < DATA_ITEM_PORT_START) {
                int offset = index - DATA_ENERGY_PORT_START;
                MachineSide side = MachinePortDataCodec.decodeSide(offset);

                return getEnergyPortData(side);
            }

            if (index >= DATA_ITEM_PORT_START && index < DATA_REDSTONE_MODE) {
                int offset = index - DATA_ITEM_PORT_START;
                MachineSide side = MachinePortDataCodec.decodeSide(offset);

                return getItemPortData(side);
            }

            return switch (index) {
                case DATA_ENERGY -> (int) getStoredEnergy();
                case DATA_BURN_TIME -> getBurnTime();
                case DATA_BURN_DURATION -> getBurnDuration();
                case DATA_FRONT_STATE -> getFrontState().ordinal();
                case DATA_PRODUCTION -> getCurrentProductionRate();
                case DATA_TRANSFER -> getCurrentTransferRate();
                case DATA_REDSTONE_MODE -> getRedstoneControlMode().ordinal();
                case DATA_REDSTONE_BLOCKED -> isRedstoneBlockingOperation() ? 1 : 0;
                case DATA_REDSTONE_SIGNAL -> hasRedstoneSignal() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value)
        {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    public CoalGeneratorBlockEntity(@NonNull BlockPos pos, @NonNull BlockState blockState)
    {
        super(
            EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
            pos,
            blockState,
            GENERATOR_CONFIGURATION
        );

        this.itemParticipant = new ItemRuntimeParticipant(
            this.getRuntimeContext(),
            List.of(new ItemSlotDefinition(
                FUEL_SLOT_ID,
                ItemSlotRole.INPUT,
                FUEL_SLOT_CAPACITY,
                resource -> this.getFuelBurnTime(resource) > 0
            )),
            ITEM_PORT_RULES,
            ITEM_PORT_TOPOLOGY,
            ITEM_PORT_ROUTES,
            this::isStructureReady,
            this::isItemPortPhysicallyAvailable,
            this::isItemEndpointPresent,
            this::onItemPortConfigurationChanged
        );

        this.registerRuntimeParticipant(this.itemParticipant);

        this.fuelCycle = new FuelCycleComponent(this::setChanged);

        this.bindGenerationProcess(new FuelCycleGenerationProcess(
            this.fuelCycle,
            this::tryConsumeFuel
        ));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Предоставляет клиентской модели
     * неизменяемые снимки выбранных визуальных
     * вариантов и отображаемых ресурсных портов
     * генератора.</p>
     */
    @Override
    public @NonNull ModelData getModelData() {
        return ModelData.builder().with(
            MachineModelProperties.VISUAL_VARIANTS,
            this.createVisualVariantsSnapshot()
        ).with(MachineModelProperties.VISUAL_PORTS, this.createVisualPortsSnapshot()).build();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Использует сохраняемые данные генератора
     * для синхронизации его состояния с клиентом.</p>
     */
    @Override
    public @NonNull CompoundTag getUpdateTag(
        HolderLookup.@NonNull Provider registries
    )
    {
        return this.saveWithoutMetadata(registries);
    }

    @Override
    public @NonNull Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * {@inheritDoc}
     *
     * <p>После восстановления полученного состояния
     * запрашивает обновление данных модели генератора.</p>
     */
    @Override
    public void handleUpdateTag(@NonNull ValueInput input) {
        super.handleUpdateTag(input);
        this.requestModelDataUpdate();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Сравнивает визуальное состояние генератора
     * до и после применения полученных данных.</p>
     *
     * <p>Запрашивает обновление данных модели
     * и уведомляет клиентский мир только при изменении
     * состояния лицевой панели или состава
     * активных визуальных портов.</p>
     */
    @Override
    public void onDataPacket(@NonNull Connection connection, @NonNull ValueInput input) {
        CoalGeneratorFrontState previousState = this.getFrontState();
        Set<VisualPort> previousPortsState = Set.copyOf(this.createVisualPortsSnapshot());
        super.onDataPacket(connection, input);

        CoalGeneratorFrontState currentState = this.getFrontState();
        Set<VisualPort> currentPortsState = Set.copyOf(this.createVisualPortsSnapshot());

        boolean hasChanged =
            !previousPortsState.equals(currentPortsState) || previousState != currentState;

        if (hasChanged) {
            this.requestModelDataUpdate();

            Level level = this.getLevel();
            if (level != null && level.isClientSide()) {
                BlockState state = this.getBlockState();
                level.sendBlockUpdated(this.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public @NonNull Component getDisplayName() {
        return Component.translatable("block.astralspace.coal_generator");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(
        int containerId,
        @NonNull Inventory playerInventory,
        @NonNull Player player
    )
    {
        if (this.level == null) {
            return null;
        }

        return new CoalGeneratorMenu(
            containerId,
            playerInventory,
            this.itemParticipant.getStorage(),
            ContainerLevelAccess.create(this.level, this.worldPosition),
            this.data
        );
    }

    /**
     * Выбрасывает содержимое топливного слота
     * при удалении блока генератора.
     *
     * <p>Операция выполняется на серверной стороне
     * независимо от конфигурации предметных портов.</p>
     *
     * <p>Уже оплаченное топливо производственного
     * цикла не восстанавливается.</p>
     */
    @Override
    public void preRemoveSideEffects(@NonNull BlockPos pos, @NonNull BlockState state)
    {
        super.preRemoveSideEffects(pos, state);

        if (!this.hasServerContext()) {
            return;
        }

        MachineItemStorage storage = this.itemParticipant.getStorage();
        ItemStack stack = ItemUtil.getStack(storage, FUEL_SLOT);
        if (stack.isEmpty()) {
            return;
        }

        storage.set(FUEL_SLOT, ItemResource.EMPTY, 0);

        Containers.dropItemStack(
            this.requireServerLevel(),
            pos.getX(),
            pos.getY(),
            pos.getZ(),
            stack
        );
    }

    public @NonNull CoalGeneratorFrontState getFrontState() {
        return this.frontState;
    }

    /**
     * Возвращает текущий режим энергетического порта
     * указанной логической стороны генератора.
     *
     * @param side логическая сторона генератора
     * @return текущий режим или null при отсутствии порта
     * @throws NullPointerException если side равен null
     */
    public @Nullable EnergyPortMode getEnergyPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        EnergyPortId portId = ENERGY_PORT_IDS.get(side);
        if (portId == null) {
            return null;
        }

        return this.getEnergyPortMode(portId);
    }

    /**
     * Возвращает текущий режим предметного порта
     * указанной логической стороны генератора.
     *
     * @param side логическая сторона генератора
     * @return текущий режим или null при отсутствии порта
     * @throws NullPointerException если side равен null
     */
    public @Nullable ItemPortMode getItemPortMode(
        @NonNull MachineSide side
    )
    {
        Objects.requireNonNull(side, "side cannot be null");

        ItemPortId portId = ITEM_PORT_IDS.get(side);
        if (portId == null) {
            return null;
        }

        return this.itemParticipant.getPortMode(portId);
    }

    /**
     * Возвращает внешний предметный обработчик
     * указанной стороны блока генератора.
     *
     * @param side внешняя сторона подключения
     *             или {@code null}
     * @return физический предметный обработчик
     * или {@code null}, если capability
     * не предоставляется
     */
    public @Nullable ResourceHandler<ItemResource> getItemHandlerForSide(
        @Nullable Direction side
    )
    {
        return this.itemParticipant.getHandlerForSide(side);
    }

    /**
     * Изменяет режим энергетического порта
     * указанной логической стороны генератора.
     *
     * @param side    логическая сторона генератора
     * @param newMode новый режим порта
     * @return true при фактическом изменении режима;
     * false при отсутствии порта, отказе
     * или отсутствии изменений
     * @throws NullPointerException если любой
     *                              из аргументов равен null
     */
    public boolean changeEnergyPortMode(@NonNull MachineSide side, @NonNull EnergyPortMode newMode)
    {
        Objects.requireNonNull(side, "side cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        EnergyPortId portId = ENERGY_PORT_IDS.get(side);
        if (portId == null) {
            return false;
        }

        return this.changeEnergyPortMode(portId, newMode);
    }

    /**
     * Изменяет режим предметного порта
     * указанной логической стороны генератора.
     *
     * @param side    логическая сторона генератора
     * @param newMode новый режим порта
     * @return true при фактическом изменении режима;
     * false при отсутствии порта, отказе
     * или отсутствии изменений
     * @throws NullPointerException если любой
     *                              из аргументов равен null
     */
    public boolean changeItemPortMode(@NonNull MachineSide side, @NonNull ItemPortMode newMode) {
        Objects.requireNonNull(side, "side cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        ItemPortId portId = ITEM_PORT_IDS.get(side);
        if (portId == null) {
            return false;
        }

        return this.itemParticipant.changePortMode(portId, newMode);
    }

    public int getBurnTime() {
        return this.fuelCycle.getRemainingTicks();
    }

    public int getBurnDuration() {
        return this.fuelCycle.getTotalTicks();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Обновляет состояние лицевой панели и уведомляет
     * клиентов только при его фактическом изменении.</p>
     */
    @Override
    protected void onProductionStateUpdated(boolean producing) {
        CoalGeneratorFrontState actualState = this.determineFrontState(producing);
        if (actualState == this.frontState) {
            return;
        }

        this.frontState = actualState;
        this.setChanged();

        this.notifyVisualStateChanged();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Инициирует обновление визуального представления
     * энергетических портов генератора.</p>
     */
    @Override
    protected void onEnergyPortConfigurationChanged(
        @NonNull EnergyPortId portId
    )
    {
        this.notifyVisualStateChanged();
        this.notifyPortConfigurationChanged();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Дополнительно сохраняет состояние предметной
     * подсистемы и лицевой панели генератора.</p>
     */
    @Override
    protected void saveAdditional(@NonNull ValueOutput output) {
        super.saveAdditional(output);

        this.itemParticipant.save(output);
        output.putString(FRONT_STATE_KEY, this.frontState.name());
    }

    /**
     * {@inheritDoc}
     *
     * <p>Дополнительно восстанавливает состояние предметной
     * подсистемы и лицевой панели генератора.</p>
     *
     * <p>При отсутствии корректного состояния лицевой
     * панели устанавливает {@link CoalGeneratorFrontState#OFF}.
     * Не инициирует клиентские обновления.</p>
     */
    @Override
    protected void loadAdditional(@NonNull ValueInput input) {
        super.loadAdditional(input);

        this.itemParticipant.load(input);
        String savedState = input.getStringOr(FRONT_STATE_KEY, CoalGeneratorFrontState.OFF.name());

        try {
            this.frontState = CoalGeneratorFrontState.valueOf(savedState);
        } catch (IllegalArgumentException e) {
            this.frontState = CoalGeneratorFrontState.OFF;
        }
    }

    private boolean isItemPortPhysicallyAvailable(
        @NonNull ItemPortPoint point
    )
    {
        Objects.requireNonNull(point, "point cannot be null");
        return point.localOffset().equals(BlockPos.ZERO);
    }

    private boolean isItemEndpointPresent(
        @NonNull ItemPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");

        return this.getBlockPos().equals(worldPoint.worldPos());
    }

    /**
     * Определяет длительность топливного цикла
     * для указанного предметного ресурса.
     *
     * <p>Не допускает использование топлива,
     * оставляющего остаточный предмет после
     * потребления.</p>
     *
     * @param resource проверяемый предметный ресурс
     * @return длительность горения в тиках
     * или 0 при непригодности топлива
     * либо отсутствии уровня
     * @throws NullPointerException если resource равен null
     */
    private int getFuelBurnTime(
        @NonNull ItemResource resource
    )
    {
        Objects.requireNonNull(resource, "resource cannot be null");
        if (resource.isEmpty()) {
            return 0;
        }

        Level level = this.getLevel();
        if (level == null) {
            return 0;
        }

        ItemStack stack = resource.toStack();
        if (!stack.getCraftingRemainder().isEmpty()) {
            return 0;
        }

        return Math.max(0, stack.getBurnTime(null, level.fuelValues()));
    }

    /**
     * Транзакционно списывает одну единицу пригодного топлива
     * из внутреннего топливного слота генератора.
     *
     * <p>Не создаёт и не завершает транзакцию,
     * не запускает топливный цикл.</p>
     *
     * @param transaction контекст транзакции
     * @return длительность оплачиваемого топливного цикла
     * или пустой результат при отказе
     * @throws NullPointerException если transaction равен null
     */
    private OptionalInt tryConsumeFuel(
        @NonNull TransactionContext transaction
    )
    {
        Objects.requireNonNull(transaction, "transaction cannot be null");
        if (!this.hasServerContext()) {
            return OptionalInt.empty();
        }

        MachineItemStorage storage = this.itemParticipant.getStorage();
        if (storage.getAmountAsInt(FUEL_SLOT) == 0) {
            return OptionalInt.empty();
        }

        ItemResource resource = storage.getResource(FUEL_SLOT);

        int duration = this.getFuelBurnTime(resource);
        if (duration <= 0) {
            return OptionalInt.empty();
        }

        int extracted = storage.extract(FUEL_SLOT, resource, 1, transaction);
        if (extracted == 1) {
            return OptionalInt.of(duration);
        }

        return OptionalInt.empty();
    }

    /**
     * Рассчитывает суммарный запас топлива в производственных
     * тиках с учётом оплаченного цикла и содержимого
     * топливного слота.
     *
     * @return суммарная длительность доступного топлива
     */
    private long calculateTotalBurnTime() {
        MachineItemStorage storage = this.itemParticipant.getStorage();

        int remainingTicks = this.fuelCycle.getRemainingTicks();
        long amount = storage.getAmountAsLong(FUEL_SLOT);

        if (amount <= 0) {
            return remainingTicks;
        }

        ItemResource resource = storage.getResource(FUEL_SLOT);
        int burnTime = this.getFuelBurnTime(resource);

        return remainingTicks + amount * burnTime;
    }

    /**
     * Возвращает закодированный режим энергетического
     * порта для синхронизации данных меню.
     *
     * @param side логическая сторона генератора
     * @return числовой код режима порта
     * @see MachinePortDataCodec#encodeEnergy(EnergyPortMode)
     */
    private int getEnergyPortData(@NonNull MachineSide side) {
        EnergyPortMode mode = this.getEnergyPortMode(side);
        return MachinePortDataCodec.encodeEnergy(mode);
    }

    /**
     * Возвращает закодированный режим предметного
     * порта для синхронизации данных меню.
     *
     * @param side логическая сторона генератора
     * @return числовой код режима порта
     * @see MachinePortDataCodec#encodeItem(ItemPortMode)
     */
    private int getItemPortData(@NonNull MachineSide side) {
        ItemPortMode mode = this.getItemPortMode(side);
        return MachinePortDataCodec.encodeItem(mode);
    }

    private @NonNull CoalGeneratorFrontState determineFrontState(
        boolean producing
    )
    {
        if (!producing) {
            return CoalGeneratorFrontState.OFF;
        }

        long totalBurnTime = this.calculateTotalBurnTime();
        if (totalBurnTime >= LOW_FUEL_THRESHOLD) {
            return CoalGeneratorFrontState.RUNNING_NORMAL;
        }

        return CoalGeneratorFrontState.RUNNING_LOW_FUEL;
    }

    /**
     * Формирует неизменяемый снимок выбранных
     * визуальных вариантов генератора.
     *
     * <p>Преобразует текущее состояние
     * фронтальной части в идентификатор варианта
     * соответствующей визуальной области.</p>
     *
     * @return снимок выбранных визуальных вариантов
     */
    private @NonNull @Unmodifiable Map<VisualSlotId, VisualVariantId> createVisualVariantsSnapshot() {
        VisualVariantId frontVariant = switch (this.getFrontState()) {
            case OFF -> FRONT_OFF_VARIANT_ID;
            case RUNNING_LOW_FUEL -> FRONT_RUNNING_LOW_FUEL_VARIANT_ID;
            case RUNNING_NORMAL -> FRONT_RUNNING_NORMAL_VARIANT_ID;
        };

        return Map.of(FRONT_SLOT_ID, frontVariant);
    }

    /**
     * Формирует неизменяемый снимок визуальных
     * ресурсных портов генератора.
     *
     * <p>Включает настроенные активные энергетические
     * и предметные порты независимо от готовности
     * ресурсного runtime.</p>
     *
     * @return неизменяемый список визуальных портов
     */
    private @NonNull @Unmodifiable List<VisualPort> createVisualPortsSnapshot() {
        List<VisualPort> visualPorts = new ArrayList<>();

        for (Map.Entry<MachineSide, EnergyPortId> entry : ENERGY_PORT_IDS.entrySet()) {
            MachineSide side = entry.getKey();
            EnergyPortId portId = entry.getValue();

            EnergyPortMode mode = this.getEnergyPortMode(side);
            if (mode == EnergyPortMode.DISABLED) {
                continue;
            }

            VisualPortId visualPortId = new VisualPortId("energy." + portId.value());

            visualPorts.add(new VisualPort(visualPortId, VisualPortType.ENERGY, side));
        }

        for (Map.Entry<MachineSide, ItemPortId> entry : ITEM_PORT_IDS.entrySet()) {
            MachineSide side = entry.getKey();
            ItemPortId portId = entry.getValue();

            ItemPortMode mode = this.getItemPortMode(side);
            if (mode == ItemPortMode.DISABLED) {
                continue;
            }

            VisualPortId visualPortId = new VisualPortId("item." + portId.value());

            visualPorts.add(new VisualPort(visualPortId, VisualPortType.ITEM, side));
        }

        return List.copyOf(visualPorts);
    }

    /**
     * Инициирует обновление визуального представления
     * после изменения режима предметного порта.
     *
     * @param portId идентификатор изменившегося порта
     */
    private void onItemPortConfigurationChanged(
        @NonNull ItemPortId portId
    )
    {
        this.notifyVisualStateChanged();
        this.notifyPortConfigurationChanged();
    }

    /**
     * Инициирует обновление визуального состояния
     * генератора на клиентской стороне.
     *
     * <p>Не изменяет сохраняемое состояние механизма.</p>
     */
    private void notifyVisualStateChanged() {
        if (this.hasServerContext()) {
            BlockState state = this.getBlockState();
            this.requireServerLevel().sendBlockUpdated(
                this.getBlockPos(),
                state,
                state,
                Block.UPDATE_CLIENTS
            );
        }
    }

    /**
     * Уведомляет клиентов и соседние блоки
     * о фактическом изменении конфигурации
     * ресурсного порта генератора.
     *
     * <p>Вызывается после согласования состояния
     * соответствующей ресурсной подсистемы.</p>
     */
    private void notifyPortConfigurationChanged() {
        if (!this.hasServerContext()) {
            return;
        }

        this.notifyVisualStateChanged();

        this.requireServerLevel().updateNeighborsAt(
            this.getBlockPos(),
            this.getBlockState().getBlock()
        );
    }
}
