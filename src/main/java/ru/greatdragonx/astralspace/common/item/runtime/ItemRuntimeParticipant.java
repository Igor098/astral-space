package ru.greatdragonx.astralspace.common.item.runtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.item.port.*;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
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
 * предметной подсистемы механизма.
 *
 * <p>Объединяет внутреннее предметное хранилище,
 * правила и конфигурацию портов, физическую
 * топологию, маршрутизацию и логические
 * обработчики предметных портов.</p>
 *
 * <p>Управляет созданием, переиспользованием
 * и отзывом физических привязок, предоставляемых
 * внешним потребителям предметных ресурсов.</p>
 *
 * <p>Разделяет внутреннюю готовность предметной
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
 * состояние предметной подсистемы, включая
 * содержимое внутреннего предметного хранилища
 * и конфигурацию предметных портов.</p>
 *
 * <p>Не управляет общим жизненным циклом механизма,
 * не публикует накопленные ресурсные изменения
 * самостоятельно в рамках lifecycle-операций
 * и не зависит от других ресурсных подсистем.</p>
 *
 * @see MachineRuntimeParticipant
 * @see MachineRuntimeContext
 * @see MachineItemStorage
 * @see ItemPortHandler
 * @see ItemEndpointHandler
 * @see MachineResourceChanges
 */
public final class ItemRuntimeParticipant implements MachineRuntimeParticipant {
    private static final String ITEM_STORAGE_KEY = "item_storage";
    private static final String ITEM_PORTS_KEY = "item_ports";

    private final MachineRuntimeContext context;

    private final MachineItemStorage storage;
    private final PortRules<ItemPortId, ItemPortMode> portRules;
    private final ItemPortTopology portTopology;
    private final ItemPortRouting portRouting;
    private final PortPolicy<ItemPortId, ItemPortMode> portPolicy;
    private final @Nullable PortConfiguration<ItemPortId, ItemPortMode> portConfiguration;

    private final Map<ItemPortId, ItemPortHandler> portHandlers;
    private final Map<ItemPortId, ItemEndpointBinding> endpointBindings = new HashMap<>();
    private Map<ItemPortId, WorldPortPoint> exposedPorts = Collections.emptyMap();

    private boolean runtimePrepared = false;

    private final BooleanSupplier structureReady;
    private final Predicate<ItemPortPoint> portPhysicallyAvailable;
    private final BiPredicate<ItemPortId, WorldPortPoint> endpointPresent;
    private final Consumer<ItemPortId> onConfigurationChanged;

    /**
     * Представляет конкретную физическую привязку
     * логического предметного порта.
     *
     * <p>Связывает стабильный идентификатор порта,
     * мировую точку подключения и внешний
     * предметный обработчик.</p>
     *
     * <p>Действительность привязки определяется
     * не только её геометрией, но и идентичностью
     * объекта в карте зарегистрированных привязок
     * предметного участника.</p>
     *
     * <p>Удаление или замена зарегистрированной
     * привязки необратимо отзывает связанный
     * с ней внешний обработчик.</p>
     */
    private final class ItemEndpointBinding {
        /**
         * Стабильный идентификатор логического
         * предметного порта.
         */
        private final ItemPortId portId;
        /**
         * Мировая позиция и внешняя сторона порта,
         * к которым относится данная физическая привязка.
         */
        private final WorldPortPoint worldPoint;
        /**
         * Внешний предметный обработчик,
         * проверяющий актуальность данной привязки
         * перед делегированием предметных операций.
         */
        private final ItemEndpointHandler handler;

        /**
         * Создаёт физическую привязку
         * предметного порта.
         *
         * <p>Формирует внешний обработчик, делегирующий
         * предметные операции логическому обработчику
         * порта после проверки актуальности
         * создаваемой привязки.</p>
         *
         * <p>Создание объекта самостоятельно
         * не регистрирует привязку в карте владельца
         * и не делает её действительной.</p>
         *
         * @param portId     идентификатор логического порта
         * @param worldPoint мировая точка подключения порта
         * @param delegate   логический предметный
         *                   обработчик порта
         * @throws NullPointerException если любой аргумент
         *                              равен {@code null}
         */
        private ItemEndpointBinding(
            @NonNull ItemPortId portId,
            @NonNull WorldPortPoint worldPoint,
            @NonNull ItemPortHandler delegate
        )
        {
            this.portId = Objects.requireNonNull(portId, "portId cannot be null");
            this.worldPoint = Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
            this.handler = new ItemEndpointHandler(
                delegate,
                () -> ItemRuntimeParticipant.this.isItemEndpointValid(this)
            );
        }
    }

    /**
     * Создаёт самостоятельного участника жизненного цикла
     * предметной подсистемы механизма.
     *
     * <p>Проверяет соответствие логических идентификаторов
     * портов в правилах, топологии и маршрутизации,
     * а также допустимость режимов изменяемых портов.</p>
     *
     * <p>Создаёт внутреннее предметное хранилище
     * и маршрутизацию на основе одного неизменяемого
     * набора определений предметных слотов.</p>
     *
     * <p>Создаёт политику портов и соответствующую
     * ей конфигурацию через {@link PortPolicyFactory}.
     * Для фиксированной конфигурации изменяемое
     * состояние портов отсутствует.</p>
     *
     * <p>Для каждого объявленного предметного порта
     * создаётся один постоянный логический обработчик,
     * использующий общее предметное хранилище,
     * маршрутизацию и политику портов.</p>
     *
     * <p>Конструктор не открывает runtime,
     * не создаёт физические привязки,
     * не обращается к миру и не вызывает
     * переданные предикаты или callbacks.</p>
     *
     * @param context                 общий контекст
     *                                жизненного цикла механизма
     * @param slotDefinitions         определения внутренних
     *                                предметных слотов
     * @param portRules               правила предметных портов
     * @param portTopology            физическая топология
     *                                предметных портов
     * @param routes                  маршруты предметных портов
     * @param structureReady          источник текущей готовности
     *                                структуры механизма
     * @param portPhysicallyAvailable предикат физической
     *                                доступности локальной точки порта
     * @param endpointPresent         предикат физической принадлежности
     *                                мировой точки механизму
     * @param onConfigurationChanged  callback фактического изменения
     *                                режима предметного порта
     * @throws NullPointerException     если обязательная зависимость
     *                                  равна {@code null}
     * @throws IllegalArgumentException если правила, топология,
     *                                  определения слотов или маршруты
     *                                  не соответствуют требованиям
     *                                  предметной подсистемы
     */
    public ItemRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull PortRules<ItemPortId, ItemPortMode> portRules,
        @NonNull ItemPortTopology portTopology,
        @NonNull Map<ItemPortId, ItemPortRoute> routes,
        @NonNull BooleanSupplier structureReady,
        @NonNull Predicate<ItemPortPoint> portPhysicallyAvailable,
        @NonNull BiPredicate<ItemPortId, WorldPortPoint> endpointPresent,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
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

        List<ItemSlotDefinition> definitions = List.copyOf(Objects.requireNonNull(
            slotDefinitions,
            "slotDefinitions cannot be null"
        ));
        this.storage = new MachineItemStorage(definitions, this::handleItemChanged);
        this.portRouting = new ItemPortRouting(
            Objects.requireNonNull(
                routes,
                "routes cannot be null"
        ), definitions, this.portRules
        );

        PortPolicyFactory.Result<ItemPortId, ItemPortMode> policyConfig = PortPolicyFactory.create(
            this.portRules,
            ItemPortMode.DISABLED,
            this::isItemPortAvailable,
            this::handleItemPortConfigurationChanged
        );
        this.portPolicy = policyConfig.policy();
        this.portConfiguration = policyConfig.configuration();

        this.portHandlers = this.createItemPortHandlers();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Переводит предметную подсистему
     * во внутренне подготовленное состояние
     * и формирует актуальный снимок
     * предоставляемых предметных портов.</p>
     *
     * <p>Регистрирует инвалидацию capabilities
     * и уведомление соседних блоков для появившихся
     * точек подключения в переданном накопителе
     * ресурсных изменений.</p>
     *
     * <p>Не разрешает внешний доступ самостоятельно.
     * Внешняя готовность определяется общим
     * состоянием жизненного цикла механизма.</p>
     *
     * <p>Не создаёт физические привязки
     * и не публикует накопленные ресурсные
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
        this.synchronizeExposedItemPorts(Collections.emptySet(), changes);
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

        this.revokeMovedItemEndpointBindings();
        this.synchronizeExposedItemPorts(Collections.emptySet(), changes);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Снимает состояние внутренней готовности
     * предметной подсистемы до начала очистки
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
     * <p>Содержимое предметного хранилища,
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

        for (ItemPortId portId : this.portRules.portIds()) {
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
     * Возвращает внутреннее предметное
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
     * @return внутреннее предметное хранилище
     */
    public @NonNull MachineItemStorage getStorage() {
        return this.storage;
    }

    /**
     * Возвращает текущий эффективный режим
     * указанного предметного порта.
     *
     * <p>Получает режим через политику портов
     * независимо от готовности runtime
     * и физической доступности порта.</p>
     *
     * <p>Для неизвестного идентификатора
     * возвращается {@link ItemPortMode#DISABLED}.</p>
     *
     * @param portId идентификатор предметного порта
     * @return текущий эффективный режим порта
     * @throws NullPointerException если идентификатор
     *                              равен {@code null}
     */
    public @NonNull ItemPortMode getPortMode(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.portPolicy.getMode(portId);
    }

    /**
     * Возвращает внешний предметный обработчик
     * для указанной стороны опорного блока механизма.
     *
     * <p>Использует актуальную опорную мировую позицию,
     * полученную через общий контекст механизма,
     * и делегирует поиск физической точки
     * методу {@link #getHandlerAt(BlockPos, Direction)}.</p>
     *
     * <p>Не предоставляет внутреннее предметное
     * хранилище или логический обработчик
     * непосредственно.</p>
     *
     * @param side внешняя сторона подключения
     *             или {@code null}
     * @return внешний предметный обработчик
     * либо {@code null}, если соответствующий
     * порт не предоставляется
     */
    public @Nullable ResourceHandler<ItemResource> getHandlerForSide(
        @Nullable Direction side
    )
    {
        return this.getHandlerAt(this.context.origin().get(), side);
    }

    /**
     * Возвращает внешний предметный обработчик
     * для указанной мировой физической точки.
     *
     * <p>Внешний доступ допускается только
     * при полной готовности предметной подсистемы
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
     * @return внешний предметный обработчик
     * либо {@code null}, если порт
     * не предоставляется
     * @throws NullPointerException  если мировая позиция
     *                               равна {@code null}
     * @throws IllegalStateException если для предоставляемого
     *                               порта отсутствует ожидаемый
     *                               логический обработчик
     */
    public @Nullable ResourceHandler<ItemResource> getHandlerAt(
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

        Optional<ItemPortId> portIdOptional = this.portTopology.findPort(
            worldPos,
            side,
            this.context.origin().get(),
            this.context.facing().get()
        );

        if (portIdOptional.isEmpty()) {
            return null;
        }

        ItemPortId portId = portIdOptional.get();

        if (!isItemPortExposed(portId)) {
            return null;
        }

        WorldPortPoint point = new WorldPortPoint(worldPos, side);

        return this.getOrCreateItemEndpointHandler(portId, point);
    }

    /**
     * Запрашивает изменение режима
     * указанного предметного порта.
     *
     * <p>Изменение допускается только при полной
     * готовности runtime и наличии изменяемой
     * конфигурации предметных портов.</p>
     *
     * <p>Проверка допустимости нового режима
     * и определение фактического изменения
     * делегируются конфигурации портов.</p>
     *
     * <p>При фактическом изменении режима
     * конфигурация вызывает зарегистрированный
     * callback предметного участника.</p>
     *
     * <p>Не отзывает физические привязки
     * непосредственно и не изменяет содержимое
     * предметного хранилища.</p>
     *
     * @param portId  идентификатор предметного порта
     * @param newMode запрашиваемый новый режим
     * @return {@code true}, если режим порта
     * был фактически изменён;
     * {@code false} при отсутствии допуска,
     * недопустимом режиме или отсутствии изменений
     * @throws NullPointerException если любой обязательный
     *                              аргумент равен {@code null}
     */
    public boolean changePortMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode) {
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
     * его предметных портов.
     *
     * <p>Согласует актуальный снимок предоставляемых
     * предметных портов и публикует накопленные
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
        this.synchronizeExposedItemPorts(Collections.emptySet());
    }

    /**
     * Обрабатывает явную замену физической
     * точки указанного предметного порта.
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
        @NonNull ItemPortId portId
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

        this.synchronizeExposedItemPorts(additionalPositions);
    }

    /**
     * Сохраняет сериализуемое состояние
     * предметной подсистемы механизма.
     *
     * <p>Последовательно сохраняет содержимое
     * внутреннего предметного хранилища
     * и режимы настраиваемых предметных портов.</p>
     *
     * <p>Содержимое хранилища сохраняется
     * в секции {@code item_storage},
     * а режимы портов — в секции
     * {@code item_ports}.</p>
     *
     * <p>Для механизмов с фиксированными режимами
     * портов сохраняется только содержимое
     * предметного хранилища.</p>
     *
     * <p>Не сериализует определения слотов,
     * правила и маршруты портов, физическую
     * топологию, состояние runtime, обработчики,
     * физические привязки и снимок предоставления.</p>
     *
     * <p>Не требует открытого состояния runtime.
     * Сохранение должно выполняться при отсутствии
     * незавершённых предметных транзакций.</p>
     *
     * @param output контекст сохранения состояния
     * @throws NullPointerException если output равен null
     */
    public void save(@NonNull ValueOutput output) {
        Objects.requireNonNull(output, "output cannot be null");

        this.saveItemStorage(output);
        this.saveItemPorts(output);
    }

    /**
     * Восстанавливает сериализуемое состояние
     * предметной подсистемы механизма.
     *
     * <p>Последовательно восстанавливает содержимое
     * внутреннего предметного хранилища
     * и режимы настраиваемых предметных портов.</p>
     *
     * <p>Восстановление содержимого выполняется
     * с сохранением фиксированного количества
     * и порядка внутренних предметных слотов.</p>
     *
     * <p>Восстановление режимов портов начинается
     * с режимов по умолчанию независимо
     * от ранее установленных значений.</p>
     *
     * <p>Ожидаемые ошибки сохранённых данных
     * одной секции не препятствуют восстановлению
     * другой секции.</p>
     *
     * <p>Выполняет тихое восстановление без
     * уведомлений об изменении содержимого,
     * callbacks конфигурации, отметки постоянного
     * состояния изменённым, согласования портов
     * и инвалидации capabilities.</p>
     *
     * <p>Не открывает runtime и не создаёт
     * физические привязки предметных портов.</p>
     *
     * <p>Предназначен для штатного восстановления
     * серверного состояния до открытия runtime
     * и получения сериализуемого состояния клиентом.
     * Горячее восстановление работающего серверного
     * предметного контура не поддерживается.</p>
     *
     * <p>Восстановление должно выполняться
     * при отсутствии незавершённых
     * предметных транзакций.</p>
     *
     * @param input контекст восстановления состояния
     * @throws NullPointerException если input равен null
     * @see MachineItemStorage#deserialize(ValueInput)
     * @see PortConfiguration#restoreModes(Map, PortPolicy)
     */
    public void load(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");

        this.loadItemStorage(input);
        this.loadItemPorts(input);
    }

    /**
     * Проверяет полную готовность предметной
     * подсистемы к внешнему доступу.
     *
     * <p>Требует внутренней готовности участника,
     * наличия серверного контекста и открытого
     * состояния общего runtime механизма.</p>
     *
     * <p>Используется для внешней выдачи обработчиков,
     * проверки действительности физических привязок,
     * изменения конфигурации и обработки
     * обычных событий предметной подсистемы.</p>
     *
     * @return {@code true}, если внешний доступ
     * к предметной подсистеме разрешён
     */
    private boolean isRuntimeReady() {
        return this.isRuntimePrepared() && this.context.runtimeOpen().getAsBoolean();
    }

    /**
     * Проверяет внутреннюю готовность
     * предметной подсистемы механизма.
     *
     * <p>Требует установленного состояния подготовки
     * участника и наличия серверного контекста.</p>
     *
     * <p>Не требует открытого состояния
     * общего runtime механизма, позволяя
     * согласовывать предоставляемые порты
     * во время открытия и поворота.</p>
     *
     * @return {@code true}, если предметная
     * подсистема внутренне подготовлена
     */
    private boolean isRuntimePrepared() {
        return this.runtimePrepared && this.context.serverContext().getAsBoolean();
    }

    /**
     * Проверяет необходимость предоставления
     * указанного предметного порта
     * внешним потребителям.
     *
     * <p>Порт предоставляется, если его текущая
     * политика разрешает хотя бы одну операцию:
     * вставку или извлечение предметов.</p>
     *
     * <p>Проверка учитывает актуальный режим
     * и доступность порта через его политику,
     * но не зависит от содержимого предметного
     * хранилища или наличия физической привязки.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если порт должен
     * предоставляться внешним потребителям
     */
    private boolean isItemPortExposed(
        @NonNull ItemPortId portId
    )
    {
        return this.portPolicy.allowsInsert(portId) || this.portPolicy.allowsExtract(portId);
    }

    /**
     * Проверяет актуальность конкретной физической
     * привязки предметного порта.
     *
     * <p>Требует полной готовности runtime,
     * сохранения идентичности зарегистрированной
     * привязки и присутствия владельца механизма.</p>
     *
     * <p>Проверяет соответствие сохранённой мировой
     * точки актуальной физической топологии,
     * а также принадлежность точки подключения
     * механизму через переданный предикат.</p>
     *
     * <p>Идентичность привязки проверяется
     * по ссылке на объект, а мировая точка
     * сравнивается по значению.</p>
     *
     * <p>Не проверяет текущий режим порта,
     * готовность структуры и физическую
     * доступность логического порта.
     * Эти проверки относятся к политике портов.</p>
     *
     * <p>Не изменяет зарегистрированные привязки
     * и не выполняет принудительную загрузку
     * мировых чанков.</p>
     *
     * @param binding проверяемая физическая привязка
     * @return {@code true}, если привязка
     * остаётся действительной
     * @throws NullPointerException если привязка
     *                              равна {@code null}
     */
    private boolean isItemEndpointValid(
        @NonNull ItemEndpointBinding binding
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
     * Проверяет текущую доступность логического
     * предметного порта механизма.
     *
     * <p>Требует внутренней готовности предметной
     * подсистемы и готовности структуры механизма.</p>
     *
     * <p>Находит соответствующую локальную
     * физическую точку в топологии и проверяет
     * её доступность через переданный предикат.</p>
     *
     * <p>Не проверяет текущий режим порта,
     * наличие физической привязки и состояние
     * предметного хранилища.</p>
     *
     * <p>Не требует открытого состояния
     * общего runtime, позволяя формировать
     * снимок предоставления во время открытия
     * и согласования поворота механизма.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если логический порт
     * доступен в текущем состоянии механизма
     * @throws NullPointerException если идентификатор
     *                              равен {@code null}
     */
    private boolean isItemPortAvailable(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.isRuntimePrepared()) {
            return false;
        }

        if (!this.structureReady.getAsBoolean()) {
            return false;
        }

        Optional<ItemPortPoint> point = this.portTopology.points().stream().filter(p -> p.portId()
            .equals(portId)).findFirst();

        return point.filter(this.portPhysicallyAvailable).isPresent();
    }

    /**
     * Определяет актуальную мировую физическую
     * точку указанного предметного порта.
     *
     * <p>Делегирует преобразование локальной
     * геометрии физической топологии,
     * используя актуальную опорную позицию
     * и ориентацию механизма.</p>
     *
     * <p>Не кэширует результат преобразования
     * и не проверяет готовность runtime,
     * режим или доступность порта.</p>
     *
     * @param portId идентификатор предметного порта
     * @return актуальная мировая точка порта
     * либо {@link Optional#empty()},
     * если идентификатор отсутствует
     * в физической топологии
     */
    private @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull ItemPortId portId
    )
    {
        return this.portTopology.resolvePort(
            portId,
            this.context.origin().get(),
            this.context.facing().get()
        );
    }

    /**
     * Создаёт постоянные логические обработчики
     * всех объявленных предметных портов механизма.
     *
     * <p>Для каждого идентификатора из правил
     * портов создаёт отдельный логический обработчик,
     * использующий общую политику, маршрутизацию
     * и предметное хранилище участника.</p>
     *
     * <p>Возвращаемая карта является неизменяемой.
     * При отсутствии объявленных портов
     * возвращается пустая карта.</p>
     *
     * <p>Не создаёт физические привязки,
     * не проверяет доступность портов
     * и не выполняет предметные операции.</p>
     *
     * @return неизменяемая карта логических
     * обработчиков предметных портов
     */
    private @NonNull @Unmodifiable Map<ItemPortId, ItemPortHandler> createItemPortHandlers() {
        Map<ItemPortId, ItemPortHandler> handlers = new HashMap<>();

        for (ItemPortId portId : this.portRules.portIds()) {
            handlers.put(
                portId,
                new ItemPortHandler(portId, this.portPolicy, this.portRouting, this.storage)
            );
        }

        return Map.copyOf(handlers);
    }

    /**
     * Формирует актуальный снимок предоставляемых
     * предметных портов механизма.
     *
     * <p>При отсутствии внутренней готовности
     * предметной подсистемы возвращает пустую
     * неизменяемую карту.</p>
     *
     * <p>Перебирает объявленные предметные порты,
     * проверяет их живое предоставление и определяет
     * актуальные мировые точки подключения.</p>
     *
     * <p>Отсутствие мировой точки для предоставляемого
     * порта рассматривается как нарушение
     * инварианта предметной подсистемы.</p>
     *
     * <p>Снимок не зависит от наличия зарегистрированных
     * физических привязок и текущего содержимого
     * предметного хранилища.</p>
     *
     * <p>Не изменяет сохранённый снимок,
     * не создаёт физические привязки
     * и не инвалидирует capabilities.</p>
     *
     * @return неизменяемая карта предоставляемых
     * портов и их актуальных мировых точек
     * @throws IllegalStateException если для предоставляемого
     *                               порта невозможно определить
     *                               мировую точку подключения
     */
    private @NonNull @Unmodifiable Map<ItemPortId, WorldPortPoint> collectExposedItemPorts() {
        if (!this.isRuntimePrepared()) {
            return Collections.emptyMap();
        }

        Map<ItemPortId, WorldPortPoint> points = new HashMap<>();
        for (ItemPortId portId : this.portRules.portIds()) {
            if (!this.isItemPortExposed(portId)) {
                continue;
            }

            WorldPortPoint worldPoint =
                this.resolvePort(portId).orElseThrow(() -> new IllegalStateException(
                    "Unable to resolve world point for item port: " + portId));

            points.put(portId, worldPoint);
        }

        return Map.copyOf(points);
    }

    /**
     * Регистрирует изменения предоставляемых
     * предметных портов.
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
    private void collectItemPortChanges(
        @NonNull Map<ItemPortId, WorldPortPoint> previous,
        @NonNull Map<ItemPortId, WorldPortPoint> current,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(previous, "previous cannot be null");
        Objects.requireNonNull(current, "current cannot be null");
        Objects.requireNonNull(changes, "changes cannot be null");

        for (ItemPortId portId : this.portRules.portIds()) {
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
     * Возвращает существующий или создаёт
     * новый физический обработчик указанного
     * предметного порта.
     *
     * <p>Переиспользует зарегистрированную привязку,
     * если её мировая точка совпадает
     * с переданной точкой подключения.</p>
     *
     * <p>При отсутствии соответствующей привязки
     * получает постоянный логический обработчик
     * порта и создаёт новую физическую привязку.</p>
     *
     * <p>Замена записи в карте зарегистрированных
     * привязок необратимо отзывает ранее
     * связанный с ней физический обработчик.</p>
     *
     * <p>Не проверяет режим или доступность порта.
     * Не изменяет снимок предоставления
     * и не инвалидирует capabilities.</p>
     *
     * @param portId     идентификатор предметного порта
     * @param worldPoint актуальная мировая точка
     *                   физического подключения
     * @return физический обработчик предметного порта
     * @throws NullPointerException  если любой обязательный
     *                               аргумент равен {@code null}
     * @throws IllegalStateException если отсутствует ожидаемый
     *                               логический обработчик порта
     */
    private @NonNull ItemEndpointHandler getOrCreateItemEndpointHandler(
        @NonNull ItemPortId portId,
        @NonNull WorldPortPoint worldPoint
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");

        ItemEndpointBinding binding = this.endpointBindings.get(portId);
        if (binding != null && binding.worldPoint.equals(worldPoint)) {
            return binding.handler;
        }

        ItemPortHandler handler = this.portHandlers.get(portId);
        if (handler == null) {
            throw new IllegalStateException("Item port handler is missing for port: " + portId);
        }

        ItemEndpointBinding newBinding = new ItemEndpointBinding(portId, worldPoint, handler);
        this.endpointBindings.put(portId, newBinding);

        return newBinding.handler;
    }

    /**
     * Согласовывает снимок предоставляемых
     * предметных портов.
     *
     * <p>При подготовленной предметной подсистеме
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
    private void synchronizeExposedItemPorts(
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

        Map<ItemPortId, WorldPortPoint> current = this.collectExposedItemPorts();
        this.collectItemPortChanges(this.exposedPorts, current, changes);
        additionalCapabilityPositions.forEach(changes::addCapabilityChange);

        this.exposedPorts = current;
    }

    /**
     * Согласовывает предоставляемые предметные порты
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
     * <p>Не выполняет автоматических повторных
     * попыток согласования или публикации.</p>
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
    private void synchronizeExposedItemPorts(
        @NonNull Set<BlockPos> additionalCapabilityPositions
    )
    {
        Objects.requireNonNull(
            additionalCapabilityPositions,
            "additionalCapabilityPositions cannot be null"
        );

        MachineResourceChanges changes = new MachineResourceChanges();

        this.synchronizeExposedItemPorts(additionalCapabilityPositions, changes);

        if (changes.isEmpty()) {
            return;
        }

        this.context.resourceChangesPublisher().accept(changes);
    }

    /**
     * Отзывает зарегистрированные физические
     * привязки предметных портов, мировые точки
     * которых больше не соответствуют
     * актуальной физической топологии.
     *
     * <p>Для каждой зарегистрированной привязки
     * вычисляет текущую мировую точку
     * соответствующего логического порта.</p>
     *
     * <p>Удаляет привязку при отсутствии
     * актуальной точки или несовпадении
     * её позиции и внешней грани
     * с сохранённой мировой точкой.</p>
     *
     * <p>Привязки с неизменившейся геометрией
     * сохраняются. Режим и доступность
     * соответствующих портов не учитываются.</p>
     *
     * <p>Удаление привязки необратимо отзывает
     * связанный с ней внешний обработчик.</p>
     *
     * <p>Не изменяет снимок предоставления
     * и не публикует инвалидации самостоятельно.</p>
     */
    private void revokeMovedItemEndpointBindings() {
        this.endpointBindings.entrySet().removeIf(entry -> {
            ItemPortId portId = entry.getKey();
            ItemEndpointBinding binding = entry.getValue();

            Optional<WorldPortPoint> currentPoint = this.resolvePort(portId);

            return currentPoint.filter(binding.worldPoint::equals).isEmpty();
        });
    }

    /**
     * Обрабатывает подтверждённое изменение
     * содержимого внутреннего предметного хранилища.
     *
     * <p>Отмечает постоянное состояние механизма
     * изменённым через общий контекст
     * жизненного цикла.</p>
     *
     * <p>Для транзакционных операций вызывается
     * хранилищем после подтверждения изменения
     * корневой транзакцией.</p>
     *
     * <p>Не вызывается при тихом восстановлении
     * сохранённого содержимого или откате транзакции.</p>
     *
     * <p>Не согласует предоставляемые порты,
     * не изменяет физические привязки
     * и не инвалидирует capabilities.</p>
     */
    private void handleItemChanged() {
        this.context.markDirty().run();
    }

    /**
     * Обрабатывает фактическое изменение
     * конфигурации предметного порта.
     *
     * <p>Сначала отмечает постоянное состояние
     * механизма изменённым, затем согласует
     * предоставляемые предметные порты
     * и публикует накопленные ресурсные изменения.</p>
     *
     * <p>Инвалидация capabilities определяется фактическим
     * изменением предоставления предметных портов.</p>
     *
     * <p>Дополнительно регистрирует уведомление соседних
     * блоков для актуальной предоставляемой точки
     * изменённого порта, даже если его мировая
     * позиция и внешняя сторона не изменились.</p>
     *
     * <p>После успешного согласования и публикации
     * вызывает адресный callback владельца, передавая
     * идентификатор изменившегося порта.</p>
     *
     * <p>Обычное изменение режима не приводит
     * к непосредственному отзыву физической
     * привязки соответствующего порта.</p>
     *
     * <p>Исключения при выполнении операций
     * не подавляются. Уже записанное изменение
     * конфигурации автоматически не откатывается.</p>
     *
     * <p>При ошибке согласования или публикации
     * последующий callback владельца
     * не вызывается.</p>
     *
     * @param portId идентификатор предметного порта,
     *               режим которого был изменён
     * @throws NullPointerException если идентификатор
     *                              равен {@code null}
     */
    private void handleItemPortConfigurationChanged(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        this.context.markDirty().run();

        MachineResourceChanges changes = new MachineResourceChanges();
        this.synchronizeExposedItemPorts(Collections.emptySet(), changes);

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
     * Сохраняет содержимое внутреннего
     * предметного хранилища механизма.
     *
     * <p>Создаёт дочернюю секцию
     * {@code item_storage} и делегирует
     * сериализацию содержимого предметному
     * хранилищу.</p>
     *
     * <p>Использует стандартный формат
     * сериализации хранилища NeoForge
     * с позиционным списком предметных стаков
     * в секции {@code stacks}.</p>
     *
     * <p>Сохраняет порядок слотов, пустые слоты,
     * предметные ресурсы, их количество
     * и компоненты данных.</p>
     *
     * <p>Не зависит от конфигурации портов,
     * их доступности и готовности runtime.</p>
     *
     * @param output контекст сохранения состояния
     */
    private void saveItemStorage(@NonNull ValueOutput output) {
        ValueOutput outputItemStorage = output.child(ITEM_STORAGE_KEY);
        this.storage.serialize(outputItemStorage);
    }

    /**
     * Восстанавливает содержимое внутреннего
     * предметного хранилища механизма.
     *
     * <p>Читает исходный NBT-тег секции
     * {@code item_storage}, различая отсутствие
     * сохранённых данных и некорректный
     * тип присутствующей секции.</p>
     *
     * <p>При отсутствии секции завершает выполнение,
     * сохраняя текущее содержимое хранилища.</p>
     *
     * <p>Если присутствующая секция не является
     * {@link CompoundTag}, записывает предупреждение
     * в лог и сохраняет текущее содержимое
     * хранилища без изменений.</p>
     *
     * <p>Для корректного типа секции получает
     * дочерний контекст восстановления
     * с сохранением исходного контекста регистров
     * и делегирует восстановление содержимого
     * предметному хранилищу.</p>
     *
     * <p>Проверка корректности списка предметных
     * стаков, его размера и полноты декодирования,
     * а также защитное копирование восстановленных
     * данных выполняются самим хранилищем.</p>
     *
     * <p>Не выполняет дополнительных предметных
     * операций, не вызывает callbacks
     * и не согласует предоставляемые порты.</p>
     *
     * @param input контекст восстановления состояния
     * @see MachineItemStorage#deserialize(ValueInput)
     */
    private void loadItemStorage(@NonNull ValueInput input) {
        Optional<Tag> sectionOptional = input.read(ITEM_STORAGE_KEY, ExtraCodecs.NBT);
        if (sectionOptional.isEmpty()) {
            return;
        }

        if (!(sectionOptional.get() instanceof CompoundTag)) {
            AstralSpace.LOGGER.warn(
                "Invalid item storage section '{}': expected CompoundTag, got {}",
                ITEM_STORAGE_KEY,
                sectionOptional.get().getClass().getSimpleName()
            );
            return;
        }

        ValueInput inputItemStorage = input.childOrEmpty(ITEM_STORAGE_KEY);
        this.storage.deserialize(inputItemStorage);
    }

    /**
     * Сохраняет текущие режимы настраиваемых
     * предметных портов механизма.
     *
     * <p>Для механизмов с фиксированными режимами
     * портов завершает выполнение без создания
     * секции сохранённых настроек.</p>
     *
     * <p>Получает снимок текущей конфигурации
     * предметных портов и сохраняет его
     * в дочерней секции {@code item_ports}.</p>
     *
     * <p>Каждый режим сохраняется под строковым
     * значением стабильного логического
     * идентификатора соответствующего порта.</p>
     *
     * <p>Для сохранения режима используется
     * точное имя значения перечисления
     * {@link ItemPortMode}, а не его порядковый
     * номер или сетевой код.</p>
     *
     * <p>Не учитывает физическую доступность
     * портов, мировые точки подключения
     * и готовность runtime.</p>
     *
     * @param output контекст сохранения состояния
     */
    private void saveItemPorts(@NonNull ValueOutput output) {
        if (this.portConfiguration == null) {
            return;
        }

        ValueOutput portsOutput = output.child(ITEM_PORTS_KEY);
        Map<ItemPortId, ItemPortMode> currentModes = this.portConfiguration.snapshot();
        for (Map.Entry<ItemPortId, ItemPortMode> entry : currentModes.entrySet()) {
            portsOutput.putString(entry.getKey().value(), entry.getValue().name());
        }
    }

    /**
     * Восстанавливает сохранённые режимы
     * настраиваемых предметных портов.
     *
     * <p>Для механизмов с фиксированными
     * режимами портов завершает выполнение
     * без чтения сохранённых настроек.</p>
     *
     * <p>Восстановление начинается с независимой
     * копии режимов по умолчанию, определённых
     * правилами предметных портов механизма.</p>
     *
     * <p>Затем выполняется чтение секции
     * {@code item_ports} и проверка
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
     *     {@link ItemPortMode#DISABLED};</li>
     *
     *     <li>при некорректном типе значения
     *     конкретного порта для него выбирается
     *     режим {@link ItemPortMode#DISABLED};</li>
     *
     *     <li>при неизвестном строковом имени
     *     режима для соответствующего порта
     *     выбирается режим
     *     {@link ItemPortMode#DISABLED};</li>
     *
     *     <li>если сохранённый режим существует,
     *     но запрещён политикой конкретного
     *     порта, для него выбирается режим
     *     {@link ItemPortMode#DISABLED};</li>
     *
     *     <li>записи неизвестных предметных
     *     портов игнорируются.</li>
     * </ul>
     *
     * <p>Строковые имена режимов интерпретируются
     * в соответствии с точными именами
     * значений {@link ItemPortMode},
     * без преобразования регистра
     * и удаления пробельных символов.</p>
     *
     * <p>После обработки сохранённых данных
     * восстановленные режимы однократно
     * передаются изменяемой конфигурации
     * предметных портов для тихого применения.</p>
     *
     * <p>Поддержка режима
     * {@link ItemPortMode#DISABLED} каждым
     * настраиваемым портом гарантируется
     * при создании предметного участника.</p>
     *
     * <p>Не требует готовности runtime,
     * не проверяет физическую доступность портов,
     * не вызывает callbacks конфигурации
     * и не инвалидирует capabilities.</p>
     *
     * @param input контекст восстановления состояния
     * @see PortConfiguration#restoreModes(Map, PortPolicy)
     */
    private void loadItemPorts(@NonNull ValueInput input) {
        if (this.portConfiguration == null) {
            return;
        }

        Map<ItemPortId, ItemPortMode> restoredModes = new HashMap<>(this.portRules.defaultModes());

        Optional<Tag> sectionOptional = input.read(ITEM_PORTS_KEY, ExtraCodecs.NBT);
        if (sectionOptional.isPresent()) {
            if (!(sectionOptional.get() instanceof CompoundTag compoundTag)) {
                restoredModes.replaceAll((portId, mode) -> ItemPortMode.DISABLED);
            } else {
                for (Map.Entry<ItemPortId, ItemPortMode> entry : restoredModes.entrySet()) {
                    ItemPortId portId = entry.getKey();
                    Tag modeTag = compoundTag.get(portId.value());

                    if (modeTag == null) {
                        continue;
                    }

                    if (modeTag instanceof StringTag(String value)) {
                        ItemPortMode mode;

                        try {
                            mode = ItemPortMode.valueOf(value);
                        } catch (IllegalArgumentException e) {
                            mode = ItemPortMode.DISABLED;
                        }

                        if (!this.portPolicy.canChangeMode(portId, mode)) {
                            mode = ItemPortMode.DISABLED;
                        }

                        entry.setValue(mode);
                    } else {
                        entry.setValue(ItemPortMode.DISABLED);
                    }
                }
            }
        }

        this.portConfiguration.restoreModes(restoredModes, this.portPolicy);
    }

    /**
     * Проверяет соответствие логических идентификаторов
     * предметных портов в правилах и топологии.
     *
     * <p>Множества идентификаторов должны полностью
     * совпадать независимо от порядка их объявления.</p>
     *
     * @param portRules    правила предметных портов
     * @param portTopology топология предметных портов
     * @throws NullPointerException     если любой аргумент
     *                                  равен null
     * @throws IllegalArgumentException если множества
     *                                  идентификаторов
     *                                  не совпадают
     */
    private static void validatePortIds(
        @NonNull PortRules<ItemPortId, ItemPortMode> portRules,
        @NonNull ItemPortTopology portTopology
    )
    {
        Objects.requireNonNull(portRules, "portRules cannot be null");
        Objects.requireNonNull(portTopology, "portTopology cannot be null");

        Set<ItemPortId> rulesPortIds = new HashSet<>(portRules.portIds());
        Set<ItemPortId> topologyPortIds = new HashSet<>(portTopology.portIds());

        if (!rulesPortIds.equals(topologyPortIds)) {
            throw new IllegalArgumentException(
                "Item port rules and topology must contain the same port IDs");
        }
    }

    /**
     * Проверяет допустимые режимы предметных портов
     * при сборке предметного участника.
     *
     * <p>Каждый порт изменяемой конфигурации должен
     * поддерживать режим {@link ItemPortMode#DISABLED},
     * используемый для отключения порта и безопасного
     * восстановления повреждённых сохранённых настроек.</p>
     *
     * <p>Для фиксированной конфигурации дополнительная
     * проверка допустимых режимов не выполняется.</p>
     *
     * @param portRules правила предметных портов
     * @throws IllegalArgumentException если изменяемый
     *                                  порт не поддерживает
     *                                  режим DISABLED
     */
    private static void validateAllowedPortModes(
        @NonNull PortRules<ItemPortId, ItemPortMode> portRules
    )
    {
        if (portRules.configurationType() == PortRules.ConfigurationType.FIXED) {
            return;
        }

        for (Map.Entry<ItemPortId, Set<ItemPortMode>> entry : portRules.allowedModes().entrySet()) {
            ItemPortId portId = entry.getKey();
            Set<ItemPortMode> modes = entry.getValue();

            if (!modes.contains(ItemPortMode.DISABLED)) {
                throw new IllegalArgumentException(
                    "Configurable item port must allow DISABLED mode: " + portId.value());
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
