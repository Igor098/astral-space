package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;

import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Реализация {@link PortPolicy} для механизмов
 * с фиксированными режимами ресурсных портов.
 *
 * <p>Каждому зарегистрированному порту назначается
 * неизменяемый режим. Изменение режима после
 * создания политики не допускается.</p>
 *
 * <p>Физическая доступность портов определяется
 * динамически через переданный {@link Predicate}.</p>
 *
 * <p>Для неизвестных портов возвращается заданный
 * режим отказа, а операции передачи ресурсов
 * запрещаются.</p>
 *
 * <p>Конфигурация портов защитно копируется
 * при создании политики.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @param <M> тип режимов работы портов
 */
public final class FixedPortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode> implements
    PortPolicy<I, M>
{
    private final Map<I, M> modes;
    private final M disabledMode;
    private final Predicate<I> availability;

    /**
     * Создаёт политику с фиксированными режимами
     * ресурсных портов.
     *
     * <p>Переданная карта защитно копируется
     * и сохраняется в неизменяемом виде.
     * Пустая карта допускается.</p>
     *
     * <p>Режим отказа не должен разрешать ни вставку,
     * ни извлечение ресурса. Его присутствие
     * в переданной карте не требуется.</p>
     *
     * <p>Предикат доступности не вызывается
     * при создании политики.</p>
     *
     * @param modes        отображение идентификаторов портов
     *                     на их фиксированные режимы
     * @param disabledMode режим отказа для неизвестных портов
     * @param availability предикат динамической проверки
     *                     доступности портов
     * @throws NullPointerException     если один из аргументов,
     *                                  ключ или значение карты
     *                                  равен {@code null}
     * @throws IllegalArgumentException если режим отказа
     *                                  разрешает вставку
     *                                  или извлечение ресурса
     */
    public FixedPortPolicy(
        @NonNull Map<I, M> modes,
        @NonNull M disabledMode,
        @NonNull Predicate<I> availability
    )
    {
        this.modes = Map.copyOf(Objects.requireNonNull(modes, "modes cannot be null"));
        this.disabledMode = Objects.requireNonNull(disabledMode, "disabledMode cannot be null");
        this.availability = Objects.requireNonNull(availability, "availability cannot be null");

        if (disabledMode.allowsInsert() || disabledMode.allowsExtract()) {
            throw new IllegalArgumentException("disabledMode must not allow insertion or extraction");
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>Возвращает фиксированный режим зарегистрированного
     * порта или заданный режим отказа для неизвестного
     * идентификатора.</p>
     *
     * <p>Предикат доступности не вызывается.</p>
     */
    @Override
    public @NonNull M getMode(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.modes.getOrDefault(portId, this.disabledMode);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Для зарегистрированного порта вызывает
     * переданный при создании политики предикат
     * доступности при каждом обращении.</p>
     *
     * <p>Для неизвестного порта возвращает
     * {@code false} без вызова предиката.</p>
     *
     * <p>Проверка не зависит от фиксированного
     * режима порта.</p>
     */
    @Override
    public boolean isAvailable(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.modes.containsKey(portId)) {
            return false;
        }

        return this.availability.test(portId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Изменение режима всегда запрещено,
     * включая повторную установку текущего режима.</p>
     *
     * <p>Предикат доступности не вызывается.</p>
     *
     * @return всегда {@code false}
     */
    @Override
    public boolean canChangeMode(@NonNull I portId, @NonNull M newMode) {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        return false;
    }
}
