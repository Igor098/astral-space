package ru.greatdragonx.astralspace.common.fluid.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.fluid.port.*;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.MachineFluidStorage;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.port.PortConfiguration;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicyFactory;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Самостоятельный участник жизненного цикла
 * жидкостной подсистемы механизма.
 *
 * <p>Объединяет внутреннее жидкостное хранилище,
 * правила и конфигурацию портов, физическую
 * топологию, маршрутизацию и логические
 * обработчики жидкостных портов.</p>
 *
 * <p>Управляет созданием, переиспользованием
 * и отзывом физических привязок, предоставляемых
 * внешним потребителям жидкостных ресурсов.</p>
 *
 * <p>Разделяет внутреннюю готовность жидкостной
 * подсистемы и возможность внешнего доступа
 * в соответствии с общим жизненным циклом
 * механизма.</p>
 *
 * <p>Формирует снимок предоставляемых портов
 * и регистрирует изменения их предоставления
 * и условий внешнего подключения.
 * В рамках lifecycle-операций передаёт изменения
 * общему координатору, а при обычных ресурсных
 * событиях публикует их посредством контекста
 * жизненного цикла.</p>
 *
 * <p>Сохраняет и восстанавливает сериализуемое
 * состояние жидкостной подсистемы, включая
 * содержимое внутреннего жидкостного хранилища
 * и конфигурацию жидкостных портов.</p>
 *
 * <p>Не управляет общим жизненным циклом механизма,
 * не публикует накопленные ресурсные изменения
 * самостоятельно в рамках lifecycle-операций
 * и не зависит от других ресурсных подсистем.</p>
 *
 * @see MachineRuntimeParticipant
 * @see MachineRuntimeContext
 * @see MachineFluidStorage
 * @see FluidPortHandler
 * @see FluidEndpointHandler
 * @see MachineResourceChanges
 */
public final class FluidRuntimeParticipant implements MachineRuntimeParticipant {
    private static final String FLUID_STORAGE_KEY = "fluid_storage";
    private static final String FLUID_PORTS_KEY = "fluid_ports";

    private final MachineRuntimeContext context;
    private final MachineFluidStorage storage;
    private final PortRules<FluidPortId, FluidPortMode> portRules;
    private final FluidPortTopology portTopology;
    private final FluidPortRouting portRouting;
    private final PortPolicy<FluidPortId, FluidPortMode> portPolicy;
    private final @Nullable PortConfiguration<FluidPortId, FluidPortMode> portConfiguration;
    private final Map<FluidPortId, FluidPortHandler> portHandlers;

    private final BooleanSupplier structureReady;
    private final Predicate<FluidPortPoint> portPhysicallyAvailable;
    private final BiPredicate<FluidPortId, WorldPortPoint> endpointPresent;
    private final Consumer<FluidPortId> onConfigurationChanged;

    private final Map<FluidPortId, FluidEndpointBinding> endpointBindings = new HashMap<>();

    private Map<FluidPortId, WorldPortPoint> exposedPorts = Map.of();
    private boolean runtimePrepared = false;

    /**
     * Представляет конкретную физическую привязку
     * логического жидкостного порта.
     *
     * <p>Связывает стабильный идентификатор порта,
     * мировую точку подключения и внешний
     * жидкостный обработчик.</p>
     *
     * <p>Действительность привязки определяется
     * не только её геометрией, но и идентичностью
     * объекта в карте зарегистрированных привязок
     * жидкостного участника.</p>
     *
     * <p>Удаление или замена зарегистрированной
     * привязки необратимо отзывает связанный
     * с ней внешний обработчик.</p>
     */
    private final class FluidEndpointBinding {
        /**
         * Стабильный идентификатор логического
         * жидкостного порта.
         */
        private final FluidPortId portId;
        /**
         * Мировая позиция и внешняя сторона порта,
         * к которым относится данная физическая привязка.
         */
        private final WorldPortPoint worldPoint;
        /**
         * Внешний жидкостный обработчик,
         * проверяющий актуальность данной привязки
         * перед делегированием операций c жидкостями.
         */
        private final FluidEndpointHandler handler;

        /**
         * Создаёт физическую привязку
         * жидкостного порта.
         *
         * <p>Формирует внешний обработчик, делегирующий
         * операции с жидкостями логическому обработчику
         * порта после проверки актуальности
         * создаваемой привязки.</p>
         *
         * <p>Создание объекта самостоятельно
         * не регистрирует привязку в карте владельца
         * и не делает её действительной.</p>
         *
         * @param portId     идентификатор жидкостного порта
         * @param worldPoint мировая точка подключения порта
         * @param delegate   логический жидкостный
         *                   обработчик порта
         * @throws NullPointerException если любой аргумент
         *                              равен {@code null}
         */
        private FluidEndpointBinding(
            @NonNull FluidPortId portId,
            @NonNull WorldPortPoint worldPoint,
            @NonNull FluidPortHandler delegate
        )
        {
            this.portId = Objects.requireNonNull(portId, "portId cannot be null");
            this.worldPoint = Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
            this.handler = new FluidEndpointHandler(
                delegate,
                () -> FluidRuntimeParticipant.this.isFluidEndpointValid(this)
            );
        }
    }

    /**
     * Создаёт самостоятельного участника жизненного цикла
     * жидкостной подсистемы механизма.
     *
     * <p>Проверяет соответствие логических идентификаторов
     * портов в правилах, топологии и маршрутизации,
     * а также допустимость режимов изменяемых портов.</p>
     *
     * <p>Создаёт внутреннее жидкостное хранилище
     * и маршрутизацию на основе одного неизменяемого
     * набора определений жидкостных резервуаров.</p>
     *
     * <p>Создаёт политику портов и соответствующую
     * ей конфигурацию через {@link PortPolicyFactory}.
     * Для фиксированной конфигурации изменяемое
     * состояние портов отсутствует.</p>
     *
     * <p>Для каждого объявленного жидкостного порта
     * создаётся один постоянный логический обработчик,
     * использующий общее жидкостное хранилище,
     * маршрутизацию и политику портов.</p>
     *
     * <p>Конструктор не открывает runtime,
     * не создаёт физические привязки,
     * не обращается к миру и не вызывает
     * переданные предикаты или callbacks.</p>
     *
     * @param context                 общий контекст
     *                                жизненного цикла механизма
     * @param tankDefinitions         определения внутренних
     *                                жидкостных резервуаров
     * @param portRules               правила жидкостных портов
     * @param portTopology            физическая топология
     *                                жидкостных портов
     * @param routes                  маршруты жидкостных портов
     * @param structureReady          источник текущей готовности
     *                                структуры механизма
     * @param portPhysicallyAvailable предикат физической
     *                                доступности локальной точки порта
     * @param endpointPresent         предикат физической принадлежности
     *                                мировой точки механизму
     * @param onConfigurationChanged  callback фактического изменения
     *                                режима жидкостного порта
     * @throws NullPointerException     если обязательная зависимость
     *                                  равна {@code null}
     * @throws IllegalArgumentException если правила, топология,
     *                                  определения резервуаров или маршруты
     *                                  не соответствуют требованиям
     *                                  жидкостной подсистемы
     */
    public FluidRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        @NonNull List<FluidTankDefinition> tankDefinitions,
        @NonNull PortRules<FluidPortId, FluidPortMode> portRules,
        @NonNull FluidPortTopology portTopology,
        @NonNull Map<FluidPortId, FluidPortRoute> routes,
        @NonNull BooleanSupplier structureReady,
        @NonNull Predicate<FluidPortPoint> portPhysicallyAvailable,
        @NonNull BiPredicate<FluidPortId, WorldPortPoint> endpointPresent,
        @NonNull Consumer<FluidPortId> onConfigurationChanged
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
        this.onConfigurationChanged = Objects.requireNonNull(
            onConfigurationChanged,
            "onConfigurationChanged cannot be null"
        );

        validatePortIds(portRules, portTopology);
        validateAllowedPortModes(portRules);
        this.portRules = portRules;
        this.portTopology = portTopology;

        List<FluidTankDefinition> definitions = List.copyOf(Objects.requireNonNull(
            tankDefinitions,
            "tankDefinitions cannot be null"
        ));
        this.storage = new MachineFluidStorage(definitions, this::handleFluidChanged);
        this.portRouting = new FluidPortRouting(
            Objects.requireNonNull(
                routes,
                "routes cannot be null"
        ), definitions, this.portRules
        );

        PortPolicyFactory.Result<FluidPortId, FluidPortMode> policyConfig =
            PortPolicyFactory.create(
                this.portRules,
                FluidPortMode.DISABLED,
                this::isFluidPortAvailable,
                this::handleFluidPortConfigurationChanged
            );
        this.portPolicy = policyConfig.policy();
        this.portConfiguration = policyConfig.configuration();

        this.portHandlers = this.createFluidPortHandlers();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Переводит жидкостную подсистему
     * в состояние внутренней готовности
     * и согласует снимок предоставляемых портов.</p>
     *
     * <p>Регистрирует ресурсные изменения
     * в переданном накопителе.</p>
     *
     * <p>Не требует открытого состояния общего
     * runtime механизма, поскольку вызывается
     * в процессе его открытия.</p>
     *
     * <p>Не создаёт физические привязки
     * непосредственно, не изменяет конфигурацию
     * портов и содержимое жидкостного хранилища.</p>
     *
     * <p>Не публикует накопленные ресурсные
     * изменения самостоятельно.</p>
     *
     * @throws NullPointerException если changes
     *                              равен {@code null}
     */
    @Override
    public void open(
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        this.runtimePrepared = true;
        this.synchronizeExposedFluidPorts(Collections.emptySet(), changes);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Отзывает физические привязки, мировые точки
     * которых изменились после обновления
     * ориентации механизма.</p>
     *
     * <p>Привязки с неизменившейся геометрией
     * сохраняются независимо от текущего
     * режима и доступности соответствующих портов.</p>
     *
     * <p>После отзыва изменившихся привязок
     * согласует снимок предоставляемых портов
     * и регистрирует затронутые мировые позиции
     * в переданном накопителе ресурсных изменений.</p>
     *
     * <p>Актуальная ориентация получается
     * через общий контекст механизма.
     * Состояние блока владельца к моменту
     * вызова уже должно быть обновлено.</p>
     *
     * <p>Не изменяет содержимое хранилища,
     * конфигурацию портов, логические обработчики
     * и состояние внутренней подготовки участника.
     * Не публикует накопленные ресурсные
     * изменения самостоятельно.</p>
     *
     * @throws NullPointerException если любой обязательный
     *                              аргумент равен {@code null}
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

        this.revokeMovedFluidEndpointBindings();
        this.synchronizeExposedFluidPorts(Collections.emptySet(), changes);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Снимает состояние внутренней готовности
     * жидкостной подсистемы до начала очистки
     * её временной инфраструктуры.</p>
     *
     * <p>Регистрирует инвалидацию capabilities
     * и уведомление соседних блоков для ранее
     * предоставляемых мировых точек подключения,
     * отзывает все зарегистрированные физические
     * привязки и очищает снимок предоставления.</p>
     *
     * <p>Ошибки при регистрации отдельных позиций
     * не препятствуют обработке остальных
     * предоставляемых портов и завершению
     * очистки участника.</p>
     *
     * <p>Накопленные исключения пробрасываются
     * после завершения необходимых операций.
     * Первичное исключение сохраняется,
     * последующие присоединяются как подавленные.</p>
     *
     * <p>Содержимое жидкостного хранилища,
     * конфигурация портов и постоянные логические
     * обработчики сохраняются.</p>
     *
     * <p>Ранее выданные физические обработчики
     * не восстанавливают действительность
     * после повторного открытия участника.</p>
     *
     * <p>Не публикует накопленные ресурсные
     * изменения самостоятельно.</p>
     *
     * @throws NullPointerException если changes
     *                              равен {@code null}
     */
    @Override
    public void close(
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        this.runtimePrepared = false;

        Throwable failure = null;

        for (FluidPortId portId : this.portRules.portIds()) {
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

        throwIfFailed(failure);
    }

    /**
     * Возвращает внутреннее жидкостное
     * хранилище механизма.
     *
     * <p>Предназначен для доверенного внутреннего
     * доступа со стороны владельца, производственных
     * операций и меню механизма.</p>
     *
     * <p>Не выполняет проверку готовности runtime,
     * режима или физической доступности портов.</p>
     *
     * <p>Возвращаемое хранилище не предназначено
     * для непосредственного предоставления
     * внешним потребителям через capability.</p>
     *
     * @return внутреннее жидкостное хранилище
     */
    public @NonNull MachineFluidStorage getStorage() {
        return this.storage;
    }

    /**
     * Возвращает текущий эффективный режим
     * указанного жидкостного порта.
     *
     * <p>Получает режим через политику портов
     * независимо от готовности runtime
     * и физической доступности порта.</p>
     *
     * <p>Для неизвестного идентификатора
     * возвращается {@link FluidPortMode#DISABLED}.</p>
     *
     * @param portId идентификатор жидкостного порта
     * @return текущий эффективный режим порта
     * @throws NullPointerException если идентификатор
     *                              равен {@code null}
     */
    public @NonNull FluidPortMode getPortMode(
        @NonNull FluidPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.portPolicy.getMode(portId);
    }


    /**
     * Возвращает внешний жидкостный обработчик
     * для указанной стороны опорного блока механизма.
     *
     * <p>Использует актуальную опорную мировую позицию,
     * полученную через общий контекст механизма,
     * и делегирует поиск физической точки
     * методу {@link #getHandlerAt(BlockPos, Direction)}.</p>
     *
     * <p>Не предоставляет внутреннее жидкостное
     * хранилище или логический обработчик
     * непосредственно.</p>
     *
     * @param side внешняя сторона подключения
     *             или {@code null}
     * @return внешний жидкостный обработчик
     * либо {@code null}, если соответствующий
     * порт не предоставляется
     */
    public @Nullable ResourceHandler<FluidResource> getHandlerForSide(
        @Nullable Direction side
    )
    {
        return this.getHandlerAt(this.context.origin().get(), side);
    }

    /**
     * Возвращает внешний жидкостный обработчик
     * для указанной мировой физической точки.
     *
     * <p>Внешний доступ допускается только
     * при полной готовности жидкостной подсистемы
     * и общего runtime механизма.</p>
     *
     * <p>Определяет логический идентификатор порта
     * через физическую топологию с учётом
     * актуальной опорной позиции и ориентации
     * механизма.</p>
     *
     * <p>Проверяет живое предоставление найденного
     * порта через его политику. При отсутствии
     * допуска возвращает {@code null}.</p>
     *
     * <p>При успешном поиске переиспользует
     * существующую физическую привязку
     * с совпадающей мировой точкой либо создаёт
     * новую физическую привязку.</p>
     *
     * <p>Действительность возвращённого обработчика
     * дополнительно проверяется при обращении
     * к нему. Создание физической привязки
     * самостоятельно не инвалидирует capabilities.</p>
     *
     * @param worldPos мировая позиция блока порта
     * @param side     внешняя сторона подключения
     *                 или {@code null}
     * @return внешний жидкостный обработчик
     * либо {@code null}, если порт
     * не предоставляется
     * @throws NullPointerException  если мировая позиция
     *                               равна {@code null}
     * @throws IllegalStateException если для предоставляемого
     *                               порта отсутствует ожидаемый
     *                               логический обработчик
     */
    public @Nullable ResourceHandler<FluidResource> getHandlerAt(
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

        Optional<FluidPortId> portIdOptional = this.portTopology.findPort(
            worldPos,
            side,
            this.context.origin().get(),
            this.context.facing().get()
        );

        if (portIdOptional.isEmpty()) {
            return null;
        }

        FluidPortId portId = portIdOptional.get();

        if (!this.isFluidPortExposed(portId)) {
            return null;
        }

        WorldPortPoint point = new WorldPortPoint(worldPos, side);

        return this.getOrCreateFluidEndpointHandler(portId, point);
    }

    /**
     * Запрашивает изменение режима
     * указанного жидкостного порта.
     *
     * <p>Изменение допускается только при полной
     * готовности runtime и наличии изменяемой
     * конфигурации жидкостных портов.</p>
     *
     * <p>Проверка допустимости нового режима
     * и определение фактического изменения
     * делегируются конфигурации портов.</p>
     *
     * <p>При фактическом изменении режима
     * конфигурация вызывает зарегистрированный
     * callback жидкостного участника.</p>
     *
     * <p>Не отзывает физические привязки
     * непосредственно и не изменяет содержимое
     * жидкостного хранилища.</p>
     *
     * @param portId  идентификатор жидкостного порта
     * @param newMode запрашиваемый новый режим
     * @return {@code true}, если режим порта
     * был фактически изменён;
     * {@code false} при отсутствии допуска,
     * недопустимом режиме или отсутствии изменений
     * @throws NullPointerException если любой обязательный
     *                              аргумент равен {@code null}
     */
    public boolean changePortMode(@NonNull FluidPortId portId, @NonNull FluidPortMode newMode) {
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
     * Обрабатывает изменение готовности структуры
     * механизма или физической доступности
     * его жидкостных портов.
     *
     * <p>Согласует актуальный снимок предоставляемых
     * жидкостных портов и публикует накопленные
     * ресурсные изменения посредством контекста
     * жизненного цикла механизма.</p>
     *
     * <p>При отсутствии готовности runtime
     * не выполняет дополнительных действий.</p>
     *
     * <p>Не изменяет конфигурацию портов,
     * не отмечает постоянное состояние изменённым
     * и не отзывает существующие физические
     * привязки непосредственно.</p>
     */
    public void onPortAvailabilityChanged() {
        if (!isRuntimeReady()) {
            return;
        }
        this.synchronizeExposedFluidPorts(Collections.emptySet());
    }

    /**
     * Обрабатывает явную замену физической
     * точки указанного жидкостного порта.
     *
     * <p>При готовом runtime удаляет зарегистрированную
     * физическую привязку известного порта
     * независимо от его текущего режима
     * и совпадения мировой геометрии.</p>
     *
     * <p>Удалённая привязка необратимо теряет
     * действительность. При последующей выдаче
     * обработчика создаётся новая привязка.</p>
     *
     * <p>Ранее предоставляемая мировая позиция
     * дополнительно включается в набор позиций
     * для инвалидации, даже если итоговая
     * геометрия порта не изменилась.</p>
     *
     * <p>Для неизвестного порта или при отсутствии
     * готовности runtime не выполняет
     * дополнительных действий.</p>
     *
     * <p>Явная замена физической привязки сама по себе
     * не требует уведомления соседних блоков.
     * Необходимость такого уведомления определяется
     * изменением снимка предоставляемых портов.</p>
     *
     * @param portId идентификатор заменённого порта
     * @throws NullPointerException если идентификатор
     *                              равен {@code null}
     */
    public void onPortEndpointChanged(
        @NonNull FluidPortId portId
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

        this.synchronizeExposedFluidPorts(additionalPositions);
    }

    /**
     * Сохраняет постоянные данные жидкостного
     * участника механизма.
     *
     * <p>Включает содержимое жидкостного хранилища
     * и текущую конфигурацию жидкостных портов.</p>
     *
     * <p>Для портов с фиксированной конфигурацией
     * сохранение режимов не выполняется.</p>
     *
     * <p>Данные среды выполнения, физические привязки
     * и снимок предоставляемых портов не сохраняются.</p>
     *
     * @param output источник записи данных
     * @throws NullPointerException если источник
     *                              записи равен {@code null}
     */
    public void save(@NonNull ValueOutput output) {
        Objects.requireNonNull(output, "output cannot be null");

        this.saveFluidStorage(output);
        this.saveFluidPorts(output);
    }

    /**
     * Восстанавливает постоянные данные жидкостного
     * участника механизма.
     *
     * <p>Последовательно восстанавливает содержимое
     * жидкостного хранилища и конфигурацию
     * жидкостных портов.</p>
     *
     * <p>Восстановление данных не приводит к открытию
     * среды выполнения, созданию физических привязок,
     * публикации изменений возможностей или вызову
     * обработчиков изменения конфигурации.</p>
     *
     * @param input источник чтения данных
     * @throws NullPointerException если источник
     *                              чтения равен {@code null}
     */
    public void load(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");

        this.loadFluidStorage(input);
        this.loadFluidPorts(input);
    }

    /**
     * Проверяет готовность жидкостного участника
     * к выполнению операций во время работы механизма.
     *
     * <p>Участник считается готовым, если он подготовлен
     * к работе и среда выполнения механизма открыта.</p>
     *
     * @return {@code true}, если участник готов к работе
     * @see #isRuntimePrepared()
     */
    private boolean isRuntimeReady() {
        return this.isRuntimePrepared() && this.context.runtimeOpen().getAsBoolean();
    }

    /**
     * Проверяет подготовленность жидкостного участника
     * к работе в серверном контексте.
     *
     * <p>Подготовленность участника не требует открытия
     * среды выполнения механизма. Это позволяет выполнять
     * внутренние операции, необходимые для её открытия.</p>
     *
     * @return {@code true}, если участник подготовлен
     * и серверный контекст доступен
     */
    private boolean isRuntimePrepared() {
        return this.runtimePrepared && this.context.serverContext().getAsBoolean();
    }

    /**
     * Проверяет возможность предоставления внешнего
     * жидкостного обработчика для указанного порта.
     *
     * <p>Порт считается предоставляемым, если его текущая
     * политика разрешает вставку или извлечение жидкости.</p>
     *
     * <p>Метод не проверяет наличие физической привязки
     * порта и не создаёт внешний обработчик.</p>
     *
     * @param portId идентификатор жидкостного порта
     * @return {@code true}, если политика порта разрешает
     * хотя бы одно направление передачи жидкости
     */
    private boolean isFluidPortExposed(
        @NonNull FluidPortId portId
    )
    {
        return this.portPolicy.allowsInsert(portId) || this.portPolicy.allowsExtract(portId);
    }

    /**
     * Проверяет действительность физической привязки
     * жидкостного порта.
     *
     * <p>Привязка считается действительной, если:</p>
     *
     * <ul>
     *     <li>жидкостный участник готов к работе;</li>
     *     <li>привязка является текущей зарегистрированной
     *         привязкой указанного порта;</li>
     *     <li>владелец механизма присутствует в мире;</li>
     *     <li>текущая мировая точка порта совпадает
     *         с мировой точкой привязки;</li>
     *     <li>физическая конечная точка порта
     *         присутствует в мире.</li>
     * </ul>
     *
     * <p>Проверка не зависит от текущего режима порта.
     * Допустимость отдельных операций определяется
     * политикой логического обработчика.</p>
     *
     * <p>Удалённая или заменённая привязка не может
     * повторно стать действительной, даже если
     * геометрия порта была восстановлена.</p>
     *
     * @param binding проверяемая физическая привязка
     * @return {@code true}, если привязка действительна
     * @throws NullPointerException если привязка
     *                              равна {@code null}
     */
    private boolean isFluidEndpointValid(
        @NonNull FluidEndpointBinding binding
    )
    {
        Objects.requireNonNull(binding, "binding cannot be null");

        if (!this.isRuntimeReady()) {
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
     * Проверяет текущую физическую доступность
     * логического жидкостного порта.
     *
     * <p>Порт считается доступным, если жидкостный
     * участник подготовлен к работе, структура механизма
     * готова, а соответствующая точка порта существует
     * в топологии и физически доступна.</p>
     *
     * <p>Проверка не зависит от текущего режима порта
     * и не требует открытия среды выполнения механизма.</p>
     *
     * <p>Метод не проверяет наличие зарегистрированной
     * физической привязки порта.</p>
     *
     * @param portId идентификатор жидкостного порта
     * @return {@code true}, если порт физически доступен
     * @throws NullPointerException если идентификатор
     *                              порта равен {@code null}
     */
    private boolean isFluidPortAvailable(
        @NonNull FluidPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.isRuntimePrepared()) {
            return false;
        }

        if (!this.structureReady.getAsBoolean()) {
            return false;
        }

        Optional<FluidPortPoint> point = this.portTopology.points().stream().filter(p -> p.portId()
            .equals(portId)).findFirst();

        return point.filter(this.portPhysicallyAvailable).isPresent();
    }

    /**
     * Определяет текущую мировую точку
     * указанного жидкостного порта.
     *
     * <p>Преобразование локальной точки порта
     * выполняется относительно текущей мировой позиции
     * и ориентации механизма.</p>
     *
     * <p>Метод определяет только геометрическое положение
     * порта и не проверяет его доступность,
     * текущий режим или наличие физической привязки.</p>
     *
     * @param portId идентификатор жидкостного порта
     * @return мировая точка порта или пустой
     * {@link Optional}, если порт отсутствует
     * в топологии
     * @throws NullPointerException если идентификатор
     *                              порта равен {@code null}
     */
    private @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull FluidPortId portId
    )
    {
        return this.portTopology.resolvePort(
            portId,
            this.context.origin().get(),
            this.context.facing().get()
        );
    }

    /**
     * Формирует снимок текущих предоставляемых
     * жидкостных портов механизма.
     *
     * <p>В снимок включаются порты, политика которых
     * разрешает вставку или извлечение жидкости,
     * с соответствующими мировыми точками.</p>
     *
     * <p>Если жидкостный участник не подготовлен
     * к работе, возвращается пустое отображение.</p>
     *
     * <p>Метод не создаёт физические привязки
     * и не публикует уведомления об изменениях.</p>
     *
     * @return неизменяемое отображение идентификаторов
     * предоставляемых портов на их мировые точки
     * @throws IllegalStateException если невозможно
     *                               определить мировую
     *                               точку предоставляемого
     *                               порта
     */
    private @NonNull @Unmodifiable Map<FluidPortId, WorldPortPoint> collectExposedFluidPorts() {
        if (!this.isRuntimePrepared()) {
            return Collections.emptyMap();
        }

        Map<FluidPortId, WorldPortPoint> points = new HashMap<>();
        for (FluidPortId portId : this.portRules.portIds()) {
            if (!this.isFluidPortExposed(portId)) {
                continue;
            }

            WorldPortPoint worldPoint =
                this.resolvePort(portId).orElseThrow(() -> new IllegalStateException(
                    "Unable to resolve world point for fluid port: " + portId));

            points.put(portId, worldPoint);
        }

        return Map.copyOf(points);
    }

    /**
     * Собирает изменения предоставления жидкостных
     * портов на основе двух снимков их состояния.
     *
     * <p>Для каждого логического порта сравниваются
     * его предыдущая и текущая мировые точки.</p>
     *
     * <p>При появлении, исчезновении или перемещении
     * порта соответствующие позиции добавляются
     * в набор изменений возможностей и уведомлений
     * соседних блоков.</p>
     *
     * <p>Если мировая точка порта не изменилась,
     * дополнительные изменения не регистрируются.</p>
     *
     * <p>Метод не изменяет переданные снимки
     * и не публикует собранные изменения.</p>
     *
     * @param previous предыдущий снимок предоставляемых
     *                 жидкостных портов
     * @param current  текущий снимок предоставляемых
     *                 жидкостных портов
     * @param changes  накопитель изменений ресурсов
     *                 механизма
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     */
    private void collectFluidPortChanges(
        @NonNull Map<FluidPortId, WorldPortPoint> previous,
        @NonNull Map<FluidPortId, WorldPortPoint> current,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(previous, "previous cannot be null");
        Objects.requireNonNull(current, "current cannot be null");
        Objects.requireNonNull(changes, "changes cannot be null");

        for (FluidPortId portId : this.portRules.portIds()) {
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
     * Создаёт логические обработчики жидкостных портов.
     *
     * <p>Для каждого идентификатора порта, определённого
     * правилами, создаётся отдельный обработчик,
     * использующий общую политику портов, маршрутизацию
     * и жидкостное хранилище механизма.</p>
     *
     * <p>Создание логических обработчиков не приводит
     * к регистрации физических привязок портов.</p>
     *
     * @return неизменяемое отображение идентификаторов
     * портов на их логические обработчики
     */
    private @NonNull @Unmodifiable Map<FluidPortId, FluidPortHandler> createFluidPortHandlers() {
        Map<FluidPortId, FluidPortHandler> handlers = new HashMap<>();

        for (FluidPortId portId : this.portRules.portIds()) {
            handlers.put(
                portId,
                new FluidPortHandler(portId, this.portPolicy, this.portRouting, this.storage)
            );
        }

        return Map.copyOf(handlers);
    }

    /**
     * Возвращает внешний жидкостный обработчик
     * для указанной физической точки порта.
     *
     * <p>Если для порта уже зарегистрирована привязка
     * к указанной мировой точке, возвращается
     * существующий обработчик.</p>
     *
     * <p>В противном случае создаётся и регистрируется
     * новая физическая привязка, использующая
     * соответствующий логический обработчик порта.</p>
     *
     * <p>Замена зарегистрированной привязки необратимо
     * отзывает ранее предоставленный внешний
     * обработчик.</p>
     *
     * @param portId     идентификатор жидкостного порта
     * @param worldPoint мировая точка подключения порта
     * @return внешний жидкостный обработчик
     * @throws NullPointerException  если любой аргумент
     *                               равен {@code null}
     * @throws IllegalStateException если логический
     *                               обработчик порта
     *                               отсутствует
     */
    private @NonNull FluidEndpointHandler getOrCreateFluidEndpointHandler(
        @NonNull FluidPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");

        FluidEndpointBinding binding = this.endpointBindings.get(portId);
        if (binding != null && binding.worldPoint.equals(worldPoint)) {
            return binding.handler;
        }

        FluidPortHandler handler = this.portHandlers.get(portId);
        if (handler == null) {
            throw new IllegalStateException("Fluid port handler is missing for port: " + portId);
        }

        FluidEndpointBinding newBinding = new FluidEndpointBinding(portId, worldPoint, handler);
        this.endpointBindings.put(portId, newBinding);

        return newBinding.handler;
    }

    /**
     * Синхронизирует снимок предоставляемых
     * жидкостных портов механизма.
     *
     * <p>Формирует текущий снимок предоставляемых
     * портов, сравнивает его с предыдущим снимком
     * и регистрирует обнаруженные изменения
     * в переданном накопителе.</p>
     *
     * <p>Дополнительно регистрирует указанные
     * мировые позиции для инвалидирования
     * возможностей.</p>
     *
     * <p>После выполнения синхронизации предыдущий
     * снимок заменяется текущим.</p>
     *
     * <p>Если жидкостный участник не подготовлен
     * к работе, синхронизация не выполняется.</p>
     *
     * <p>Метод не публикует накопленные изменения
     * самостоятельно.</p>
     *
     * @param additionalCapabilityPositions дополнительные
     *                                      позиции для
     *                                      инвалидирования
     *                                      возможностей
     * @param changes                       накопитель изменений ресурсов
     *                                      механизма
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     */
    private void synchronizeExposedFluidPorts(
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

        Map<FluidPortId, WorldPortPoint> current = this.collectExposedFluidPorts();
        this.collectFluidPortChanges(this.exposedPorts, current, changes);
        additionalCapabilityPositions.forEach(changes::addCapabilityChange);

        this.exposedPorts = current;
    }

    /**
     * Синхронизирует снимок предоставляемых
     * жидкостных портов и публикует обнаруженные
     * изменения.
     *
     * <p>Создаёт отдельный накопитель изменений,
     * выполняет синхронизацию предоставляемых портов
     * и передаёт накопленные изменения издателю
     * изменений ресурсов механизма.</p>
     *
     * <p>Если изменения отсутствуют, публикация
     * не выполняется.</p>
     *
     * @param additionalCapabilityPositions дополнительные
     *                                      позиции для
     *                                      инвалидирования
     *                                      возможностей
     * @throws NullPointerException если множество
     *                              позиций равно
     *                              {@code null}
     * @see #synchronizeExposedFluidPorts(Set, MachineResourceChanges)
     */
    private void synchronizeExposedFluidPorts(
        @NonNull Set<BlockPos> additionalCapabilityPositions
    )
    {
        Objects.requireNonNull(
            additionalCapabilityPositions,
            "additionalCapabilityPositions cannot be null"
        );

        MachineResourceChanges changes = new MachineResourceChanges();

        this.synchronizeExposedFluidPorts(additionalCapabilityPositions, changes);

        if (changes.isEmpty()) {
            return;
        }

        this.context.resourceChangesPublisher().accept(changes);
    }

    /**
     * Отзывает физические привязки жидкостных портов,
     * мировые точки которых изменились.
     *
     * <p>Для каждой зарегистрированной привязки
     * определяется текущая мировая точка
     * соответствующего логического порта.</p>
     *
     * <p>Если точка отсутствует или не совпадает
     * с точкой зарегистрированной привязки,
     * привязка удаляется.</p>
     *
     * <p>Удаление привязки необратимо отзывает
     * связанный с ней внешний обработчик.
     * Привязки с неизменившимися мировыми точками
     * сохраняются.</p>
     */
    private void revokeMovedFluidEndpointBindings() {
        this.endpointBindings.entrySet().removeIf(entry -> {
            FluidPortId portId = entry.getKey();
            FluidEndpointBinding binding = entry.getValue();

            Optional<WorldPortPoint> currentPoint = this.resolvePort(portId);

            return currentPoint.filter(binding.worldPoint::equals).isEmpty();
        });
    }

    /**
     * Обрабатывает изменение содержимого
     * жидкостного хранилища механизма.
     *
     * <p>Помечает данные владельца механизма
     * как изменённые, обеспечивая их последующее
     * сохранение.</p>
     */
    private void handleFluidChanged() {
        this.context.markDirty().run();
    }

    /**
     * Обрабатывает изменение конфигурации
     * жидкостного порта.
     *
     * <p>Помечает данные механизма как изменённые
     * и синхронизирует снимок предоставляемых
     * жидкостных портов.</p>
     *
     * <p>Если порт продолжает предоставляться,
     * его текущая мировая позиция дополнительно
     * регистрируется для уведомления соседних блоков,
     * даже если мировая точка порта не изменилась.</p>
     *
     * <p>Накопленные изменения передаются издателю
     * изменений ресурсов механизма, если они
     * не являются пустыми.</p>
     *
     * <p>После обработки изменений вызывается
     * внешний обработчик изменения конфигурации
     * жидкостного порта.</p>
     *
     * @param portId идентификатор порта, конфигурация
     *               которого была изменена
     * @throws NullPointerException если идентификатор
     *                              порта равен {@code null}
     */
    private void handleFluidPortConfigurationChanged(
        @NonNull FluidPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        this.context.markDirty().run();

        MachineResourceChanges changes = new MachineResourceChanges();
        this.synchronizeExposedFluidPorts(Collections.emptySet(), changes);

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
     * Сохраняет содержимое жидкостного хранилища
     * механизма в отдельную секцию данных.
     *
     * <p>Формат сохранения содержимого резервуаров
     * определяется жидкостным хранилищем.</p>
     *
     * @param output источник записи данных
     * @see MachineFluidStorage#serialize(ValueOutput)
     */
    private void saveFluidStorage(@NonNull ValueOutput output) {
        ValueOutput outputFluidStorage = output.child(FLUID_STORAGE_KEY);
        this.storage.serialize(outputFluidStorage);
    }

    /**
     * Восстанавливает содержимое жидкостного
     * хранилища механизма из отдельной секции данных.
     *
     * <p>Если секция жидкостного хранилища отсутствует,
     * текущее содержимое хранилища не изменяется.</p>
     *
     * <p>Если секция существует, но не представлена
     * объектом {@link CompoundTag}, в журнал
     * записывается предупреждение, а восстановление
     * содержимого хранилища не выполняется.</p>
     *
     * <p>Проверка и восстановление содержимого
     * отдельных резервуаров делегируются
     * жидкостному хранилищу.</p>
     *
     * @param input источник чтения данных
     * @see MachineFluidStorage#deserialize(ValueInput)
     */
    private void loadFluidStorage(@NonNull ValueInput input) {
        Optional<Tag> sectionOptional = input.read(FLUID_STORAGE_KEY, ExtraCodecs.NBT);
        if (sectionOptional.isEmpty()) {
            return;
        }

        if (!(sectionOptional.get() instanceof CompoundTag)) {
            AstralSpace.LOGGER.warn(
                "Invalid fluid storage section '{}': expected CompoundTag, got {}",
                FLUID_STORAGE_KEY,
                sectionOptional.get().getClass().getSimpleName()
            );
            return;
        }

        ValueInput inputFluidStorage = input.childOrEmpty(FLUID_STORAGE_KEY);
        this.storage.deserialize(inputFluidStorage);
    }

    /**
     * Сохраняет текущую конфигурацию
     * жидкостных портов механизма.
     *
     * <p>Для каждого конфигурируемого порта
     * сохраняется строковое представление его
     * текущего режима. В качестве ключа используется
     * стабильный идентификатор порта.</p>
     *
     * <p>Для портов с фиксированной конфигурацией
     * сохранение режимов не выполняется.</p>
     *
     * @param output источник записи данных
     */
    private void saveFluidPorts(@NonNull ValueOutput output) {
        if (this.portConfiguration == null) {
            return;
        }

        ValueOutput portsOutput = output.child(FLUID_PORTS_KEY);
        Map<FluidPortId, FluidPortMode> currentModes = this.portConfiguration.snapshot();
        for (Map.Entry<FluidPortId, FluidPortMode> entry : currentModes.entrySet()) {
            portsOutput.putString(entry.getKey().value(), entry.getValue().name());
        }
    }

    /**
     * Восстанавливает конфигурацию жидкостных
     * портов механизма.
     *
     * <p>В качестве исходной конфигурации используются
     * режимы портов по умолчанию, определённые
     * правилами жидкостных портов.</p>
     *
     * <p>При восстановлении применяются следующие
     * правила:</p>
     *
     * <ul>
     *     <li>Если секция конфигурации отсутствует,
     *         используются режимы по умолчанию.</li>
     *     <li>Если секция имеет некорректный тип,
     *         все конфигурируемые порты переводятся
     *         в режим {@link FluidPortMode#DISABLED}.</li>
     *     <li>Если запись отдельного порта отсутствует,
     *         сохраняется его режим по умолчанию.</li>
     *     <li>Если сохранённое значение имеет
     *         некорректный тип, содержит неизвестный
     *         или недопустимый режим, соответствующий
     *         порт переводится в режим DISABLED.</li>
     *     <li>Записи с неизвестными идентификаторами
     *         портов игнорируются.</li>
     * </ul>
     *
     * <p>Восстановленная конфигурация применяется
     * без вызова обработчиков изменения режимов
     * портов и публикации изменений ресурсов
     * механизма.</p>
     *
     * <p>Для портов с фиксированной конфигурацией
     * восстановление режимов не выполняется.</p>
     *
     * @param input источник чтения данных
     */
    private void loadFluidPorts(@NonNull ValueInput input) {
        if (this.portConfiguration == null) {
            return;
        }

        Map<FluidPortId, FluidPortMode> restoredModes =
            new HashMap<>(this.portRules.defaultModes());

        Optional<Tag> sectionOptional = input.read(FLUID_PORTS_KEY, ExtraCodecs.NBT);
        if (sectionOptional.isPresent()) {
            if (!(sectionOptional.get() instanceof CompoundTag compoundTag)) {
                restoredModes.replaceAll((portId, mode) -> FluidPortMode.DISABLED);
            } else {
                for (Map.Entry<FluidPortId, FluidPortMode> entry : restoredModes.entrySet()) {
                    FluidPortId portId = entry.getKey();
                    Tag modeTag = compoundTag.get(portId.value());

                    if (modeTag == null) {
                        continue;
                    }

                    if (modeTag instanceof StringTag(String value)) {
                        FluidPortMode mode;

                        try {
                            mode = FluidPortMode.valueOf(value);
                        } catch (IllegalArgumentException e) {
                            mode = FluidPortMode.DISABLED;
                        }

                        if (!this.portPolicy.canChangeMode(portId, mode)) {
                            mode = FluidPortMode.DISABLED;
                        }

                        entry.setValue(mode);
                    } else {
                        entry.setValue(FluidPortMode.DISABLED);
                    }
                }
            }
        }

        this.portConfiguration.restoreModes(restoredModes, this.portPolicy);
    }

    /**
     * Проверяет согласованность идентификаторов
     * жидкостных портов между правилами и топологией.
     *
     * <p>Множество идентификаторов портов,
     * определённых правилами, должно полностью
     * совпадать с множеством идентификаторов
     * портов, определённых топологией.</p>
     *
     * <p>Порядок объявления портов не имеет значения.</p>
     *
     * @param portRules    правила жидкостных портов
     * @param portTopology топология жидкостных портов
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null}
     * @throws IllegalArgumentException если множества
     *                                  идентификаторов
     *                                  портов не совпадают
     */
    private static void validatePortIds(
        @NonNull PortRules<FluidPortId, FluidPortMode> portRules,
        @NonNull FluidPortTopology portTopology
    )
    {
        Objects.requireNonNull(portRules, "portRules cannot be null");
        Objects.requireNonNull(portTopology, "portTopology cannot be null");

        Set<FluidPortId> rulesPortIds = new HashSet<>(portRules.portIds());
        Set<FluidPortId> topologyPortIds = new HashSet<>(portTopology.portIds());

        if (!rulesPortIds.equals(topologyPortIds)) {
            throw new IllegalArgumentException(
                "Fluid port rules and topology must contain the same port IDs");
        }
    }

    /**
     * Проверяет допустимые режимы конфигурируемых
     * жидкостных портов.
     *
     * <p>Каждый конфигурируемый порт должен
     * допускать режим {@link FluidPortMode#DISABLED}.</p>
     *
     * <p>Данное требование обеспечивает возможность
     * безопасного восстановления конфигурации
     * при обнаружении некорректных сохранённых
     * значений режимов портов.</p>
     *
     * <p>Для портов с фиксированной конфигурацией
     * данное требование не применяется.</p>
     *
     * @param portRules правила жидкостных портов
     * @throws NullPointerException     если правила
     *                                  равны {@code null}
     * @throws IllegalArgumentException если хотя бы
     *                                  один конфигурируемый
     *                                  порт не допускает
     *                                  режим DISABLED
     */
    private static void validateAllowedPortModes(
        @NonNull PortRules<FluidPortId, FluidPortMode> portRules
    )
    {
        if (portRules.configurationType() == PortRules.ConfigurationType.FIXED) {
            return;
        }

        for (Map.Entry<FluidPortId, Set<FluidPortMode>> entry : portRules.allowedModes()
            .entrySet()) {
            FluidPortId portId = entry.getKey();
            Set<FluidPortMode> modes = entry.getValue();

            if (!modes.contains(FluidPortMode.DISABLED)) {
                throw new IllegalArgumentException(
                    "Configurable fluid port must allow DISABLED mode: " + portId.value());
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
            default -> throw new IllegalStateException(
                "Unexpected checked exception during machine runtime operation",
                failure
            );
        }
    }
}
