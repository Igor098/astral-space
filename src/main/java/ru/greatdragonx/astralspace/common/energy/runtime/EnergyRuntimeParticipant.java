package ru.greatdragonx.astralspace.common.energy.runtime;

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
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicyFactory;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.serialization.StrictNbtReader;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Самостоятельный участник жизненного цикла механизма,
 * управляющий общей энергетической подсистемой.
 *
 * <p>Владеет энергетическим компонентом, правилами,
 * топологией и политикой энергетических портов,
 * изменяемой конфигурацией, логическими обработчиками
 * и физическими привязками.</p>
 *
 * <p>Разделяет внутреннюю подготовку энергетической
 * подсистемы и разрешение внешнего доступа к ней.
 * Внутреннее согласование портов допускается во время
 * открытия и изменения ориентации механизма,
 * тогда как внешний доступ требует готовности
 * общего серверного runtime.</p>
 *
 * <p>Координирует изменение предоставляемых энергетических
 * capabilities, отзыв физических привязок и согласование
 * специализированных контроллеров передачи энергии.</p>
 *
 * <p>Регистрирует изменения предоставления
 * энергетических портов и условий внешнего
 * подключения. В рамках lifecycle-операций
 * передаёт изменения общему координатору,
 * а при обычных ресурсных событиях публикует
 * их посредством контекста жизненного цикла.</p>
 *
 * <p>Сохраняет и восстанавливает энергетический запас
 * и настройки портов независимо от состояния runtime.</p>
 *
 * <p>Не управляет производством или потреблением энергии,
 * бюджетом передачи, редстоун-контролем и игровым временем.
 * Взаимодействует с владельцем посредством переданного
 * контекста и специализированных callbacks.</p>
 *
 * @see MachineRuntimeParticipant
 * @see MachineRuntimeContext
 * @see EnergyComponent
 * @see PortPolicy
 * @see MachineResourceChanges
 */
public final class EnergyRuntimeParticipant implements MachineRuntimeParticipant {
    private static final String ENERGY_KEY = "energy";
    private static final String STORED_ENERGY_KEY = "stored_energy";
    private static final String ENERGY_PORTS_KEY = "energy_ports";

    private final MachineRuntimeContext context;

    private final EnergyComponent energy;
    private final PortRules<EnergyPortId, EnergyPortMode> portRules;
    private final EnergyPortTopology portTopology;
    private final PortPolicy<EnergyPortId, EnergyPortMode> portPolicy;
    private final @Nullable PortConfiguration<EnergyPortId, EnergyPortMode> portConfiguration;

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

    /**
     * Создаёт энергетического участника жизненного цикла
     * с указанным хранилищем и конфигурацией портов.
     *
     * <p>Проверяет соответствие логических идентификаторов
     * в правилах и топологии энергетических портов.
     * Для изменяемой конфигурации каждый объявленный
     * порт должен поддерживать режим DISABLED.</p>
     *
     * <p>Создаёт единый энергетический компонент,
     * связанную с ним политику портов и, при необходимости,
     * изменяемую конфигурацию.</p>
     *
     * <p>Логические обработчики объявленных портов
     * создаются позднее посредством однократной
     * привязки операций передачи энергии.</p>
     *
     * <p>Не открывает runtime, не создаёт физические
     * привязки, не обращается к игровому миру
     * и не вызывает переданные callbacks.</p>
     *
     * @param context                  контекст жизненного цикла механизма
     * @param capacity                 максимальная ёмкость энергетического
     *                                 хранилища
     * @param portRules                правила энергетических портов
     * @param portTopology             физическая топология
     *                                 энергетических портов
     * @param structureReady           предикат готовности конструкции
     * @param portPhysicallyAvailable  предикат физической
     *                                 доступности порта
     * @param endpointPresent          предикат существования
     *                                 актуальной физической точки
     *                                 подключения
     * @param onEnergyChanged          обработчик фактического
     *                                 изменения энергетического запаса
     * @param onConfigurationChanged   обработчик фактического
     *                                 изменения режима порта
     * @param synchronizeTransferPorts обработчик согласования
     *                                 специализированных
     *                                 контроллеров передачи
     * @throws NullPointerException     если любой обязательный
     *                                  ссылочный аргумент равен null
     * @throws IllegalArgumentException если ёмкость
     *                                  недопустима, правила
     *                                  и топология не согласованы
     *                                  либо изменяемый порт
     *                                  не поддерживает DISABLED
     * @see #bindPortOperations(EnergyPortOperations)
     */
    public EnergyRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        long capacity,
        @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules,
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

        PortPolicyFactory.Result<EnergyPortId, EnergyPortMode> policyConfig =
            PortPolicyFactory.create(
                this.portRules,
                EnergyPortMode.DISABLED,
                this::isEnergyPortAvailable,
                this::handleEnergyPortConfigurationChanged
            );

        this.portPolicy = policyConfig.policy();
        this.portConfiguration = policyConfig.configuration();
        this.portHandlers = this.portRules.portIds().isEmpty() ? Map.of() : null;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Подготавливает энергетическую подсистему
     * к открытию общего runtime механизма.</p>
     *
     * <p>Устанавливает признак внутренней готовности,
     * согласовывает специализированные контроллеры
     * передачи и формирует актуальный снимок
     * предоставляемых энергетических портов.</p>
     *
     * <p>Регистрирует инвалидацию capabilities
     * и уведомление соседних блоков для появившихся
     * точек подключения в переданном накопителе
     * ресурсных изменений, не выполняя
     * самостоятельную публикацию.</p>
     *
     * <p>Не выполняет передачу энергии и не разрешает
     * внешний доступ до открытия общего runtime.</p>
     *
     * <p>При ошибке подготовки исключение передаётся
     * координатору жизненного цикла, ответственному
     * за аварийную очистку участника.</p>
     */
    @Override
    public void open(
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        this.runtimePrepared = true;

        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet(), changes);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Согласовывает энергетическую подсистему
     * после изменения ориентации механизма.</p>
     *
     * <p>Отзывает физические привязки, мировые точки
     * подключения которых изменились, сохраняя
     * привязки неизменившихся точек.</p>
     *
     * <p>Согласовывает специализированные контроллеры
     * передачи и актуальный снимок предоставляемых
     * энергетических портов.</p>
     *
     * <p>Использует актуальную ориентацию механизма,
     * предоставляемую контекстом жизненного цикла.</p>
     *
     * <p>Не изменяет энергетический запас, настройки
     * портов и признак внутренней готовности.
     * Не публикует накопленные ресурсные
     * изменения самостоятельно.</p>
     */
    @Override
    public void onFacingChanged(
        @NonNull Direction previousFacing,
        @NonNull Direction currentFacing,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(previousFacing, "previousFacing cannot be null");
        Objects.requireNonNull(currentFacing, "currentFacing cannot be null");
        Objects.requireNonNull(changes, "changes cannot be null");

        this.revokeMovedEnergyEndpointBindings();
        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet(), changes);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Закрывает энергетическую подсистему
     * и освобождает её временное runtime-состояние.</p>
     *
     * <p>Сбрасывает признак внутренней готовности,
     * регистрирует инвалидацию capabilities
     * и уведомление соседних блоков для ранее
     * предоставляемых мировых точек подключения,
     * отзывает все физические привязки
     * и очищает снимок энергетических портов.</p>
     *
     * <p>После очистки согласовывает специализированные
     * контроллеры передачи, которым больше не доступны
     * внешние энергетические порты.</p>
     *
     * <p>Сохраняет энергетический запас, правила,
     * топологию, политику, настройки портов
     * и логические обработчики.</p>
     *
     * <p>Выполняет оставшиеся операции очистки
     * независимо от исключений отдельных шагов.
     * Первичное исключение передаётся координатору
     * после завершения очистки, а дополнительные
     * исключения сохраняются как suppressed.</p>
     *
     * <p>Допускает очистку частично подготовленной
     * энергетической подсистемы.</p>
     */
    @Override
    public void close(
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        this.runtimePrepared = false;

        Throwable failure = null;

        for (EnergyPortId portId : this.portRules.portIds()) {
            WorldPortPoint point = this.exposedPorts.get(portId);

            try {
                if (point != null) {
                    changes.addCapabilityChange(point.worldPos());
                    changes.addNeighborChange(point.worldPos());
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

    /**
     * Возвращает общий энергетический компонент механизма.
     *
     * <p>Один экземпляр компонента используется на протяжении
     * всего времени существования энергетического участника,
     * включая закрытие и повторное открытие runtime.</p>
     *
     * @return энергетический компонент механизма
     */
    public @NonNull EnergyComponent getEnergyComponent() {
        return this.energy;
    }

    /**
     * Возвращает неизменяемые правила энергетических портов.
     *
     * <p>Правила определяют объявленные логические порты,
     * допустимые режимы и режимы по умолчанию.</p>
     *
     * @return правила энергетических портов
     */
    public @NonNull PortRules<EnergyPortId, EnergyPortMode> getPortRules() {
        return this.portRules;
    }

    /**
     * Возвращает физическую топологию энергетических портов.
     *
     * <p>Топология определяет соответствие логических
     * идентификаторов портов локальным точкам подключения
     * относительно механизма.</p>
     *
     * @return топология энергетических портов
     */
    public @NonNull EnergyPortTopology getPortTopology() {
        return this.portTopology;
    }

    /**
     * Возвращает общую политику энергетических портов.
     *
     * <p>Политика определяет текущие логические режимы,
     * допустимость изменения конфигурации и доступность
     * операций передачи энергии через объявленные порты.</p>
     *
     * <p>Используется всеми логическими обработчиками
     * и специализированными контроллерами передачи
     * данного энергетического контура.</p>
     *
     * @return политика энергетических портов
     */
    public @NonNull PortPolicy<EnergyPortId, EnergyPortMode> getPortPolicy() {
        return this.portPolicy;
    }

    /**
     * Возвращает текущий логический режим
     * указанного энергетического порта.
     *
     * <p>Режим определяется общей политикой портов
     * независимо от физической доступности порта
     * и готовности runtime.</p>
     *
     * <p>Для неизвестного идентификатора возвращает
     * режим {@link EnergyPortMode#DISABLED}.</p>
     *
     * @param portId логический идентификатор порта
     * @return текущий режим энергетического порта
     * @throws NullPointerException если portId равен null
     */
    public @NonNull EnergyPortMode getPortMode(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.portPolicy.getMode(portId);
    }

    /**
     * Возвращает внешний энергетический обработчик
     * указанной стороны блока-владельца.
     *
     * <p>Делегирует поиск обработчика относительно
     * актуальной мировой позиции механизма.</p>
     *
     * @param side запрашиваемая сторона блока;
     *             null для запроса без стороны
     * @return физический энергетический обработчик
     * либо null, если capability не предоставляется
     * @see #getHandlerAt(BlockPos, Direction)
     */
    public @Nullable EnergyHandler getHandlerForSide(
        @Nullable Direction side
    )
    {
        return this.getHandlerAt(this.context.origin().get(), side);
    }

    /**
     * Возвращает внешний энергетический обработчик
     * указанной мировой точки подключения.
     *
     * <p>Проверяет готовность серверной энергетической
     * подсистемы, соответствие запрошенной точки
     * топологии и доступность вставки или извлечения
     * энергии через соответствующий логический порт.</p>
     *
     * <p>При допустимом запросе возвращает существующую
     * физическую привязку либо лениво создаёт новую.</p>
     *
     * <p>Не предоставляет внешнему потребителю
     * непосредственный доступ к логическому
     * обработчику порта.</p>
     *
     * @param worldPos мировая позиция подключения
     * @param side     запрашиваемая внешняя сторона;
     *                 null для запроса без стороны
     * @return физический энергетический обработчик
     * либо null, если capability не предоставляется
     * @throws NullPointerException  если worldPos равен null
     * @throws IllegalStateException если для предоставляемого
     *                               порта отсутствует
     *                               обязательный логический
     *                               обработчик
     */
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

    /**
     * Разрешает логический идентификатор энергетического
     * порта в актуальную мировую точку подключения.
     *
     * <p>Использует топологию портов, текущую мировую
     * позицию владельца и его актуальную ориентацию,
     * предоставляемые контекстом.</p>
     *
     * <p>Не проверяет доступность передачи энергии,
     * текущий режим порта и готовность runtime.</p>
     *
     * <p>Не обращается непосредственно к игровому миру
     * и не создаёт физические привязки.</p>
     *
     * @param portId логический идентификатор порта
     * @return мировая точка подключения либо пустой Optional,
     * если порт не объявлен в топологии
     * @throws NullPointerException если portId равен null
     */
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

    /**
     * Проверяет готовность энергетической подсистемы
     * к внешнему серверному взаимодействию.
     *
     * <p>Требует внутренней подготовки энергетического
     * участника, действительного серверного контекста
     * и открытого общего runtime механизма.</p>
     *
     * <p>Используется для ограничения внешнего доступа,
     * изменения конфигурации и выполнения ресурсных
     * событий во время открытия, закрытия и согласования
     * ориентации механизма.</p>
     *
     * <p>Не определяет готовность конструкции
     * и доступность конкретного энергетического порта.</p>
     *
     * @return true, если разрешено внешнее серверное
     * взаимодействие с энергетической подсистемой
     * @see #isRuntimePrepared()
     */
    public boolean isRuntimeReady() {
        return this.isRuntimePrepared() && this.context.runtimeOpen().getAsBoolean();
    }

    /**
     * Изменяет режим указанного энергетического порта.
     *
     * <p>Изменение допускается только при готовой
     * серверной энергетической подсистеме
     * с изменяемой конфигурацией портов.</p>
     *
     * <p>Допустимость нового режима проверяется
     * существующей политикой энергетических портов.</p>
     *
     * <p>При фактическом изменении режима конфигурация
     * вызывает обработчик согласования энергетической
     * подсистемы.</p>
     *
     * <p>Установка текущего режима не изменяет состояние
     * и не вызывает дополнительных уведомлений.</p>
     *
     * @param portId  логический идентификатор порта
     * @param newMode новый режим порта
     * @return true, если режим порта фактически изменён
     * @throws NullPointerException если любой аргумент
     *                              равен null
     */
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

    /**
     * Однократно привязывает операции передачи энергии
     * к объявленным энергетическим портам.
     *
     * <p>Создаёт по одному логическому обработчику
     * для каждого объявленного идентификатора порта.</p>
     *
     * <p>Все обработчики используют единую политику
     * энергетических портов и переданный экземпляр
     * операций передачи энергии.</p>
     *
     * <p>Привязка должна выполняться после создания
     * специализированных контроллеров передачи
     * и до открытия runtime механизма.</p>
     *
     * <p>Не создаёт физические привязки, не открывает
     * runtime и не выполняет передачу энергии.</p>
     *
     * @param operations операции передачи энергии
     * @throws NullPointerException  если operations равен null
     * @throws IllegalStateException если энергетические
     *                               порты не объявлены
     *                               или операции уже привязаны
     */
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

    /**
     * Уведомляет энергетическую подсистему об изменении
     * доступности энергетических портов.
     *
     * <p>Используется при изменении готовности конструкции
     * или физической доступности точек подключения.</p>
     *
     * <p>При готовом серверном runtime согласовывает
     * специализированные контроллеры передачи
     * и снимок предоставляемых портов.</p>
     *
     * <p>Не отзывает физические привязки, поскольку
     * временная недоступность порта не означает
     * окончательную потерю его физической идентичности.</p>
     *
     * <p>Не изменяет настройки портов и энергетический
     * запас, не вызывает dirty и обработчик изменения
     * конфигурации.</p>
     *
     * <p>Должен вызываться вне незавершённых
     * энергетических транзакций.</p>
     */
    public void onPortAvailabilityChanged() {
        if (!isRuntimeReady()) {
            return;
        }

        this.synchronizeTransferPorts.run();
        this.synchronizeExposedEnergyPorts(Collections.emptySet());
    }

    /**
     * Уведомляет энергетическую подсистему об изменении
     * физической идентичности указанного порта.
     *
     * <p>Используется, когда предыдущая физическая
     * привязка больше не должна считаться действительной,
     * даже если мировая позиция и внешняя сторона
     * подключения остались неизменными.</p>
     *
     * <p>При готовом серверном runtime и известном
     * идентификаторе порта окончательно отзывает
     * его текущую физическую привязку.</p>
     *
     * <p>Согласовывает специализированные контроллеры
     * передачи и снимок предоставляемых портов.
     * Ранее предоставляемая позиция дополнительно
     * включается в множество инвалидаций.</p>
     *
     * <p>Не создаёт новую физическую привязку,
     * не изменяет конфигурацию и энергетический запас.</p>
     *
     * <p>Должен вызываться вне незавершённых
     * энергетических транзакций.</p>
     *
     * @param portId логический идентификатор порта
     * @throws NullPointerException если portId равен null
     */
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

    /**
     * Проверяет готовность обязательных зависимостей
     * энергетического участника.
     *
     * <p>При наличии объявленных энергетических портов
     * требует предварительной привязки операций
     * передачи энергии.</p>
     *
     * <p>Энергетический контур без внешних портов
     * не требует привязки операций.</p>
     *
     * <p>Проверка не зависит от наличия серверного мира
     * и текущего состояния runtime.</p>
     *
     * @throws IllegalStateException если операции объявленных
     *                               портов не были привязаны
     */
    public void validateRuntimeDependencies() {
        if (this.portHandlers == null) {
            throw new IllegalStateException("Energy port operations are not bound");
        }
    }

    /**
     * Сохраняет сериализуемое состояние энергетической
     * подсистемы механизма.
     *
     * <p>Записывает текущий энергетический запас
     * в дочернюю секцию {@code energy} с ключом
     * {@code stored_energy}, а также сохраняет
     * режимы настраиваемых энергетических портов
     * в отдельной секции {@code energy_ports}.</p>
     *
     * <p>Не сохраняет ёмкость хранилища, правила,
     * топологию, политику, обработчики, физические
     * привязки, снимки и временное runtime-состояние.</p>
     *
     * <p>Не требует открытого runtime и не изменяет
     * состояние энергетической подсистемы.</p>
     *
     * @param output контекст сохранения состояния
     * @throws NullPointerException если output равен null
     */
    public void save(@NonNull ValueOutput output) {
        Objects.requireNonNull(output, "output cannot be null");

        ValueOutput energyOutput = output.child(ENERGY_KEY);
        energyOutput.putLong(STORED_ENERGY_KEY, this.energy.getStoredEnergy());
        this.saveEnergyPorts(output);
    }

    /**
     * Восстанавливает сериализуемое состояние
     * энергетической подсистемы механизма.
     *
     * <p>Последовательно восстанавливает энергетический
     * запас и режимы настраиваемых энергетических портов.</p>
     *
     * <p>Для сохранённого энергетического запаса
     * принимает только исходный NBT-тип LongTag.
     * При отсутствии корректного значения
     * восстанавливает нулевой запас энергии.</p>
     *
     * <p>Прочитанное количество энергии ограничивается
     * диапазоном от нуля до текущей ёмкости хранилища.</p>
     *
     * <p>Восстановление выполняется без обычных callbacks
     * изменения состояния, dirty-маркировки,
     * согласования контроллеров и инвалидации
     * capabilities.</p>
     *
     * <p>Не открывает runtime и не создаёт физические
     * привязки энергетических портов.</p>
     *
     * <p>Предназначен для штатного восстановления
     * серверного состояния до открытия runtime
     * и получения сериализуемого состояния клиентом.
     * Горячее восстановление работающего серверного
     * энергетического контура не поддерживается.</p>
     *
     * <p>Восстановление должно выполняться при отсутствии
     * незавершённых энергетических транзакций.</p>
     *
     * @param input контекст восстановления состояния
     * @throws NullPointerException если input равен null
     * @see EnergyComponent#restoreStoredEnergy(long)
     */
    public void load(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");

        ValueInput energyInput = input.childOrEmpty(ENERGY_KEY);
        long storedEnergy = StrictNbtReader.readStrictLong(energyInput, STORED_ENERGY_KEY)
            .orElse(0L);

        this.energy.restoreStoredEnergy(storedEnergy);
        this.loadEnergyPorts(input);
    }

    /**
     * Проверяет внутреннюю готовность энергетической
     * подсистемы к согласованию портов.
     *
     * <p>Требует установленного признака подготовки
     * и действительного серверного контекста.</p>
     *
     * <p>В отличие от внешней готовности не требует
     * открытого общего runtime механизма.</p>
     *
     * <p>Позволяет согласовывать внутреннюю политику,
     * контроллеры передачи и предоставляемые порты
     * во время открытия и изменения ориентации.</p>
     *
     * @return true, если энергетическая подсистема
     * подготовлена к внутреннему согласованию
     */
    private boolean isRuntimePrepared() {
        return this.runtimePrepared && this.context.serverContext().getAsBoolean();
    }

    /**
     * Проверяет внутреннюю доступность указанного
     * энергетического порта.
     *
     * <p>Требует внутренней подготовки энергетической
     * подсистемы, готовности конструкции и физической
     * доступности соответствующей точки топологии.</p>
     *
     * <p>Не учитывает текущий логический режим порта
     * и не определяет действительность ранее выданной
     * физической привязки.</p>
     *
     * @param portId логический идентификатор порта
     * @return true, если порт доступен для внутреннего
     * согласования операций передачи энергии
     * @throws NullPointerException если portId равен null
     */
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

    /**
     * Проверяет, должен ли энергетический порт
     * предоставлять внешнюю capability.
     *
     * <p>Порт считается предоставляемым, если его
     * актуальная политика разрешает вставку
     * или извлечение энергии.</p>
     *
     * <p>Использует внутреннюю доступность порта,
     * определяемую энергетической политикой.</p>
     *
     * @param portId логический идентификатор порта
     * @return true, если порт предоставляет
     * энергетическую capability
     */
    private boolean isEnergyPortExposed(
        @NonNull EnergyPortId portId
    )
    {
        return this.portPolicy.allowsInsert(portId) || this.portPolicy.allowsExtract(portId);
    }

    /**
     * Проверяет актуальность ранее созданной физической
     * привязки энергетического порта.
     *
     * <p>Привязка считается действительной при соблюдении
     * всех следующих условий:</p>
     *
     * <ul>
     *     <li>серверная энергетическая подсистема готова
     *     к внешнему взаимодействию;</li>
     *     <li>привязка является текущим экземпляром,
     *     зарегистрированным для логического порта;</li>
     *     <li>владелец энергетической подсистемы
     *     по-прежнему присутствует в игровом мире;</li>
     *     <li>актуальная мировая точка подключения
     *     совпадает с сохранённой точкой привязки;</li>
     *     <li>физический endpoint присутствует
     *     и соответствует требованиям владельца.</li>
     * </ul>
     *
     * <p>Не проверяет текущий режим порта, готовность
     * конструкции и доступность операций передачи.</p>
     *
     * <p>Временно отключённый или недоступный порт
     * может сохранять действительную физическую
     * привязку. Допустимость конкретных операций
     * определяется актуальной политикой порта.</p>
     *
     * <p>Проверка не изменяет состояние подсистемы,
     * не создаёт новые привязки и не инициирует
     * загрузку чанков.</p>
     *
     * @param binding проверяемая физическая привязка
     * @return true, если привязка остаётся действительной
     * @throws NullPointerException если binding равен null
     */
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

    /**
     * Создаёт неизменяемую карту логических обработчиков
     * объявленных энергетических портов.
     *
     * <p>Каждый обработчик связывается с соответствующим
     * логическим идентификатором, общей политикой
     * и переданными операциями передачи энергии.</p>
     *
     * <p>Не создаёт физические привязки и не изменяет
     * состояние runtime.</p>
     *
     * @param operations операции передачи энергии
     * @return неизменяемая карта логических обработчиков
     */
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

    /**
     * Формирует актуальный снимок предоставляемых
     * энергетических портов.
     *
     * <p>Включает мировые точки всех объявленных портов,
     * политика которых разрешает вставку или извлечение
     * энергии.</p>
     *
     * <p>При неподготовленной энергетической подсистеме
     * возвращает пустой снимок.</p>
     *
     * <p>Не требует открытого общего runtime,
     * не создаёт физические привязки и не изменяет
     * ранее сохранённый снимок.</p>
     *
     * @return неизменяемая карта предоставляемых
     * энергетических портов и их мировых точек
     * @throws IllegalStateException если предоставляемый
     *                               порт не разрешается
     *                               в мировую точку
     *                               подключения
     */
    private @NonNull @Unmodifiable Map<EnergyPortId, WorldPortPoint> collectExposedEnergyPorts() {
        if (!this.isRuntimePrepared()) {
            return Collections.emptyMap();
        }

        Map<EnergyPortId, WorldPortPoint> points = new HashMap<>();

        for (EnergyPortId portId : this.portRules.portIds()) {
            if (!this.isEnergyPortExposed(portId)) {
                continue;
            }

            WorldPortPoint worldPoint =
                this.resolvePort(portId).orElseThrow(() -> new IllegalStateException(
                    "Unable to resolve world point for energy port: " + portId));

            points.put(portId, worldPoint);
        }

        return Map.copyOf(points);
    }

    /**
     * Возвращает существующий или создаёт новый физический
     * обработчик указанной точки подключения.
     *
     * <p>При наличии текущей привязки с совпадающей
     * мировой точкой возвращает существующий обработчик.</p>
     *
     * <p>В противном случае создаёт новую привязку
     * на основании логического обработчика порта
     * и регистрирует её как текущую.</p>
     *
     * <p>Замена записи окончательно отзывает предыдущую
     * физическую привязку соответствующего порта.</p>
     *
     * <p>Не пересоздаёт логические обработчики
     * и энергетическое хранилище.</p>
     *
     * <p>Предназначен для использования после проверки
     * допустимости предоставления capability.</p>
     *
     * @param portId     логический идентификатор порта
     * @param worldPoint мировая точка подключения
     * @return физический энергетический обработчик
     * @throws NullPointerException  если любой аргумент
     *                               равен null
     * @throws IllegalStateException если операции портов
     *                               не привязаны или
     *                               логический обработчик
     *                               отсутствует
     */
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

    /**
     * Регистрирует изменения предоставляемых
     * энергетических портов.
     *
     * <p>Сравнивает предыдущий и текущий снимки
     * по логическим идентификаторам объявленных портов.</p>
     *
     * <p>Регистрирует инвалидацию capabilities
     * и уведомление соседних блоков для предыдущих
     * позиций исчезнувших портов, текущих позиций
     * появившихся портов, а также предыдущих
     * и текущих позиций перемещённых точек подключения.</p>
     *
     * <p>Изменением мировой точки считается изменение
     * мировой позиции или внешней стороны порта.</p>
     *
     * <p>Обход выполняется в порядке объявления портов.
     * Предыдущая позиция регистрируется раньше текущей.</p>
     *
     * <p>Не изменяет переданные снимки и не публикует
     * накопленные ресурсные изменения самостоятельно.</p>
     *
     * @param previous предыдущий снимок портов
     * @param current  текущий снимок портов
     * @param changes  накопитель изменений
     *                 ресурсной инфраструктуры
     * @throws NullPointerException если хотя бы один
     *                              аргумент равен null
     */
    private void collectEnergyPortChanges(
        @NonNull Map<EnergyPortId, WorldPortPoint> previous,
        @NonNull Map<EnergyPortId, WorldPortPoint> current,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(previous, "previous cannot be null");
        Objects.requireNonNull(current, "current cannot be null");
        Objects.requireNonNull(changes, "changes cannot be null");

        for (EnergyPortId portId : this.portRules.portIds()) {
            WorldPortPoint previousPoint = previous.get(portId);
            WorldPortPoint currentPoint = current.get(portId);

            if (Objects.equals(previousPoint, currentPoint)) {
                continue;
            }

            if (previousPoint != null) {
                changes.addCapabilityChange(previousPoint.worldPos());
                changes.addNeighborChange(previousPoint.worldPos());
            }

            if (currentPoint != null) {
                changes.addCapabilityChange(currentPoint.worldPos());
                changes.addNeighborChange(currentPoint.worldPos());
            }
        }
    }

    /**
     * Координирует обязательные и дополнительные реакции
     * на фактическое изменение режима энергетического порта.
     *
     * <p>Последовательно маркирует сохраняемое состояние
     * механизма изменённым, согласовывает специализированные
     * контроллеры передачи и предоставляемые порты,
     * публикует накопленные ресурсные изменения,
     * после чего уведомляет владельца об изменении
     * конфигурации.</p>
     *
     * <p>Не отзывает физическую привязку порта только
     * по причине изменения его логического режима.</p>
     *
     * <p>Инвалидация capabilities определяется фактическим
     * изменением предоставления энергетических портов.</p>
     *
     * <p>Дополнительно регистрирует уведомление соседних
     * блоков для актуальной предоставляемой точки
     * изменённого порта, даже если его мировая
     * позиция и внешняя сторона не изменились.</p>
     *
     * <p>Используется в качестве callback изменяемой
     * конфигурации энергетических портов.</p>
     *
     * @param portId идентификатор изменённого порта
     * @throws NullPointerException если portId равен null
     */
    private void handleEnergyPortConfigurationChanged(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        this.context.markDirty().run();
        this.synchronizeTransferPorts.run();

        MachineResourceChanges changes = new MachineResourceChanges();

        this.synchronizeExposedEnergyPorts(Collections.emptySet(), changes);

        WorldPortPoint currentPoint = this.exposedPorts.get(portId);
        if (currentPoint != null) {
            changes.addNeighborChange(currentPoint.worldPos());
        }

        if (!changes.isEmpty()) {
            this.context.resourceChangesPublisher().accept(changes);
        }

        this.onConfigurationChanged.accept(portId);
    }

    /**
     * Координирует обязательные и дополнительные реакции
     * на фактическое изменение энергетического запаса.
     *
     * <p>Сначала маркирует состояние механизма изменённым
     * посредством контекста жизненного цикла, после чего
     * вызывает специализированный обработчик изменения
     * энергетического запаса.</p>
     *
     * <p>Используется в качестве callback общего
     * энергетического компонента.</p>
     */
    private void handleEnergyChanged() {
        this.context.markDirty().run();
        this.onEnergyChanged.run();
    }

    /**
     * Отзывает физические привязки энергетических портов,
     * мировые точки подключения которых изменились.
     *
     * <p>Повторно разрешает каждый связанный логический
     * порт в актуальную мировую точку подключения.</p>
     *
     * <p>Удаляет привязку, если мировая точка отсутствует
     * или отличается от сохранённой по позиции
     * либо внешней стороне.</p>
     *
     * <p>Сохраняет привязки неизменившихся точек
     * независимо от текущего режима и доступности порта.</p>
     *
     * <p>Отозванные привязки не восстанавливают
     * действительность при последующем возвращении
     * порта в прежнюю мировую точку.</p>
     *
     * <p>Не создаёт новые привязки и самостоятельно
     * не инвалидирует capabilities.</p>
     */
    private void revokeMovedEnergyEndpointBindings() {
        this.endpointBindings.entrySet().removeIf(entry -> {
            EnergyPortId portId = entry.getKey();
            EnergyEndpointBinding binding = entry.getValue();

            Optional<WorldPortPoint> currentPoint = this.resolvePort(portId);

            return currentPoint.filter(binding.worldPoint::equals).isEmpty();
        });
    }

    /**
     * Согласовывает снимок предоставляемых
     * энергетических портов.
     *
     * <p>При подготовленной энергетической подсистеме
     * формирует актуальный снимок предоставляемых портов
     * и регистрирует ресурсные изменения относительно
     * предыдущего снимка.</p>
     *
     * <p>Дополнительно регистрирует мировые позиции,
     * требующие инвалидации capabilities независимо
     * от изменения снимка предоставляемых портов.
     * Эти позиции сами по себе не требуют уведомления
     * соседних блоков.</p>
     *
     * <p>После успешной регистрации изменений сохраняет
     * актуальный снимок предоставляемых портов.</p>
     *
     * <p>Не требует открытого общего runtime
     * и не публикует накопленные ресурсные
     * изменения самостоятельно.</p>
     *
     * @param additionalCapabilityPositions дополнительные
     *                                      мировые позиции
     *                                      для инвалидации
     *                                      capabilities
     * @param changes                       накопитель изменений
     *                                      ресурсной инфраструктуры
     * @throws NullPointerException если хотя бы один
     *                              аргумент равен null
     */
    private void synchronizeExposedEnergyPorts(
        @NonNull Set<BlockPos> additionalCapabilityPositions,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(
            additionalCapabilityPositions,
            "additionalCapabilityPositions cannot be null"
        );
        Objects.requireNonNull(changes, "changes cannot be null");

        if (!isRuntimePrepared()) {
            return;
        }

        Map<EnergyPortId, WorldPortPoint> current = this.collectExposedEnergyPorts();
        this.collectEnergyPortChanges(this.exposedPorts, current, changes);
        additionalCapabilityPositions.forEach(changes::addCapabilityChange);

        this.exposedPorts = current;
    }

    /**
     * Согласовывает предоставляемые энергетические порты
     * при обычном ресурсном событии.
     *
     * <p>Создаёт локальный накопитель изменений
     * ресурсной инфраструктуры и выполняет согласование
     * посредством общего алгоритма сравнения снимков.</p>
     *
     * <p>После успешного согласования публикует
     * непустой набор накопленных изменений через
     * контекст жизненного цикла механизма.</p>
     *
     * <p>Актуальный снимок предоставляемых портов
     * сохраняется до публикации ресурсных изменений.
     * При ошибке публикации снимок не откатывается.</p>
     *
     * <p>Предназначен для обычных ресурсных событий
     * вне операций жизненного цикла механизма.</p>
     *
     * @param additionalCapabilityPositions дополнительные
     *                                      мировые позиции
     *                                      для инвалидации
     *                                      capabilities
     * @throws NullPointerException если
     *                              additionalCapabilityPositions
     *                              равен null
     */
    private void synchronizeExposedEnergyPorts(
        @NonNull Set<BlockPos> additionalCapabilityPositions
    )
    {
        Objects.requireNonNull(
            additionalCapabilityPositions,
            "additionalCapabilityPositions cannot be null"
        );
        MachineResourceChanges changes = new MachineResourceChanges();

        this.synchronizeExposedEnergyPorts(additionalCapabilityPositions, changes);

        if (changes.isEmpty()) {
            return;
        }

        this.context.resourceChangesPublisher().accept(changes);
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

    /**
     * Проверяет соответствие логических идентификаторов
     * энергетических портов в правилах и топологии.
     *
     * <p>Множества идентификаторов должны полностью
     * совпадать независимо от порядка их объявления.</p>
     *
     * @param portRules    правила энергетических портов
     * @param portTopology топология энергетических портов
     * @throws NullPointerException     если любой аргумент
     *                                  равен null
     * @throws IllegalArgumentException если множества
     *                                  идентификаторов
     *                                  не совпадают
     */
    private static void validatePortIds(
        @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules,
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

    /**
     * Проверяет допустимые режимы энергетических портов
     * при сборке энергетического участника.
     *
     * <p>Каждый порт изменяемой конфигурации должен
     * поддерживать режим {@link EnergyPortMode#DISABLED},
     * используемый для отключения порта и безопасного
     * восстановления повреждённых сохранённых настроек.</p>
     *
     * <p>Для фиксированной конфигурации дополнительная
     * проверка допустимых режимов не выполняется.</p>
     *
     * @param portRules правила энергетических портов
     * @throws IllegalArgumentException если изменяемый
     *                                  порт не поддерживает
     *                                  режим DISABLED
     */
    private static void validateAllowedPortModes(
        @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules
    )
    {
        if (portRules.configurationType() == PortRules.ConfigurationType.FIXED) {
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
