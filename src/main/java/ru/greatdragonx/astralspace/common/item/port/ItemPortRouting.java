package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotDefinition;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Представляет неизменяемую проверенную конфигурацию
 * маршрутов логических предметных портов механизма.
 *
 * <p>Каждому идентификатору предметного порта
 * сопоставляется описание его маршрутов
 * {@link ItemPortRoute}.</p>
 *
 * <p>При создании конфигурации проверяется соответствие
 * маршрутов определениям внутренних слотов
 * и правилам предметных портов.</p>
 *
 * <p>Семантическая проверка выполняется
 * посредством {@link ItemPortRoutingValidator}.</p>
 *
 * <p>После создания конфигурация не изменяется.
 * Порядок обхода портов не гарантируется,
 * порядок идентификаторов слотов внутри
 * каждого маршрута сохраняется.</p>
 *
 * <p>Конфигурация не определяет текущие режимы
 * или доступность портов, не хранит содержимое
 * слотов и не выполняет передачу предметов.</p>
 */
public final class ItemPortRouting {
    private final Map<ItemPortId, ItemPortRoute> routes;

    /**
     * Создаёт проверенную конфигурацию маршрутов
     * предметных портов.
     *
     * <p>Переданная карта маршрутов защитно копируется.
     * Полученный снимок проверяется на соответствие
     * определениям слотов и правилам портов.</p>
     *
     * <p>После успешной проверки сохраняется только
     * неизменяемая карта маршрутов. Определения слотов
     * и правила портов используются исключительно
     * для валидации конфигурации.</p>
     *
     * <p>Пустая карта маршрутов допускается,
     * если правила не содержат портов,
     * а определения слотов корректны.</p>
     *
     * @param routes          маршруты предметных портов
     * @param slotDefinitions определения внутренних предметных слотов
     * @param rules           правила предметных портов
     * @throws NullPointerException     если любой обязательный аргумент,
     *                                  ключ или значение карты маршрутов
     *                                  либо элемент списка определений
     *                                  равен {@code null}
     * @throws IllegalArgumentException если конфигурация маршрутов
     *                                  не соответствует определениям
     *                                  слотов или правилам портов
     */
    public ItemPortRouting(
        @NonNull Map<ItemPortId, ItemPortRoute> routes,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull PortRules<ItemPortId, ItemPortMode> rules
    )
    {
        Objects.requireNonNull(routes, "routes cannot be null");
        Objects.requireNonNull(slotDefinitions, "slotDefinitions cannot be null");
        Objects.requireNonNull(rules, "rules cannot be null");

        Map<ItemPortId, ItemPortRoute> routesSnapshot = Map.copyOf(routes);

        ItemPortRoutingValidator.validate(routesSnapshot, slotDefinitions, rules);

        this.routes = routesSnapshot;
    }

    /**
     * Возвращает маршрут предметного порта
     * по его логическому идентификатору.
     *
     * <p>Зарегистрированный маршрут возвращается
     * независимо от его содержимого, текущего режима
     * и доступности порта.</p>
     *
     * @param portId идентификатор предметного порта
     * @return маршрут порта либо {@link Optional#empty()},
     * если маршрут с указанным идентификатором отсутствует
     * @throws NullPointerException если portId
     *                              равен {@code null}
     */
    public @NonNull Optional<ItemPortRoute> findRoute(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return Optional.ofNullable(this.routes.get(portId));
    }

    /**
     * Проверяет наличие зарегистрированного маршрута
     * для указанного предметного порта.
     *
     * <p>Маршрут считается существующим даже в том случае,
     * если все его списки слотов пусты.</p>
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если маршрут зарегистрирован,
     * иначе {@code false}
     * @throws NullPointerException если portId
     *                              равен {@code null}
     */
    public boolean hasRoute(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.routes.containsKey(portId);
    }
}
