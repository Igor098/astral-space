package ru.greatdragonx.astralspace.common.item.runtime;

import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.port.EnergyEndpointHandler;
import ru.greatdragonx.astralspace.common.item.port.*;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class ItemRuntimeParticipant implements MachineRuntimeParticipant {
    private final MachineRuntimeContext context;

    private final MachineItemStorage storage;
    private final ItemPortRules portRules;
    private final ItemPortTopology portTopology;
    private final ItemPortRouting portRouting;
    private final ItemPortPolicy portPolicy;
    private final @Nullable ItemPortConfiguration portConfiguration;

    private final Map<ItemPortId, ItemPortHandler> portHandlers;
    private final Map<ItemPortId, ItemEndpointBinding> endpointBindings = new HashMap<>();
    private final Map<ItemPortId, WorldPortPoint> exposedPorts = Collections.emptyMap();

    private final boolean runtimePrepared = false;

    private final BooleanSupplier structureReady;
    private final Predicate<ItemPortPoint> portPhysicallyAvailable;
    private final BiPredicate<ItemPortId, WorldPortPoint> endpointPresent;
    private final Consumer<ItemPortId> onConfigurationChanged;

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
            @NonNull ItemEndpointHandler delegate
        )
        {
            this.portId = Objects.requireNonNull(portId, "portId cannot be null");
            this.worldPoint = Objects.requireNonNull(worldPoint, "worldPoint cannot be null");
            this.handler = new EnergyEndpointHandler(
                delegate,
                () -> ItemRuntimeParticipant.this.isItemEndpointValid(this)
            );
        }
    }

    public ItemRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull ItemPortRules portRules,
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

        ItemPortPolicyFactory.Result policyConfig = ItemPortPolicyFactory.create(
            this.portRules,
            this::isItemPortAvailable,
            this::handleItemPortConfigurationChanged
        );
        this.portPolicy = policyConfig.policy();
        this.portConfiguration = policyConfig.configuration();

        this.portHandlers = this.createItemPortHandlers();
    }

    private boolean isRuntimePrepared() {
        return this.runtimePrepared && this.context.serverContext().getAsBoolean();
    }

    private boolean isItemEndpointValid(
        @NonNull ItemEndpointBinding binding
    )
    {
        return false;
    }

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

    private void handleItemChanged() {
        this.context.markDirty().run();
    }

    private void handleItemPortConfigurationChanged(
        @NonNull ItemPortId portId
    )
    {}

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
        @NonNull ItemPortRules portRules,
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
        @NonNull ItemPortRules portRules
    )
    {
        if (portRules.configurationType() == ItemPortRules.ConfigurationType.FIXED) {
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
}
