package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Валидатор согласованности конфигурации
 * ресурсных портов механизма.
 *
 * <p>Проверяет соответствие декларативных правил
 * физической топологии и допустимость режима отказа.</p>
 *
 * <p>Используется при сборке ресурсного контура
 * до создания политик и обработчиков портов.</p>
 *
 * <p>Не изменяет переданные компоненты,
 * не обращается к игровому миру и не проверяет
 * физическую доступность портов, маршрутизацию
 * или состояние runtime.</p>
 *
 * @see PortRules
 * @see PortTopology
 * @see PortPolicyFactory
 */
public final class PortRuntimeValidator {
    private PortRuntimeValidator() {}

    /**
     * Проверяет согласованность декларативных правил
     * и физической топологии ресурсных портов.
     *
     * <p>Множества идентификаторов портов в правилах
     * и топологии должны совпадать независимо
     * от порядка объявления.</p>
     *
     * <p>Режим отказа не должен разрешать ни вставку,
     * ни извлечение ресурса независимо от типа
     * конфигурации портов.</p>
     *
     * <p>Для настраиваемой конфигурации каждый порт
     * должен допускать именно переданный режим отказа.
     * Для фиксированной конфигурации наличие этого
     * режима среди разрешённых не требуется.</p>
     *
     * <p>Пустые согласованные правила и топология
     * допускаются.</p>
     *
     * @param <I>          тип идентификаторов ресурсных портов
     * @param <M>          тип режимов работы портов
     * @param rules        декларативные правила портов
     * @param topology     физическая топология портов
     * @param disabledMode режим отказа
     * @throws NullPointerException     если любой обязательный
     *                                  аргумент равен {@code null}
     * @throws IllegalArgumentException если множества
     *                                  идентификаторов не совпадают,
     *                                  режим отказа разрешает
     *                                  передачу ресурса или
     *                                  настраиваемый порт
     *                                  не допускает этот режим
     */
    public static <I extends PortId<M>, M extends Enum<M> & PortMode> void validate(
        @NonNull PortRules<I, M> rules,
        @NonNull PortTopology<I> topology,
        @NonNull M disabledMode
    )
    {
        Objects.requireNonNull(rules, "rules cannot be null");
        Objects.requireNonNull(topology, "topology cannot be null");
        Objects.requireNonNull(disabledMode, "disabledMode cannot be null");

        Set<I> rulesPortIds = new HashSet<>(rules.portIds());
        Set<I> topologyPortIds = new HashSet<>(topology.portIds());

        if (!rulesPortIds.equals(topologyPortIds)) {
            throw new IllegalArgumentException(
                "Port rules and topology must contain the same port IDs");
        }

        if (disabledMode.allowsInsert() || disabledMode.allowsExtract()) {
            throw new IllegalArgumentException("disabledMode must not allow insertion or extraction");
        }

        if (rules.configurationType() == PortRules.ConfigurationType.FIXED) {
            return;
        }

        for (PortRule<I, M> rule : rules.rules()) {
            if (!rule.allowsMode(disabledMode)) {
                throw new IllegalArgumentException("Configurable port must allow " +
                    disabledMode.name() +
                    " mode: " +
                    rule.portId().value());
            }
        }
    }
}
