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
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortMode;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortOperations;
import ru.greatdragonx.astralspace.common.energy.runtime.EnergyRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.blockentities.AbstractMachineBlockEntity;
import ru.greatdragonx.astralspace.common.machine.port.PortPoint;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;
import ru.greatdragonx.astralspace.common.machine.port.PortTopology;

import java.util.Collections;
import java.util.Objects;
import java.util.Optional;

/**
 * Базовая блок-сущность механизма с общей
 * энергетической подсистемой.
 *
 * <p>Владеет единственным энергетическим участником,
 * зарегистрированным в общем координаторе
 * жизненного цикла механизма.</p>
 *
 * <p>Предоставляет общий API для работы с энергетическим
 * запасом, конфигурацией портов, физическими обработчиками
 * и сериализуемым энергетическим состоянием.</p>
 *
 * <p>Делегирует управление энергетической инфраструктурой
 * участнику {@link EnergyRuntimeParticipant}.</p>
 *
 * <p>Не определяет способ производства, потребления
 * или распределения энергии. Специализированные
 * механизмы самостоятельно создают необходимые
 * контроллеры и привязывают операции передачи энергии.</p>
 *
 * @see AbstractMachineBlockEntity
 * @see EnergyRuntimeParticipant
 */
public abstract class AbstractEnergyMachineBlockEntity extends AbstractMachineBlockEntity {
    private final EnergyRuntimeParticipant energyParticipant;

    /**
     * Создаёт энергетический механизм без внешних
     * энергетических портов.
     *
     * <p>Использует пустые фиксированные правила
     * и пустую топологию энергетических портов.</p>
     *
     * <p>Не требует последующей привязки операций
     * внешней передачи энергии.</p>
     *
     * @param type           тип блок-сущности
     * @param pos            мировая позиция механизма
     * @param blockState     начальное состояние блока
     * @param energyCapacity ёмкость энергетического
     *                       хранилища
     * @throws IllegalArgumentException если ёмкость
     *                                  неположительна
     * @throws NullPointerException     если обязательный
     *                                  ссылочный аргумент
     *                                  равен null
     */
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
            new PortRules<>(PortRules.ConfigurationType.FIXED, Collections.emptyList()),
            new PortTopology<>(Collections.emptyList())
        );
    }

    /**
     * Создаёт энергетический механизм с указанной
     * ёмкостью, правилами и топологией портов.
     *
     * <p>Создаёт единственный энергетический участник,
     * связывает его с контекстом жизненного цикла
     * и точками расширения владельца.</p>
     *
     * <p>Регистрирует участника независимо от наличия
     * объявленных энергетических портов.</p>
     *
     * <p>При наличии внешних портов наследник должен
     * привязать операции передачи энергии до открытия
     * общего runtime механизма.</p>
     *
     * <p>Не открывает энергетическую подсистему
     * и не вызывает специализированные hooks.</p>
     *
     * @param type           тип блок-сущности
     * @param pos            мировая позиция механизма
     * @param blockState     начальное состояние блока
     * @param energyCapacity ёмкость энергетического
     *                       хранилища
     * @param portRules      правила энергетических портов
     * @param portTopology   физическая топология портов
     * @throws NullPointerException     если обязательный
     *                                  ссылочный аргумент
     *                                  равен null
     * @throws IllegalArgumentException если ёмкость,
     *                                  правила или топология
     *                                  не соответствуют
     *                                  энергетическому контракту
     * @see #bindEnergyPortOperations(EnergyPortOperations)
     */
    protected AbstractEnergyMachineBlockEntity(
        @NonNull BlockEntityType<?> type,
        @NonNull BlockPos pos,
        @NonNull BlockState blockState,
        long energyCapacity,
        @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules,
        @NonNull PortTopology<EnergyPortId> portTopology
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

    /**
     * Возвращает текущее количество накопленной энергии.
     *
     * <p>Не требует открытого серверного runtime.
     * Внутри незавершённой транзакции может возвращать
     * предварительное значение энергетического запаса.</p>
     *
     * @return текущее количество энергии
     */
    public final long getStoredEnergy() {
        return this.getEnergyComponent().getStoredEnergy();
    }

    /**
     * Возвращает максимальную ёмкость общего
     * энергетического хранилища механизма.
     *
     * <p>Ёмкость определяется при конструировании
     * и не изменяется в течение жизни блок-сущности.</p>
     *
     * @return максимальная ёмкость хранилища
     */
    public final long getEnergyCapacity() {
        return this.getEnergyComponent().getCapacity();
    }

    /**
     * Возвращает текущий логический режим
     * указанного энергетического порта.
     *
     * <p>Не требует готовности серверной подсистемы
     * и не учитывает физическую доступность порта.</p>
     *
     * @param portId логический идентификатор порта
     * @return текущий режим либо DISABLED
     * для неизвестного порта
     * @throws NullPointerException если portId равен null
     * @see EnergyRuntimeParticipant#getPortMode(EnergyPortId)
     */
    public final @NonNull EnergyPortMode getEnergyPortMode(@NonNull EnergyPortId portId) {
        return this.energyParticipant.getPortMode(portId);
    }

    /**
     * Возвращает внешний энергетический обработчик
     * указанной стороны блока-владельца.
     *
     * @param side запрашиваемая сторона блока;
     *             null для запроса без стороны
     * @return физический энергетический обработчик
     * либо null, если capability не предоставляется
     * @see #getEnergyHandlerAt(BlockPos, Direction)
     */
    public final @Nullable EnergyHandler getEnergyHandlerForSide(@Nullable Direction side) {
        return this.energyParticipant.getHandlerForSide(side);
    }

    /**
     * Возвращает внешний энергетический обработчик
     * указанной мировой точки подключения.
     *
     * <p>Предоставление обработчика определяется
     * готовностью энергетического runtime, топологией
     * и актуальной политикой соответствующего порта.</p>
     *
     * <p>Возвращает физический обработчик,
     * не раскрывая логическую инфраструктуру порта.</p>
     *
     * @param worldPos мировая позиция подключения
     * @param side     запрашиваемая внешняя сторона;
     *                 null для запроса без стороны
     * @return физический энергетический обработчик
     * либо null, если capability не предоставляется
     * @throws NullPointerException  если worldPos равен null
     * @throws IllegalStateException если отсутствует
     *                               обязательный логический
     *                               обработчик порта
     * @see EnergyRuntimeParticipant#getHandlerAt(
     *BlockPos, Direction)
     */
    public final @Nullable EnergyHandler getEnergyHandlerAt(
        @NonNull BlockPos worldPos,
        @Nullable Direction side
    )
    {
        return this.energyParticipant.getHandlerAt(worldPos, side);
    }

    /**
     * Изменяет логический режим энергетического порта.
     *
     * <p>Допускается только при готовом серверном
     * энергетическом runtime и изменяемой конфигурации.</p>
     *
     * <p>При фактическом изменении режима энергетический
     * участник выполняет необходимые согласования
     * и уведомления владельца.</p>
     *
     * <p>Должен вызываться вне незавершённых
     * энергетических транзакций.</p>
     *
     * @param portId  логический идентификатор порта
     * @param newMode новый режим порта
     * @return true, если режим фактически изменён
     * @throws NullPointerException если любой аргумент
     *                              равен null
     * @see EnergyRuntimeParticipant#changePortMode(
     *EnergyPortId, EnergyPortMode)
     */
    public final boolean changeEnergyPortMode(
        @NonNull EnergyPortId portId,
        @NonNull EnergyPortMode newMode
    )
    {
        return this.energyParticipant.changePortMode(portId, newMode);
    }

    /**
     * Возвращает общий энергетический компонент механизма.
     *
     * <p>Предназначен для создания специализированных
     * контроллеров и выполнения внутренних энергетических
     * операций механизма.</p>
     *
     * @return единственный энергетический компонент
     */
    protected final @NonNull EnergyComponent getEnergyComponent() {
        return this.energyParticipant.getEnergyComponent();
    }

    /**
     * Возвращает общую политику энергетических портов.
     *
     * <p>Используется специализированными контроллерами
     * для проверки актуальных разрешений передачи энергии.</p>
     *
     * @return политика энергетических портов
     */
    protected final @NonNull PortPolicy<EnergyPortId, EnergyPortMode> getEnergyPortPolicy() {
        return this.energyParticipant.getPortPolicy();
    }

    /**
     * Возвращает неизменяемые правила энергетических портов.
     *
     * @return правила энергетических портов механизма
     */
    protected final @NonNull PortRules<EnergyPortId, EnergyPortMode> getEnergyPortRules() {
        return this.energyParticipant.getPortRules();
    }

    /**
     * Возвращает физическую топологию энергетических портов.
     *
     * @return топология энергетических портов механизма
     */
    protected final @NonNull PortTopology<EnergyPortId> getEnergyPortTopology() {
        return this.energyParticipant.getPortTopology();
    }

    /**
     * Проверяет готовность энергетической подсистемы
     * к внешнему серверному взаимодействию.
     *
     * <p>Не определяет готовность конструкции,
     * доступность конкретного порта или возможность
     * выполнения специализированного рабочего процесса.</p>
     *
     * @return true, если энергетический runtime готов
     * @see EnergyRuntimeParticipant#isRuntimeReady()
     */
    protected final boolean isEnergyRuntimeReady() {
        return this.energyParticipant.isRuntimeReady();
    }

    /**
     * Разрешает логический идентификатор энергетического
     * порта в актуальную мировую точку подключения.
     *
     * <p>Не требует открытого runtime и не проверяет
     * текущий режим или доступность порта.</p>
     *
     * @param portId логический идентификатор порта
     * @return мировая точка подключения либо пустой Optional,
     * если порт отсутствует в топологии
     * @throws NullPointerException если portId равен null
     * @see EnergyRuntimeParticipant#resolvePort(EnergyPortId)
     */
    protected final @NonNull Optional<WorldPortPoint> resolveEnergyPort(@NonNull EnergyPortId portId) {
        return this.energyParticipant.resolvePort(portId);
    }

    /**
     * Однократно привязывает специализированные операции
     * передачи энергии к объявленным портам механизма.
     *
     * <p>Должен вызываться после создания необходимых
     * контроллеров передачи и до открытия runtime.</p>
     *
     * <p>Для механизма без внешних энергетических
     * портов привязка не требуется и не допускается.</p>
     *
     * @param operations операции передачи энергии
     * @throws NullPointerException  если operations равен null
     * @throws IllegalStateException если порты не объявлены
     *                               или операции уже привязаны
     * @see EnergyRuntimeParticipant#bindPortOperations(
     *EnergyPortOperations)
     */
    protected final void bindEnergyPortOperations(@NonNull EnergyPortOperations operations) {
        this.energyParticipant.bindPortOperations(operations);
    }

    /**
     * Уведомляет энергетический участник об изменении
     * готовности конструкции или физической доступности
     * энергетических портов.
     *
     * <p>Не означает окончательный отзыв физических
     * привязок соответствующих портов.</p>
     *
     * <p>Должен вызываться вне незавершённых
     * энергетических транзакций.</p>
     *
     * @see EnergyRuntimeParticipant#onPortAvailabilityChanged()
     */
    protected final void onEnergyPortAvailabilityChanged() {
        this.energyParticipant.onPortAvailabilityChanged();
    }

    /**
     * Уведомляет энергетический участник об изменении
     * физической идентичности указанного порта.
     *
     * <p>Используется для окончательного отзыва прежней
     * физической привязки, включая замену endpoint
     * без изменения мировой точки подключения.</p>
     *
     * <p>Должен вызываться вне незавершённых
     * энергетических транзакций.</p>
     *
     * @param portId логический идентификатор порта
     * @throws NullPointerException если portId равен null
     * @see EnergyRuntimeParticipant#onPortEndpointChanged(
     *EnergyPortId)
     */
    protected final void onEnergyPortEndpointChanged(@NonNull EnergyPortId portId) {
        this.energyParticipant.onPortEndpointChanged(portId);
    }

    /**
     * Возвращает текущее игровое время серверного мира.
     *
     * <p>Предназначен для специализированных контроллеров,
     * использующих игровой тик для ограничения передачи
     * энергии и ведения статистики.</p>
     *
     * <p>Не допускает обращения к игровому времени
     * при неготовой энергетической подсистеме.</p>
     *
     * @return текущее игровое время
     * @throws IllegalStateException если энергетический
     *                               runtime не готов
     */
    protected final long getCurrentGameTime() {
        if (!isEnergyRuntimeReady()) {
            throw new IllegalStateException("Energy runtime is not ready");
        }
        return Objects.requireNonNull(this.level, "level cannot be null").getGameTime();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Дополнительно проверяет обязательные зависимости
     * энергетического участника, включая наличие
     * привязанных операций объявленных портов.</p>
     *
     * <p>Наследники, добавляющие собственные обязательные
     * зависимости, должны вызывать родительскую реализацию.</p>
     *
     * @throws IllegalStateException если необходимые операции
     *                               передачи энергии
     *                               не были привязаны
     */
    @Override
    protected void validateRuntimeDependencies() {
        super.validateRuntimeDependencies();
        this.energyParticipant.validateRuntimeDependencies();
    }

    /**
     * {@inheritDoc}
     *
     * <p>После сохранения родительского состояния
     * делегирует энергетическому участнику сохранение
     * энергетического запаса и настроек портов.</p>
     *
     * <p>Не сохраняет временное состояние энергетического
     * runtime, логические обработчики и физические привязки.</p>
     *
     * @throws NullPointerException если output равен null
     * @see EnergyRuntimeParticipant#save(ValueOutput)
     */
    @Override
    protected void saveAdditional(
        @NonNull ValueOutput output
    )
    {
        Objects.requireNonNull(output, "output cannot be null");
        super.saveAdditional(output);

        this.energyParticipant.save(output);
    }

    /**
     * {@inheritDoc}
     *
     * <p>После восстановления родительского состояния
     * делегирует энергетическому участнику тихое
     * восстановление энергетического запаса
     * и настроек портов.</p>
     *
     * <p>Не открывает runtime, не запускает согласование
     * контроллеров и не инвалидирует capabilities.</p>
     *
     * <p>Восстановление должно выполняться вне
     * незавершённых энергетических транзакций.
     * Горячее восстановление работающего серверного
     * контура не поддерживается.</p>
     *
     * @throws NullPointerException если input равен null
     * @see EnergyRuntimeParticipant#load(ValueInput)
     */
    @Override
    protected void loadAdditional(
        @NonNull ValueInput input
    )
    {
        Objects.requireNonNull(input, "input cannot be null");
        super.loadAdditional(input);

        this.energyParticipant.load(input);
    }

    /**
     * Определяет готовность конструкции механизма.
     *
     * <p>Базовая реализация предназначена для одноблочных
     * механизмов и всегда возвращает true.</p>
     *
     * <p>Не определяет готовность общего runtime,
     * наличие энергии или возможность выполнения
     * специализированного рабочего процесса.</p>
     *
     * <p>При изменении готовности конструкции наследник
     * должен уведомить энергетическую подсистему
     * посредством {@link #onEnergyPortAvailabilityChanged()}.</p>
     *
     * <p>Проверка должна выполняться без побочных эффектов
     * и принудительной загрузки чанков.</p>
     *
     * @return true, если конструкция готова
     */
    protected boolean isStructureReady() {
        return true;
    }

    /**
     * Определяет физическую доступность точки
     * энергетического порта.
     *
     * <p>Базовая реализация поддерживает только точки,
     * расположенные непосредственно в блоке-владельце,
     * с нулевым локальным смещением.</p>
     *
     * <p>Многоблочные механизмы могут переопределить
     * метод для поддержки удалённых точек подключения.</p>
     *
     * <p>Не определяет физическую идентичность endpoint
     * и не учитывает текущий логический режим порта.</p>
     *
     * <p>Проверка должна выполняться без изменения состояния
     * и принудительной загрузки чанков.</p>
     *
     * @param point локальная точка энергетического порта
     * @return true, если точка физически доступна
     * @throws NullPointerException если point равен null
     */
    protected boolean isEnergyPortPhysicallyAvailable(@NonNull PortPoint<EnergyPortId> point) {
        Objects.requireNonNull(point, "point cannot be null");
        return point.localOffset().equals(BlockPos.ZERO);
    }

    /**
     * Проверяет физическое присутствие актуального
     * endpoint энергетического порта.
     *
     * <p>Базовая реализация поддерживает только точки
     * подключения, расположенные в мировой позиции
     * блок-сущности владельца.</p>
     *
     * <p>Присутствие самого владельца в игровом мире,
     * актуальность мировой точки подключения
     * и идентичность привязки дополнительно проверяются
     * энергетическим участником.</p>
     *
     * <p>Многоблочные механизмы должны переопределить
     * метод для проверки физического присутствия
     * удалённого endpoint и его принадлежности
     * текущей конструкции.</p>
     *
     * <p>Не проверяет логический режим порта, готовность
     * конструкции или доступность передачи энергии.
     * Временная недоступность порта сама по себе
     * не означает потерю его физической идентичности.</p>
     *
     * <p>Проверка должна выполняться без побочных эффектов,
     * сканирования конструкции и принудительной
     * загрузки чанков.</p>
     *
     * @param portId     логический идентификатор порта
     * @param worldPoint актуальная мировая точка подключения
     * @return true, если физический endpoint присутствует
     * @throws NullPointerException если любой аргумент
     *                              равен null
     */
    protected boolean isEnergyEndpointPresent(
        @NonNull EnergyPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
        return this.getBlockPos().equals(worldPoint.worldPos());
    }

    /**
     * Уведомляет наследника о фактическом изменении
     * режима энергетического порта.
     *
     * <p>Вызывается после изменения конфигурации,
     * обязательной dirty-маркировки, согласования
     * контроллеров передачи и предоставляемых портов.</p>
     *
     * <p>Может использоваться для обновления
     * специализированного состояния, визуального
     * представления и клиентской синхронизации.</p>
     *
     * <p>Не вызывается при отклонённом изменении,
     * повторной установке текущего режима
     * или тихом восстановлении сохранённых настроек.</p>
     *
     * <p>Базовая реализация не выполняет
     * дополнительных операций.</p>
     *
     * @param portId идентификатор изменённого порта
     */
    protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId) {
        // Implementation in child
    }

    /**
     * Согласовывает специализированные контроллеры
     * передачи энергии с актуальным состоянием портов.
     *
     * <p>Вызывается энергетическим участником при открытии,
     * закрытии, изменении ориентации механизма
     * и соответствующих ресурсных событиях.</p>
     *
     * <p>Не должен требовать открытого общего runtime,
     * поскольку может вызываться на промежуточных
     * этапах жизненного цикла механизма.</p>
     *
     * <p>Должен учитывать актуальную политику портов.
     * После закрытия энергетической подсистемы
     * внешние порты должны считаться недоступными.</p>
     *
     * <p>Не должен выполнять фактическую передачу энергии,
     * изменять энергетический запас, конфигурацию портов
     * или самостоятельно инвалидировать capabilities.</p>
     *
     * <p>Базовая реализация не выполняет
     * дополнительных операций.</p>
     */
    protected void synchronizeEnergyTransferPorts() {
        // Implementation in child
    }

    /**
     * Уведомляет наследника о фактическом изменении
     * энергетического запаса механизма.
     *
     * <p>Вызывается после обязательной маркировки
     * сохраняемого состояния механизма изменённым.</p>
     *
     * <p>При транзакционном изменении вызывается
     * после подтверждения корневой транзакции,
     * если итоговый запас отличается от исходного.</p>
     *
     * <p>Не вызывается при откате транзакции
     * и тихом восстановлении сохранённого состояния.</p>
     *
     * <p>Наследники могут использовать метод для обновления
     * специализированного состояния и визуального
     * представления механизма.</p>
     *
     * <p>Не должен рекурсивно изменять энергетический запас.
     * При обращении к миру наследник самостоятельно
     * проверяет готовность необходимого контекста.</p>
     *
     * <p>Базовая реализация не выполняет
     * дополнительных операций.</p>
     */
    protected void onEnergyChanged() {
        // Implementation in child
    }
}
