package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.machine.port.PortRules;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Фабрика компонентов управления режимами
 * предметных портов.
 *
 * <p>Создаёт реализацию {@link ItemPortPolicy}
 * в соответствии с декларативными правилами
 * {@link PortRules}.</p>
 *
 * <p>Для фиксированной конфигурации создаёт только
 * {@link FixedItemPortPolicy}. Для настраиваемой
 * конфигурации создаёт {@link ItemPortConfiguration}
 * и связанную с ней {@link ConfigurableItemPortPolicy}.</p>
 *
 * <p>Каждый вызов фабрики создаёт независимый набор
 * компонентов. Фабрика не хранит изменяемое состояние
 * и не кэширует созданные экземпляры.</p>
 *
 * <p>Фабрика не зависит от игрового мира, конкретного
 * типа механизма, предметного хранилища и маршрутизации
 * предметных портов.</p>
 */
public final class ItemPortPolicyFactory {
    private ItemPortPolicyFactory() {}

    /**
     * Результат создания компонентов управления
     * предметными портами.
     *
     * <p>Содержит обязательную предметную политику
     * и необязательную изменяемую конфигурацию портов.</p>
     *
     * <p>При создании посредством фабрики для фиксированных
     * портов конфигурация отсутствует, а для настраиваемых
     * портов политика связана с возвращаемым экземпляром
     * конфигурации.</p>
     *
     * @param policy        предметная политика
     * @param configuration изменяемая конфигурация портов
     *                      или {@code null}, если она отсутствует
     */
    public record Result(
        @NonNull ItemPortPolicy policy, @Nullable ItemPortConfiguration configuration
    )
    {
        /**
         * Создаёт результат сборки компонентов управления
         * предметными портами.
         *
         * @throws NullPointerException если policy равен
         *                              {@code null}
         */
        public Result {
            Objects.requireNonNull(policy, "policy cannot be null");
        }
    }

    /**
     * Создаёт компоненты управления предметными
     * портами на основании декларативных правил.
     *
     * <p>Для {@link PortRules.ConfigurationType#FIXED}
     * создаёт {@link FixedItemPortPolicy} с режимами
     * по умолчанию. Изменяемая конфигурация отсутствует.</p>
     *
     * <p>Для {@link PortRules.ConfigurationType#CONFIGURABLE}
     * создаёт {@link ItemPortConfiguration} с режимами
     * по умолчанию и {@link ConfigurableItemPortPolicy},
     * использующую разрешённые режимы и актуальное
     * состояние созданной конфигурации.</p>
     *
     * <p>Политика использует переданный предикат для
     * динамической проверки доступности портов.</p>
     *
     * <p>При создании компонентов предикат доступности
     * и callback изменения конфигурации не вызываются.</p>
     *
     * <p>Callback изменения конфигурации обязателен
     * независимо от типа правил, однако для фиксированной
     * конфигурации не используется.</p>
     *
     * <p>При фактическом изменении режима настраиваемого
     * порта callback получает идентификатор этого порта.
     * Уведомление выполняется после сохранения нового
     * режима в созданной конфигурации.</p>
     *
     * <p>Каждый вызов создаёт новые независимые экземпляры
     * компонентов без кэширования и взаимодействия
     * с игровым миром.</p>
     *
     * @param rules                  декларативные правила
     *                               предметных портов
     * @param availability           предикат динамической
     *                               доступности порта
     * @param onConfigurationChanged обработчик фактического
     *                               изменения пользовательской
     *                               конфигурации, принимающий
     *                               идентификатор изменённого
     *                               предметного порта
     * @return результат создания компонентов управления
     * предметными портами
     * @throws NullPointerException если хотя бы один
     *                              аргумент равен {@code null}
     */
    public static @NonNull Result create(
        @NonNull PortRules<ItemPortId, ItemPortMode> rules,
        @NonNull Predicate<ItemPortId> availability,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    )
    {
        Objects.requireNonNull(rules, "rules cannot be null");
        Objects.requireNonNull(availability, "availability cannot be null");
        Objects.requireNonNull(onConfigurationChanged, "onConfigurationChanged cannot be null");

        return switch (rules.configurationType()) {
            case FIXED ->
                new ItemPortPolicyFactory.Result(
                    new FixedItemPortPolicy(
                    rules.defaultModes(),
                    availability
                ), null
                );
            case CONFIGURABLE -> {
                ItemPortConfiguration configuration =
                    new ItemPortConfiguration(rules.defaultModes(), onConfigurationChanged);

                ConfigurableItemPortPolicy policy = new ConfigurableItemPortPolicy(
                    rules.allowedModes(),
                    configuration::getMode,
                    availability
                );

                yield new ItemPortPolicyFactory.Result(policy, configuration);
            }
        };
    }
}
