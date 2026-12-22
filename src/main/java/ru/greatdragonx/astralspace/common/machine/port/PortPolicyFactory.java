package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Фабрика политик и конфигураций ресурсных портов.
 *
 * <p>Создаёт согласованный набор компонентов
 * на основании декларативных правил портов
 * механизма.</p>
 *
 * <p>Для фиксированных портов создаётся только
 * политика. Для настраиваемых портов создаются
 * политика и связанная с ней изменяемая
 * конфигурация.</p>
 *
 * <p>Каждый вызов фабрики создаёт независимый
 * набор компонентов.</p>
 *
 * <p>Фабрика не определяет физическую топологию,
 * маршрутизацию и доступность портов
 * самостоятельно.</p>
 */
public final class PortPolicyFactory {
    private PortPolicyFactory() {}

    /**
     * Результат создания политики и конфигурации
     * ресурсных портов.
     *
     * <p>Политика присутствует всегда.
     * Конфигурация создаётся только для
     * настраиваемых портов.</p>
     *
     * @param <I>           тип идентификаторов ресурсных портов
     * @param <M>           тип режимов работы портов
     * @param policy        созданная политика
     * @param configuration созданная изменяемая конфигурация
     *                      или {@code null} для фиксированных
     *                      портов
     */
    public record Result<I extends PortId<M>, M extends Enum<M> & PortMode>(
        @NonNull PortPolicy<I, M> policy, @Nullable PortConfiguration<I, M> configuration
    )
    {
        /**
         * Создаёт результат работы фабрики.
         *
         * @throws NullPointerException если policy равен
         *                              {@code null}
         */
        public Result {
            Objects.requireNonNull(policy, "policy cannot be null");
        }
    }

    /**
     * Создаёт политику и при необходимости
     * изменяемую конфигурацию ресурсных портов.
     *
     * <p>Для фиксированной конфигурации создаётся
     * {@link FixedPortPolicy} с режимами по умолчанию.
     * Изменяемая конфигурация не создаётся.</p>
     *
     * <p>Для настраиваемой конфигурации создаются
     * {@link PortConfiguration} с начальными режимами
     * и {@link ConfigurablePortPolicy}, использующая
     * эту конфигурацию как источник текущих режимов.</p>
     *
     * <p>Один и тот же режим отказа передаётся
     * всем создаваемым компонентам.</p>
     *
     * <p>Пустые правила портов допускаются.
     * Наличие режима отказа в множествах разрешённых
     * режимов не проверяется фабрикой.</p>
     *
     * <p>При создании компонентов предикат доступности
     * и уведомление об изменении конфигурации
     * не вызываются.</p>
     *
     * <p>Все аргументы обязательны, в том числе
     * уведомление об изменении фиксированной
     * конфигурации, хотя оно не используется.</p>
     *
     * @param <I>                    тип идентификаторов
     *                               ресурсных портов
     * @param <M>                    тип режимов работы портов
     * @param rules                  декларативные правила портов
     * @param disabledMode           режим отказа
     * @param availability           предикат динамической
     *                               проверки доступности портов
     * @param onConfigurationChanged адресное уведомление
     *                               об изменении конфигурации
     * @return согласованный набор созданных компонентов
     * @throws NullPointerException     если один из аргументов
     *                                  равен {@code null}
     * @throws IllegalArgumentException если режим отказа
     *                                  разрешает вставку
     *                                  или извлечение ресурса
     */
    public static <I extends PortId<M>, M extends Enum<M> & PortMode> @NonNull Result<I, M> create(
        @NonNull PortRules<I, M> rules,
        @NonNull M disabledMode,
        @NonNull Predicate<I> availability,
        @NonNull Consumer<I> onConfigurationChanged
    )
    {
        Objects.requireNonNull(rules, "rules cannot be null");
        Objects.requireNonNull(disabledMode, "disabledMode cannot be null");
        Objects.requireNonNull(availability, "availability cannot be null");
        Objects.requireNonNull(onConfigurationChanged, "onConfigurationChanged cannot be null");

        if (disabledMode.allowsInsert() || disabledMode.allowsExtract()) {
            throw new IllegalArgumentException("disabledMode must not allow insertion or extraction");
        }

        return switch (rules.configurationType()) {
            case FIXED -> new PortPolicyFactory.Result<>(
                new FixedPortPolicy<>(
                rules.defaultModes(),
                disabledMode,
                availability
            ), null
            );
            case CONFIGURABLE -> {
                PortConfiguration<I, M> configuration = new PortConfiguration<>(
                    rules.defaultModes(),
                    disabledMode,
                    onConfigurationChanged
                );

                ConfigurablePortPolicy<I, M> policy = new ConfigurablePortPolicy<>(
                    rules.allowedModes(),
                    disabledMode,
                    configuration::getMode,
                    availability
                );

                yield new PortPolicyFactory.Result<>(policy, configuration);
            }
        };
    }
}
