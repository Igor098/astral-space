package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotRole;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;

/**
 * Выполняет семантическую проверку конфигурации
 * маршрутов предметных портов механизма.
 *
 * <p>Проверяет соответствие маршрутов определениям
 * внутренних предметных слотов и правилам портов,
 * включая существование и уникальность идентификаторов,
 * допустимость ролей слотов и наличие маршрутов
 * для всех разрешённых активных режимов.</p>
 *
 * <p>Валидация выполняется исключительно
 * на основании переданной конфигурации.</p>
 *
 * <p>Класс не проверяет фактическое содержимое слотов,
 * допустимость конкретных предметов, текущие режимы
 * или физическую доступность портов.</p>
 *
 * <p>Не изменяет переданные структуры данных
 * и не хранит собственного состояния.</p>
 */
public final class ItemPortRoutingValidator {
    private ItemPortRoutingValidator() {}

    /**
     * Проверяет корректность конфигурации маршрутов
     * предметных портов.
     *
     * <p>Идентификаторы всех определений слотов
     * должны быть уникальными, включая определения,
     * не используемые ни одним маршрутом.</p>
     *
     * <p>Множество идентификаторов портов в карте
     * маршрутов должно полностью совпадать
     * с множеством идентификаторов в правилах портов.</p>
     *
     * <p>Каждый идентификатор слота в маршруте
     * должен соответствовать существующему определению.
     * Повторяющиеся идентификаторы внутри отдельного
     * списка маршрута не допускаются.</p>
     *
     * <p>Допустимые роли слотов определяются
     * направлением маршрута:</p>
     *
     * <ul>
     *     <li>INPUT — {@link ItemSlotRole#INPUT};</li>
     *     <li>OUTPUT — {@link ItemSlotRole#OUTPUT};</li>
     *     <li>SERVICE — {@link ItemSlotRole#INPUT}.</li>
     * </ul>
     *
     * <p>Использование одного входного слота
     * одновременно в маршрутах INPUT и SERVICE
     * допускается. Один слот также может использоваться
     * несколькими предметными портами.</p>
     *
     * <p>Каждому разрешённому активному режиму порта
     * должен соответствовать непустой список слотов.
     * Для запрещённого режима соответствующий список
     * должен быть пустым.</p>
     *
     * <p>Проверка учитывает все разрешённые режимы,
     * а не только режим по умолчанию.
     * Режим DISABLED не требует отдельного списка слотов.
     * Обязательность наличия режима DISABLED
     * не проверяется.</p>
     *
     * <p>Не вызывает предикаты допустимости предметов,
     * не проверяет физическую топологию
     * и не изменяет исходную конфигурацию.</p>
     *
     * @param routes          маршруты предметных портов
     * @param slotDefinitions определения внутренних предметных слотов
     * @param rules           правила предметных портов
     * @throws NullPointerException     если любой обязательный аргумент,
     *                                  ключ или значение карты маршрутов
     *                                  либо элемент списка определений
     *                                  равен {@code null}
     * @throws IllegalArgumentException если конфигурация нарушает
     *                                  семантические требования
     *                                  к маршрутизации предметных портов
     */
    public static void validate(
        @NonNull Map<ItemPortId, ItemPortRoute> routes,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull PortRules<ItemPortId, ItemPortMode> rules
    )
    {
        Objects.requireNonNull(routes, "routes cannot be null");
        Objects.requireNonNull(slotDefinitions, "slotDefinitions cannot be null");
        Objects.requireNonNull(rules, "rules cannot be null");
        routes.forEach((portId, route) -> {
            Objects.requireNonNull(portId, "portId cannot be null");
            Objects.requireNonNull(route, "route cannot be null");
        });

        Map<ItemSlotId, ItemSlotDefinition> definitions = new HashMap<>();
        for (ItemSlotDefinition definition : slotDefinitions) {
            Objects.requireNonNull(definition, "definition cannot be null");
            ItemSlotDefinition previous = definitions.putIfAbsent(definition.id(), definition);

            if (previous != null) {
                throw new IllegalArgumentException("Duplicate item slot id '%s'".formatted(
                    definition.id().value()));
            }
        }

        Set<ItemPortId> rulePortIds = new HashSet<>(rules.portIds());
        Set<ItemPortId> routePortIds = routes.keySet();
        if (!rulePortIds.equals(routePortIds)) {
            throw new IllegalArgumentException(
                "Item port rules and routing must contain the same port IDs");
        }

        for (PortRule<ItemPortId, ItemPortMode> rule : rules.rules()) {
            ItemPortId portId = rule.portId();
            ItemPortRoute route = routes.get(portId);

            validateSlotIds(portId, route.inputSlots(), definitions, ItemSlotRole.INPUT);
            validateModeRoute(rule, ItemPortMode.INPUT, route.inputSlots());

            validateSlotIds(portId, route.outputSlots(), definitions, ItemSlotRole.OUTPUT);
            validateModeRoute(rule, ItemPortMode.OUTPUT, route.outputSlots());

            validateSlotIds(portId, route.serviceSlots(), definitions, ItemSlotRole.INPUT);
            validateModeRoute(rule, ItemPortMode.SERVICE, route.serviceSlots());
        }

    }

    /**
     * Проверяет идентификаторы слотов
     * одного направления маршрута предметного порта.
     *
     * <p>Каждый идентификатор должен быть уникальным
     * в пределах переданного списка, соответствовать
     * существующему определению слота и иметь
     * допустимую для данного направления роль.</p>
     *
     * <p>Уникальность идентификаторов проверяется
     * отдельно для каждого списка маршрута.
     * Повторное использование слота в другом
     * списке или маршруте не запрещается.</p>
     *
     * <p>Пустой список допускается.
     * Соответствие его содержимого разрешённым
     * режимам порта проверяется отдельно.</p>
     *
     * @param portId          идентификатор предметного порта
     * @param slotIds         идентификаторы проверяемых слотов
     * @param slotDefinitions определения слотов по их идентификаторам
     * @param allowedRole     допустимая роль слотов
     * @throws IllegalArgumentException если обнаружен повторяющийся
     *                                  или неизвестный идентификатор
     *                                  либо слот имеет недопустимую роль
     */
    private static void validateSlotIds(
        @NonNull ItemPortId portId,
        @NonNull List<ItemSlotId> slotIds,
        @NonNull Map<ItemSlotId, ItemSlotDefinition> slotDefinitions,
        @NonNull ItemSlotRole allowedRole
    )
    {
        Set<ItemSlotId> uniqueSlotIds = new HashSet<>();
        for (ItemSlotId slotId : slotIds) {
            if (!uniqueSlotIds.add(slotId)) {
                throw new IllegalArgumentException("Duplicate item slot '%s' in port '%s'".formatted(slotId.value(),
                    portId.value()
                ));
            }

            ItemSlotDefinition definition = slotDefinitions.get(slotId);
            if (definition == null) {
                throw new IllegalArgumentException("Unknown item slot '%s' in port '%s'".formatted(slotId.value(),
                    portId.value()
                ));
            }

            ItemSlotRole role = definition.role();
            if (role != allowedRole) {
                throw new IllegalArgumentException(
                    "Item slot '%s' with role '%s' is not allowed in port '%s'".formatted(
                        slotId.value(),
                        role.name(),
                        portId.value()
                    ));
            }
        }
    }

    /**
     * Проверяет соответствие списка слотов
     * разрешённому режиму предметного порта.
     *
     * <p>Если режим разрешён правилами порта,
     * соответствующий список слотов должен
     * содержать хотя бы один идентификатор.</p>
     *
     * <p>Если режим не разрешён правилами порта,
     * соответствующий список слотов должен
     * быть пустым.</p>
     *
     * <p>Метод предназначен для проверки маршрутов
     * режимов INPUT, OUTPUT и SERVICE.
     * Для режима DISABLED не применяется.</p>
     *
     * <p>Существование слотов, уникальность
     * их идентификаторов и допустимость ролей
     * проверяются отдельно.</p>
     *
     * @param rule    правило предметного порта
     * @param mode    проверяемый активный режим порта
     * @param slotIds идентификаторы слотов соответствующего направления
     * @throws IllegalArgumentException если список пуст для разрешённого
     *                                  режима или непуст для запрещённого
     */
    private static void validateModeRoute(
        @NonNull PortRule<ItemPortId, ItemPortMode> rule,
        @NonNull ItemPortMode mode,
        @NonNull List<ItemSlotId> slotIds
    )
    {
        boolean allowed = rule.allowsMode(mode);

        if (allowed && slotIds.isEmpty()) {
            throw new IllegalArgumentException(
                "Allowed mode '%s' requires a non-empty route in port '%s'".formatted(
                    mode.name(),
                    rule.portId().value()
                ));
        }

        if (!allowed && !slotIds.isEmpty()) {
            throw new IllegalArgumentException(
                "Disallowed mode '%s' requires an empty route in port '%s'".formatted(
                    mode.name(),
                    rule.portId().value()
                ));
        }
    }
}
