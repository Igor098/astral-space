package ru.greatdragonx.astralspace.modules.energy.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.component.EnergyComponent;
import ru.greatdragonx.astralspace.common.energy.port.*;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.serialization.StrictNbtReader;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class EnergyRuntimeParticipant implements MachineRuntimeParticipant {
    private static final String ENERGY_KEY = "energy";
    private static final String STORED_ENERGY_KEY = "stored_energy";
    private static final String ENERGY_PORTS_KEY = "energy_ports";

    private final MachineRuntimeContext context;

    private final EnergyComponent energy;
    private final EnergyPortRules portRules;
    private final EnergyPortTopology portTopology;
    private final EnergyPortPolicy portPolicy;
    private final @Nullable EnergyPortConfiguration portConfiguration;

    private @Nullable Map<EnergyPortId, EnergyPortHandler> portHandlers;
    private final Map<EnergyPortId, EnergyEndpointBinding> endpointBindings = new HashMap<>();
    private Map<EnergyPortId, WorldPortPoint> exposedPorts = Collections.emptyMap();

    private boolean runtimePrepared = false;

    private final BooleanSupplier structureReady;
    private final Predicate<EnergyPortPoint> portPhysicallyAvailable;
    private final BiPredicate<EnergyPortId, WorldPortPoint> endpointPresent;

    private final Runnable onEnergyChanged;
    private final Consumer<EnergyPortId> onConfigurationChanged;
    private final Runnable synchronizeTransferPorts;

    private final class EnergyEndpointBinding {
        /**
         * Стабильный идентификатор логического
         * энергетического порта.
         */
        private final EnergyPortId portId;
        /**
         * Мировая позиция и внешняя сторона порта,
         * к которым относится данная физическая привязка.
         */
        private final WorldPortPoint worldPoint;
        /**
         * Внешний энергетический обработчик,
         * проверяющий актуальность данной привязки
         * перед делегированием энергетических операций.
         */
        private final EnergyEndpointHandler handler;

        /**
         * Создаёт физическую привязку
         * энергетического порта.
         *
         * <p>Формирует внешний обработчик, делегирующий
         * энергетические операции логическому обработчику
         * порта после проверки актуальности
         * создаваемой привязки.</p>
         *
         * <p>Создание объекта самостоятельно
         * не регистрирует привязку в карте владельца
         * и не делает её действительной.</p>
         *
         * @param portId     идентификатор логического порта
         * @param worldPoint мировая точка подключения порта
         * @param delegate   логический энергетический
         *                   обработчик порта
         * @throws NullPointerException если любой аргумент
         *                              равен {@code null}
         */
        private EnergyEndpointBinding(
            @NonNull EnergyPortId portId,
            @NonNull WorldPortPoint worldPoint,
            @NonNull EnergyPortHandler delegate
        )
        {
            this.portId = Objects.requireNonNull(portId, "portId cannot be null");
            this.worldPoint = Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
            this.handler = new EnergyEndpointHandler(
                delegate,
                () -> EnergyRuntimeParticipant.this.isEnergyEndpointValid(this)
            );
        }
    }

    public EnergyRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        long capacity,
        @NonNull EnergyPortRules portRules,
        @NonNull EnergyPortTopology portTopology,
        @NonNull BooleanSupplier structureReady,
        @NonNull Predicate<EnergyPortPoint> portPhysicallyAvailable,
        @NonNull BiPredicate<EnergyPortId, WorldPortPoint> endpointPresent,
        @NonNull Runnable onEnergyChanged,
        @NonNull Consumer<EnergyPortId> onConfigurationChanged,
        @NonNull Runnable synchronizeTransferPorts
    )
    {
        this.context = Objects.requireNonNull(context, "context cannot be null");
        this.structureReady = Objects.requireNonNull(
            structureReady,
            "structureReady cannot be null"
        );
        this.portPhysicallyAvailable = Objects.requireNonNull(
            portPhysicallyAvailable,
            "portPhysicallyAvailable cannot be null"
        );
        this.endpointPresent = Objects.requireNonNull(
            endpointPresent,
            "endpointPresent cannot be null"
        );
        this.onEnergyChanged = Objects.requireNonNull(
            onEnergyChanged,
            "onEnergyChanged cannot be null"
        );
        this.onConfigurationChanged = Objects.requireNonNull(
            onConfigurationChanged,
            "onConfigurationChanged cannot be null"
        );
        this.synchronizeTransferPorts = Objects.requireNonNull(
            synchronizeTransferPorts,
            "synchronizeTransferPorts cannot be null"
        );

        validatePortIds(portRules, portTopology);
        validateAllowedPortModes(portRules);
        this.portRules = portRules;
        this.portTopology = portTopology;

        this.energy = new EnergyComponent(capacity, this::handleEnergyChanged);

        EnergyPortPolicyFactory.Result policyConfig = EnergyPortPolicyFactory.create(
            this.portRules,
            this::isEnergyPortAvailable,
            this::handleEnergyPortConfigurationChanged
        );

        this.portPolicy = policyConfig.policy();
        this.portConfiguration = policyConfig.configuration();
        this.portHandlers = this.portRules.portIds().isEmpty() ? Map.of() : null;
    }

    @Override
    public void open(
        @NonNull Consumer<BlockPos> capabilityChanges
    )
    {
        Objects.requireNonNull(capabilityChanges, "capabilityChanges cannot be null");

        this.runtimePrepared = true;

        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet(), capabilityChanges);
    }

    @Override
    public void onFacingChanged(
        @NonNull Direction previousFacing,
        @NonNull Direction currentFacing,
        @NonNull Consumer<BlockPos> capabilityChanges
    )
    {
        Objects.requireNonNull(previousFacing, "previousFacing cannot be null");
        Objects.requireNonNull(currentFacing, "currentFacing cannot be null");
        Objects.requireNonNull(capabilityChanges, "capabilityChanges cannot be null");

        this.revokeMovedEnergyEndpointBindings();
        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet(), capabilityChanges);
    }

    @Override
    public void close(
        @NonNull Consumer<BlockPos> capabilityChanges
    )
    {
        Objects.requireNonNull(capabilityChanges, "capabilityChanges cannot be null");

        this.runtimePrepared = false;

        Throwable failure = null;

        for (EnergyPortId portId : this.portRules.portIds()) {
            WorldPortPoint point = this.exposedPorts.get(portId);

            try {
                if (point != null) {
                    capabilityChanges.accept(point.worldPos());
                }
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }
        }

        this.endpointBindings.clear();
        this.exposedPorts = Map.of();

        try {
            this.synchronizeTransferPorts.run();
        } catch (RuntimeException | Error exception) {
            failure = accumulateFailure(failure, exception);
        }

        throwIfFailed(failure);
    }

    public @NonNull EnergyComponent getEnergyComponent() {
        return this.energy;
    }

    public @NonNull EnergyPortRules getPortRules() {
        return this.portRules;
    }

    public @NonNull EnergyPortTopology getPortTopology() {
        return this.portTopology;
    }

    public @NonNull EnergyPortPolicy getPortPolicy() {
        return this.portPolicy;
    }

    public @NonNull EnergyPortMode getPortMode(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.portPolicy.getMode(portId);
    }

    public @Nullable EnergyHandler getHandlerForSide(
        @Nullable Direction side
    )
    {
        return this.getHandlerAt(this.context.origin().get(), side);
    }

    public @Nullable EnergyHandler getHandlerAt(
        @NonNull BlockPos worldPos,
        @Nullable Direction side
    )
    {
        Objects.requireNonNull(worldPos, "worldPos cannot be null");

        if (!this.isRuntimeReady()) {
            return null;
        }

        if (side == null) {
            return null;
        }

        Optional<EnergyPortId> portIdOptional = this.portTopology.findPort(
            worldPos,
            side,
            this.context.origin().get(),
            this.context.facing().get()
        );

        if (portIdOptional.isEmpty()) {
            return null;
        }

        EnergyPortId portId = portIdOptional.get();

        if (!isEnergyPortExposed(portId)) {
            return null;
        }

        WorldPortPoint point = new WorldPortPoint(worldPos, side);

        return this.getOrCreateEnergyEndpointHandler(portId, point);
    }

    public @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull EnergyPortId portId
    )
    {
        return this.portTopology.resolvePort(
            portId,
            this.context.origin().get(),
            this.context.facing().get()
        );
    }

    public boolean isRuntimeReady() {
        return this.isRuntimePrepared() && this.context.runtimeOpen().getAsBoolean();
    }

    public boolean changePortMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode) {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        if (!isRuntimeReady()) {
            return false;
        }

        if (this.portConfiguration == null) {
            return false;
        }

        return this.portConfiguration.changeMode(portId, newMode, this.portPolicy);
    }

    public void bindPortOperations(
        @NonNull EnergyPortOperations operations
    )
    {
        Objects.requireNonNull(operations, "operations cannot be null");

        if (this.portRules.portIds().isEmpty()) {
            throw new IllegalStateException("Energy ports are not declared");
        }

        if (this.portHandlers != null) {
            throw new IllegalStateException("Energy port operations are already bound");
        }

        this.portHandlers = this.createEnergyPortHandlers(operations);
    }

    public void onPortAvailabilityChanged() {
        if (!isRuntimeReady()) {
            return;
        }

        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet());
    }

    public void onPortEndpointChanged(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.isRuntimeReady()) {
            return;
        }

        if (!this.portRules.portIds().contains(portId)) {
            return;
        }

        this.endpointBindings.remove(portId);

        WorldPortPoint previousPoint = this.exposedPorts.get(portId);
        Set<BlockPos> additionalPositions = previousPoint == null ? Collections.emptySet() : Set.of(
            previousPoint.worldPos());

        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(additionalPositions);
    }

    public void validateRuntimeDependencies() {
        if (this.portHandlers == null) {
            throw new IllegalStateException("Energy port operations are not bound");
        }
    }

    public void save(@NonNull ValueOutput output) {
        Objects.requireNonNull(output, "output cannot be null");

        ValueOutput energyOutput = output.child(ENERGY_KEY);
        energyOutput.putLong(STORED_ENERGY_KEY, this.energy.getStoredEnergy());
        this.saveEnergyPorts(output);
    }

    public void load(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");

        ValueInput energyInput = input.childOrEmpty(ENERGY_KEY);
        long storedEnergy = StrictNbtReader.readStrictLong(energyInput, STORED_ENERGY_KEY)
            .orElse(0L);

        this.energy.restoreStoredEnergy(storedEnergy);
        this.loadEnergyPorts(input);
    }

    private boolean isRuntimePrepared() {
        return this.runtimePrepared && this.context.serverContext().getAsBoolean();
    }

    private boolean isEnergyPortAvailable(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.isRuntimePrepared()) {
            return false;
        }

        if (!this.structureReady.getAsBoolean()) {
            return false;
        }

        Optional<EnergyPortPoint> point = this.portTopology.points().stream().filter(p -> p.portId()
            .equals(portId)).findFirst();

        return point.filter(this.portPhysicallyAvailable).isPresent();
    }

    private boolean isEnergyPortExposed(
        @NonNull EnergyPortId portId
    )
    {
        return this.portPolicy.allowsInsert(portId) || this.portPolicy.allowsExtract(portId);
    }

    private boolean isEnergyEndpointValid(
        @NonNull EnergyEndpointBinding binding
    )
    {
        Objects.requireNonNull(binding, "binding cannot be null");

        if (!isRuntimeReady()) {
            return false;
        }

        if (this.endpointBindings.get(binding.portId) != binding) {
            return false;
        }

        if (!this.context.ownerPresent().getAsBoolean()) {
            return false;
        }

        Optional<WorldPortPoint> point = this.resolvePort(binding.portId);
        if (point.isEmpty() || !point.get().equals(binding.worldPoint)) {
            return false;
        }

        return this.endpointPresent.test(binding.portId, binding.worldPoint);
    }

    private @NonNull @Unmodifiable Map<EnergyPortId, EnergyPortHandler> createEnergyPortHandlers(
        @NonNull EnergyPortOperations operations
    )
    {
        Map<EnergyPortId, EnergyPortHandler> handlers = new HashMap<>();

        for (EnergyPortId portId : this.portRules.portIds()) {
            handlers.put(portId, new EnergyPortHandler(portId, this.portPolicy, operations));
        }

        return Map.copyOf(handlers);
    }

    private @NonNull @Unmodifiable Map<EnergyPortId, WorldPortPoint> collectExposedEnergyPorts() {
        if (!this.isRuntimePrepared()) {
            return Collections.emptyMap();
        }

        Map<EnergyPortId, WorldPortPoint> points = new HashMap<>();

        for (EnergyPortId portId : this.portRules.portIds()) {
            if (!isEnergyPortExposed(portId)) {
                continue;
            }

            WorldPortPoint worldPoint =
                this.resolvePort(portId).orElseThrow(() -> new IllegalStateException(
                    "Unable to resolve world point for energy port: " + portId));

            points.put(portId, worldPoint);
        }

        return Map.copyOf(points);
    }

    private @NonNull @Unmodifiable Set<BlockPos> collectChangedEnergyPortPositions(
        @NonNull Map<EnergyPortId, WorldPortPoint> previous,
        @NonNull Map<EnergyPortId, WorldPortPoint> current
    )
    {
        Objects.requireNonNull(previous, "previous cannot be null");
        Objects.requireNonNull(current, "current cannot be null");

        Set<BlockPos> changedPositions = new LinkedHashSet<>();

        for (EnergyPortId portId : this.portRules.portIds()) {
            WorldPortPoint previousPoint = previous.get(portId);
            WorldPortPoint currentPoint = current.get(portId);

            if (Objects.equals(previousPoint, currentPoint)) {
                continue;
            }

            if (previousPoint != null) {
                changedPositions.add(previousPoint.worldPos());
            }

            if (currentPoint != null) {
                changedPositions.add(currentPoint.worldPos());
            }
        }

        return Collections.unmodifiableSet(changedPositions);
    }

    private @NonNull EnergyEndpointHandler getOrCreateEnergyEndpointHandler(
        @NonNull EnergyPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");

        EnergyEndpointBinding binding = this.endpointBindings.get(portId);
        if (binding != null && binding.worldPoint.equals(worldPoint)) {
            return binding.handler;
        }

        if (this.portHandlers == null) {
            throw new IllegalStateException("Energy port operations are not bound");
        }

        EnergyPortHandler handler = this.portHandlers.get(portId);
        if (handler == null) {
            throw new IllegalStateException("Energy port handler is missing for port: " + portId);
        }

        EnergyEndpointBinding newBinding = new EnergyEndpointBinding(portId, worldPoint, handler);
        this.endpointBindings.put(portId, newBinding);

        return newBinding.handler;
    }

    private void handleEnergyPortConfigurationChanged(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        this.context.markDirty().run();
        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet());
        this.onConfigurationChanged.accept(portId);
    }

    private void handleEnergyChanged() {
        this.context.markDirty().run();
        this.onEnergyChanged.run();
    }

    private void revokeMovedEnergyEndpointBindings() {
        this.endpointBindings.entrySet().removeIf(entry -> {
            EnergyPortId portId = entry.getKey();
            EnergyEndpointBinding binding = entry.getValue();

            Optional<WorldPortPoint> currentPoint = this.resolvePort(portId);

            return currentPoint.filter(binding.worldPoint::equals).isEmpty();
        });
    }

    private void synchronizeExposedEnergyPorts(
        @NonNull Set<BlockPos> additionalPositions,
        @NonNull Consumer<BlockPos> capabilityChanges
    )
    {
        Objects.requireNonNull(additionalPositions, "additionalPositions cannot be null");
        Objects.requireNonNull(capabilityChanges, "capabilityChanges cannot be null");

        if (!isRuntimePrepared()) {
            return;
        }

        Map<EnergyPortId, WorldPortPoint> current = this.collectExposedEnergyPorts();
        Set<BlockPos> positions =
            new LinkedHashSet<>(this.collectChangedEnergyPortPositions(this.exposedPorts, current));

        positions.addAll(additionalPositions);
        positions.forEach(capabilityChanges);

        this.exposedPorts = current;
    }

    private void synchronizeExposedEnergyPorts(
        @NonNull Set<BlockPos> additionalPositions
    )
    {
        Objects.requireNonNull(additionalPositions, "additionalPositions cannot be null");
        Set<BlockPos> positions = new LinkedHashSet<>();

        this.synchronizeExposedEnergyPorts(
            additionalPositions,
            pos -> positions.add(pos.immutable())
        );

        this.context.capabilityInvalidator().accept(positions);
    }

    /**
     * Сохраняет текущие режимы настраиваемых
     * энергетических портов механизма.
     *
     * <p>Для механизмов с фиксированными
     * режимами портов завершает выполнение
     * без создания секции сохранённых
     * настроек.</p>
     *
     * <p>Для изменяемой конфигурации создаёт
     * дочернюю секцию {@code energy_ports},
     * содержащую текущие сохранённые
     * режимы энергетических портов.</p>
     *
     * <p>Ключом каждой записи является
     * строковое значение стабильного
     * идентификатора порта, а значением —
     * строковое имя текущего режима.</p>
     *
     * <p>Сохраняются именно настройки портов,
     * независимо от их физической доступности
     * и готовности серверной подсистемы.</p>
     *
     * <p>Не сохраняет логические обработчики,
     * физические привязки, мировые точки
     * подключения и временное состояние
     * энергетической подсистемы.</p>
     *
     * <p>Не изменяет текущую конфигурацию
     * энергетических портов.</p>
     *
     * @param output контекст сохранения
     *               энергетического состояния механизма
     */
    private void saveEnergyPorts(@NonNull ValueOutput output) {
        if (this.portConfiguration == null) {
            return;
        }

        ValueOutput portsOutput = output.child(ENERGY_PORTS_KEY);

        Map<EnergyPortId, EnergyPortMode> currentModes = this.portConfiguration.snapshot();
        for (Map.Entry<EnergyPortId, EnergyPortMode> entry : currentModes.entrySet()) {
            portsOutput.putString(entry.getKey().value(), entry.getValue().name());
        }
    }

    /**
     * Восстанавливает сохранённые режимы
     * настраиваемых энергетических портов.
     *
     * <p>Для механизмов с фиксированными
     * режимами портов завершает выполнение
     * без чтения сохранённых настроек.</p>
     *
     * <p>Восстановление начинается с независимой
     * копии режимов по умолчанию, определённых
     * конфигурацией механизма.</p>
     *
     * <p>Затем выполняется чтение секции
     * {@code energy_ports} и проверка
     * сохранённых значений.</p>
     *
     * <h4>Правила восстановления</h4>
     *
     * <ul>
     *     <li>при отсутствии секции используются
     *     режимы по умолчанию;</li>
     *
     *     <li>при отсутствии записи конкретного
     *     порта используется его режим
     *     по умолчанию;</li>
     *
     *     <li>при некорректном типе секции
     *     для всех известных настраиваемых
     *     портов выбирается режим
     *     {@link EnergyPortMode#DISABLED};</li>
     *
     *     <li>при некорректном типе значения
     *     конкретного порта для него выбирается
     *     режим {@link EnergyPortMode#DISABLED};</li>
     *
     *     <li>при неизвестном строковом имени
     *     режима для соответствующего порта
     *     выбирается режим
     *     {@link EnergyPortMode#DISABLED};</li>
     *
     *     <li>если сохранённый режим существует,
     *     но запрещён политикой конкретного
     *     порта, для него выбирается
     *     режим {@link EnergyPortMode#DISABLED};</li>
     *
     *     <li>записи неизвестных энергетических
     *     портов игнорируются.</li>
     * </ul>
     *
     * <p>Строковые имена режимов интерпретируются
     * в соответствии с точными именами
     * значений {@link EnergyPortMode},
     * без преобразования регистра
     * и удаления пробельных символов.</p>
     *
     * <p>После обработки сохранённых данных
     * восстановленные режимы передаются
     * изменяемой конфигурации и проходят
     * окончательную проверку политикой портов.</p>
     *
     * <p>Восстановление выполняется без вызова
     * обычного обработчика изменения конфигурации,
     * пометки блок-сущности как изменённой,
     * синхронизации энергетической подсистемы
     * и инвалидации capabilities.</p>
     *
     * <p>Повторное восстановление при отсутствии
     * сохранённых настроек возвращает
     * настраиваемые порты к режимам
     * по умолчанию, а не сохраняет ранее
     * установленные значения.</p>
     *
     * @param input контекст восстановления
     *              энергетического состояния механизма
     */
    private void loadEnergyPorts(@NonNull ValueInput input) {
        if (this.portConfiguration == null) {
            return;
        }

        Map<EnergyPortId, EnergyPortMode> restoredModes =
            new HashMap<>(this.portRules.defaultModes());

        Optional<Tag> sectionOptional = input.read(ENERGY_PORTS_KEY, ExtraCodecs.NBT);
        if (sectionOptional.isPresent()) {
            if (!(sectionOptional.get() instanceof CompoundTag compoundTag)) {
                restoredModes.replaceAll((portId, mode) -> EnergyPortMode.DISABLED);
            } else {
                for (Map.Entry<EnergyPortId, EnergyPortMode> entry : restoredModes.entrySet()) {
                    EnergyPortId portId = entry.getKey();
                    Tag modeTag = compoundTag.get(portId.value());

                    if (modeTag == null) {
                        continue;
                    }

                    if (modeTag instanceof StringTag(String value)) {
                        EnergyPortMode mode;

                        try {
                            mode = EnergyPortMode.valueOf(value);
                        } catch (IllegalArgumentException e) {
                            mode = EnergyPortMode.DISABLED;
                        }

                        if (!this.portPolicy.canChangeMode(portId, mode)) {
                            mode = EnergyPortMode.DISABLED;
                        }

                        entry.setValue(mode);
                    } else {
                        entry.setValue(EnergyPortMode.DISABLED);
                    }
                }
            }
        }

        this.portConfiguration.restoreModes(restoredModes, this.portPolicy);
    }

    private static void validatePortIds(
        @NonNull EnergyPortRules portRules,
        @NonNull EnergyPortTopology portTopology
    )
    {
        Objects.requireNonNull(portRules, "portRules cannot be null");
        Objects.requireNonNull(portTopology, "portTopology cannot be null");

        Set<EnergyPortId> rulesPortIds = new HashSet<>(portRules.portIds());
        Set<EnergyPortId> topologyPortIds = new HashSet<>(portTopology.portIds());

        if (!rulesPortIds.equals(topologyPortIds)) {
            throw new IllegalArgumentException(
                "Energy port rules and topology must contain the same port IDs");
        }
    }

    private static void validateAllowedPortModes(
        @NonNull EnergyPortRules portRules
    )
    {
        if (portRules.configurationType() == EnergyPortRules.ConfigurationType.FIXED) {
            return;
        }

        for (Map.Entry<EnergyPortId, Set<EnergyPortMode>> entry : portRules.allowedModes()
            .entrySet()) {
            EnergyPortId portId = entry.getKey();
            Set<EnergyPortMode> modes = entry.getValue();

            if (!modes.contains(EnergyPortMode.DISABLED)) {
                throw new IllegalArgumentException(
                    "Configurable energy port must allow DISABLED mode: " + portId.value());
            }
        }
    }

    /**
     * Накапливает исключения, сохраняя исходное
     * первичное исключение.
     *
     * <p>При отсутствии первичного исключения возвращает
     * новое исключение. В противном случае присоединяет
     * новое исключение к первичному как подавленное.</p>
     *
     * <p>Не допускает присоединения исключения
     * к самому себе.</p>
     *
     * @param primary ранее накопленное первичное
     *                исключение или {@code null}
     * @param failure новое возникшее исключение
     * @return первичное исключение
     */
    private static @NonNull Throwable accumulateFailure(
        @Nullable Throwable primary,
        @NonNull Throwable failure
    )
    {
        if (primary == null) {
            return failure;
        }

        if (primary == failure) {
            return primary;
        }

        primary.addSuppressed(failure);
        return primary;
    }

    /**
     * Пробрасывает накопленное исключение после завершения
     * необходимых операций обработки или очистки.
     *
     * <p>Сохраняет исходный экземпляр непроверяемого
     * исключения, включая его причину, стек вызовов
     * и подавленные исключения.</p>
     *
     * <p>При отсутствии накопленного исключения
     * завершает выполнение без дополнительных действий.</p>
     *
     * @param failure накопленное исключение или {@code null}
     * @throws RuntimeException      накопленное исключение
     *                               соответствующего типа
     * @throws Error                 накопленная ошибка
     * @throws IllegalStateException если накоплено
     *                               неожиданное проверяемое
     *                               исключение
     */
    private static void throwIfFailed(
        @Nullable Throwable failure
    )
    {
        switch (failure) {
            case null -> {
            }
            case RuntimeException runtimeException -> throw runtimeException;
            case Error error -> throw error;
            default -> throw new IllegalStateException("Unexpected checked exception during machine runtime operation",
                failure
            );
        }
    }
}
