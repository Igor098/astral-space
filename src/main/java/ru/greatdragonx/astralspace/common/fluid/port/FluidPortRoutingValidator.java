package ru.greatdragonx.astralspace.common.fluid.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankDefinition;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankId;
import ru.greatdragonx.astralspace.common.fluid.storage.FluidTankRole;
import ru.greatdragonx.astralspace.common.machine.port.PortRule;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.*;


/**
 * Валидатор конфигурации маршрутов жидкостных портов
 * механизма.
 *
 * <p>Проверяет соответствие маршрутов {@link FluidPortRoute}
 * определениям резервуаров {@link FluidTankDefinition}
 * и декларативным правилам {@link PortRules}.</p>
 *
 * <p>Множество идентификаторов портов в конфигурации
 * маршрутизации должно точно совпадать с множеством
 * идентификаторов портов, объявленных в правилах.</p>
 *
 * <p>Для каждого идентификатора резервуара, указанного
 * в маршрутах, проверяется его существование и совместимость
 * роли с назначением маршрута.</p>
 *
 * <p>Применяются следующие правила:</p>
 *
 * <ul>
 *     <li>Входной маршрут допускает резервуары
 *         с ролями {@link FluidTankRole#INPUT}
 *         и {@link FluidTankRole#BIDIRECTIONAL}.</li>
 *     <li>Выходной маршрут допускает резервуары
 *         с ролями {@link FluidTankRole#OUTPUT}
 *         и {@link FluidTankRole#BIDIRECTIONAL}.</li>
 *     <li>Сервисный маршрут допускает только резервуары
 *         с ролью {@link FluidTankRole#INPUT}.</li>
 * </ul>
 *
 * <p>Для каждого разрешённого активного режима порта
 * соответствующий список резервуаров должен быть
 * непустым. Если режим запрещён правилами порта,
 * соответствующий список должен быть пустым.</p>
 *
 * <p>Режим {@link FluidPortMode#DISABLED} не имеет
 * собственного списка резервуаров и не требует
 * отдельного маршрута.</p>
 *
 * <p>Идентификаторы резервуаров должны быть уникальными
 * среди определений резервуаров и внутри каждого
 * отдельного списка маршрута.</p>
 *
 * <p>Один резервуар может присутствовать в нескольких
 * списках маршрута, если его роль совместима
 * с назначением каждого из них.</p>
 *
 * <p>Валидатор не учитывает текущие режимы портов,
 * их физическую доступность или расположение.
 * Не изменяет переданные данные, не создаёт
 * резервуары и не выполняет передачу жидкости.</p>
 *
 * @see FluidPortRouting
 * @see FluidPortRoute
 * @see PortRules
 * @see FluidTankDefinition
 * @see FluidTankRole
 */
public final class FluidPortRoutingValidator {
    private FluidPortRoutingValidator() {
    }

    /**
     * Проверяет корректность конфигурации маршрутов
     * относительно определений резервуаров
     * и декларативных правил жидкостных портов.
     *
     * <p>Идентификаторы резервуаров в переданных
     * определениях должны быть уникальными.</p>
     *
     * <p>Множество идентификаторов портов, содержащихся
     * в карте маршрутов, должно точно совпадать
     * с множеством идентификаторов портов,
     * объявленных в правилах.</p>
     *
     * <p>Для каждого порта проверяется существование
     * резервуаров, уникальность их идентификаторов
     * внутри каждого списка и совместимость ролей
     * с назначением соответствующего маршрута.</p>
     *
     * <p>Входной, выходной и сервисный маршруты
     * дополнительно проверяются на соответствие
     * разрешённым режимам конкретного порта.</p>
     *
     * <p>Пустая карта маршрутов допускается,
     * если правила не содержат портов,
     * а определения резервуаров корректны.</p>
     *
     * <p>Проверка не зависит от текущих режимов
     * и физической доступности портов.
     * Переданные коллекции не изменяются.</p>
     *
     * <p>Если проверка завершилась без исключения,
     * конфигурация считается корректной.</p>
     *
     * @param routes          маршруты жидкостных портов
     * @param tankDefinitions определения внутренних резервуаров
     * @param rules           декларативные правила жидкостных портов
     * @throws NullPointerException     если любой обязательный аргумент,
     *                                  ключ или значение карты маршрутов
     *                                  либо элемент списка определений
     *                                  равен {@code null}
     * @throws IllegalArgumentException если обнаружены повторяющиеся
     *                                  идентификаторы резервуаров,
     *                                  неизвестные резервуары,
     *                                  несовместимые роли,
     *                                  несоответствие идентификаторов
     *                                  портов или их маршрутов
     *                                  декларативным правилам
     */
    public static void validate(
        @NonNull Map<FluidPortId, FluidPortRoute> routes,
        @NonNull List<FluidTankDefinition> tankDefinitions,
        @NonNull PortRules<FluidPortId, FluidPortMode> rules
    )
    {
        Objects.requireNonNull(routes, "routes cannot be null");
        Objects.requireNonNull(tankDefinitions, "tankDefinitions cannot be null");
        Objects.requireNonNull(rules, "rules cannot be null");

        routes.forEach((portId, route) -> {
            Objects.requireNonNull(portId, "portId cannot be null");
            Objects.requireNonNull(route, "route cannot be null");
        });

        Map<FluidTankId, FluidTankDefinition> definitions = new HashMap<>();

        for (FluidTankDefinition definition : tankDefinitions) {
            Objects.requireNonNull(definition, "definition cannot be null");

            FluidTankDefinition previous = definitions.putIfAbsent(definition.id(), definition);

            if (previous != null) {
                throw new IllegalArgumentException("Duplicate fluid tank id '%s'".formatted(
                    definition.id().value()));
            }
        }

        Set<FluidPortId> rulePortIds = new HashSet<>(rules.portIds());
        Set<FluidPortId> routePortIds = routes.keySet();

        if (!rulePortIds.equals(routePortIds)) {
            throw new IllegalArgumentException(
                "Fluid port rules and routing must contain the same port IDs");
        }

        for (PortRule<FluidPortId, FluidPortMode> rule : rules.rules()) {
            FluidPortId portId = rule.portId();
            FluidPortRoute route = routes.get(portId);

            validateTankIds(
                portId,
                route.inputTanks(),
                definitions,
                EnumSet.of(FluidTankRole.INPUT, FluidTankRole.BIDIRECTIONAL)
            );
            validateModeRoute(rule, FluidPortMode.INPUT, route.inputTanks());

            validateTankIds(
                portId,
                route.outputTanks(),
                definitions,
                EnumSet.of(FluidTankRole.OUTPUT, FluidTankRole.BIDIRECTIONAL)
            );
            validateModeRoute(rule, FluidPortMode.OUTPUT, route.outputTanks());

            validateTankIds(
                portId,
                route.serviceTanks(),
                definitions,
                EnumSet.of(FluidTankRole.INPUT)
            );
            validateModeRoute(rule, FluidPortMode.SERVICE, route.serviceTanks());
        }
    }

    /**
     * Проверяет корректность списка резервуаров
     * отдельного направления маршрутизации
     * жидкостного порта.
     *
     * <p>Каждый идентификатор должен быть уникальным
     * в пределах проверяемого списка и соответствовать
     * существующему определению резервуара.</p>
     *
     * <p>Роль каждого резервуара должна входить
     * в множество допустимых ролей
     * для проверяемого направления маршрутизации.</p>
     *
     * <p>Уникальность идентификаторов проверяется
     * только внутри переданного списка.
     * Присутствие одного резервуара в других списках
     * маршрута не запрещается.</p>
     *
     * <p>Пустой список идентификаторов допускается.
     * Соответствие его содержимого разрешённым режимам
     * порта проверяется отдельно.</p>
     *
     * <p>Идентификатор порта используется для
     * формирования диагностических сообщений
     * при обнаружении некорректной конфигурации.</p>
     *
     * <p>Метод не изменяет переданные коллекции
     * и определения резервуаров.</p>
     *
     * @param portId          идентификатор проверяемого порта
     * @param tankIds         идентификаторы резервуаров маршрута
     * @param tankDefinitions определения резервуаров,
     *                        индексированные по идентификаторам
     * @param allowedRoles    допустимые роли резервуаров
     *                        для проверяемого маршрута
     * @throws IllegalArgumentException если идентификатор
     *                                  резервуара повторяется,
     *                                  резервуар отсутствует
     *                                  или имеет недопустимую роль
     */
    private static void validateTankIds(
        @NonNull FluidPortId portId,
        @NonNull List<FluidTankId> tankIds,
        @NonNull Map<FluidTankId, FluidTankDefinition> tankDefinitions,
        @NonNull Set<FluidTankRole> allowedRoles
    )
    {
        Set<FluidTankId> uniqueTankIds = new HashSet<>();

        for (FluidTankId tankId : tankIds) {
            if (!uniqueTankIds.add(tankId)) {
                throw new IllegalArgumentException("Duplicate fluid tank '%s' in port '%s'".formatted(tankId.value(),
                    portId.value()
                ));
            }
            FluidTankDefinition definition = tankDefinitions.get(tankId);
            if (definition == null) {
                throw new IllegalArgumentException("Unknown fluid tank '%s' in port '%s'".formatted(tankId.value(),
                    portId.value()
                ));
            }

            FluidTankRole role = definition.role();
            if (!allowedRoles.contains(role)) {
                throw new IllegalArgumentException(
                    "Fluid tank '%s' with role '%s' is not allowed in port '%s'".formatted(
                        tankId.value(),
                        role.name(),
                        portId.value()
                    ));
            }
        }
    }

    /**
     * Проверяет соответствие списка резервуаров
     * декларативным правилам жидкостного порта.
     *
     * <p>Если указанный режим разрешён правилом порта,
     * соответствующий список резервуаров должен
     * содержать хотя бы один идентификатор.</p>
     *
     * <p>Если указанный режим запрещён правилом порта,
     * соответствующий список резервуаров
     * должен быть пустым.</p>
     *
     * <p>Метод предназначен для проверки маршрутов
     * режимов {@link FluidPortMode#INPUT},
     * {@link FluidPortMode#OUTPUT} и
     * {@link FluidPortMode#SERVICE}.</p>
     *
     * <p>Режим {@link FluidPortMode#DISABLED}
     * не имеет собственного списка резервуаров
     * и отдельно не проверяется.</p>
     *
     * <p>Метод не учитывает текущий режим
     * или физическую доступность порта.
     * Существование резервуаров, уникальность
     * их идентификаторов и совместимость ролей
     * проверяются отдельно.</p>
     *
     * @param rule    декларативное правило жидкостного порта
     * @param mode    проверяемый режим порта
     * @param tankIds идентификаторы резервуаров
     *                соответствующего маршрута
     * @throws IllegalArgumentException если разрешённому режиму
     *                                  соответствует пустой список
     *                                  либо запрещённому режиму
     *                                  соответствует непустой список
     */
    private static void validateModeRoute(
        @NonNull PortRule<FluidPortId, FluidPortMode> rule,
        @NonNull FluidPortMode mode,
        @NonNull List<FluidTankId> tankIds
    )
    {
        boolean allowed = rule.allowsMode(mode);

        if (allowed && tankIds.isEmpty()) {
            throw new IllegalArgumentException(
                "Allowed mode '%s' requires a non-empty route in port '%s'".formatted(
                    mode.name(),
                    rule.portId().value()
                ));
        }

        if (!allowed && !tankIds.isEmpty()) {
            throw new IllegalArgumentException(
                "Disallowed mode '%s' requires an empty route in port '%s'".formatted(
                    mode.name(),
                    rule.portId().value()
                ));
        }
    }
}
