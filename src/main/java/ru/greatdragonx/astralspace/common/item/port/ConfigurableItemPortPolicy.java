package ru.greatdragonx.astralspace.common.item.port;

import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Реализация {@link ItemPortPolicy} для предметных портов
 * с настраиваемыми режимами работы.
 *
 * <p>Каждый зарегистрированный порт имеет неизменяемый
 * набор допустимых режимов {@link ItemPortMode}.
 * Текущий режим получается динамически через переданный
 * {@link Function}.</p>
 *
 * <p>Физическая доступность порта определяется отдельно
 * через {@link Predicate} и не зависит от его режима.</p>
 *
 * <p>Если текущий режим отсутствует или не входит в набор
 * допустимых режимов, порт считается отключённым.</p>
 *
 * <p>Для неизвестных идентификаторов портов возвращается
 * {@link ItemPortMode#DISABLED}, а любые операции
 * передачи предметов запрещаются.</p>
 *
 * <p>Конфигурация допустимых режимов копируется
 * при создании политики. Последующие изменения
 * исходных коллекций не влияют на зарегистрированные
 * ограничения.</p>
 *
 * <p>Политика не изменяет пользовательские настройки,
 * не хранит предметы, не выполняет их передачу
 * и не управляет Minecraft capabilities.</p>
 *
 * <p>Политика также не определяет внутренние слоты.
 * Разграничение доступа к входным и выходным
 * слотам выполняется обработчиками механизма
 * с учётом текущего режима порта и маршрутизации.</p>
 */
public final class ConfigurableItemPortPolicy implements ItemPortPolicy {
    private final Map<ItemPortId, Set<ItemPortMode>> allowedModes;
    private final Function<ItemPortId, ItemPortMode> modeProvider;
    private final Predicate<ItemPortId> availability;

    /**
     * Создаёт политику настраиваемых предметных портов.
     *
     * <p>Каждому зарегистрированному порту назначается
     * неизменяемый набор допустимых режимов работы.</p>
     *
     * <p>Переданная конфигурация копируется
     * в неизменяемую карту с неизменяемыми наборами
     * режимов. Изменение исходных коллекций
     * после создания политики не влияет на её состояние.</p>
     *
     * <p>Пустая конфигурация допускается. В этом случае
     * все идентификаторы портов считаются неизвестными.</p>
     *
     * <p>Провайдер текущих режимов и функция проверки
     * доступности сохраняются для динамического
     * обращения во время работы механизма.
     * При создании политики они не вызываются.</p>
     *
     * @param allowedModes допустимые режимы для каждого
     *                     зарегистрированного порта
     * @param modeProvider функция получения текущего
     *                     режима предметного порта
     * @param availability функция проверки физической
     *                     доступности порта
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null},
     *                                  либо конфигурация содержит
     *                                  {@code null} в ключах,
     *                                  наборах или режимах
     * @throws IllegalArgumentException если хотя бы один
     *                                  набор допустимых
     *                                  режимов пуст
     */
    public ConfigurableItemPortPolicy(
        @NonNull Map<ItemPortId, Set<ItemPortMode>> allowedModes,
        @NonNull Function<ItemPortId, ItemPortMode> modeProvider,
        @NonNull Predicate<ItemPortId> availability
    )
    {
        Objects.requireNonNull(modeProvider, "modeProvider cannot be null");
        Objects.requireNonNull(availability, "availability cannot be null");

        this.allowedModes = Objects.requireNonNull(allowedModes, "allowedModes cannot be null")
            .entrySet()
            .stream()
            .collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey,
                entry -> copyAllowedModes(entry.getValue())
            ));
        this.modeProvider = modeProvider;
        this.availability = availability;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Возвращает {@link ItemPortMode#DISABLED},
     * если текущий режим отсутствует либо не разрешён
     * конфигурацией порта.</p>
     *
     * <p>Для неизвестного порта возвращается
     * {@link ItemPortMode#DISABLED} без вызова
     * провайдера текущего режима.</p>
     *
     * <p>Возврат эффективного режима
     * {@link ItemPortMode#DISABLED} не изменяет
     * сохранённую конфигурацию порта и не зависит
     * от наличия этого режима в наборе допустимых режимов.</p>
     *
     * @throws NullPointerException если {@code portId}
     *                              равен {@code null}
     */
    @Override
    public ItemPortMode getMode(@NonNull ItemPortId portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        Set<ItemPortMode> permittedModes = this.allowedModes.get(portId);
        if (permittedModes == null) {
            return ItemPortMode.DISABLED;
        }

        ItemPortMode currentMode = this.modeProvider.apply(portId);
        if (currentMode == null) {
            return ItemPortMode.DISABLED;
        }

        if (!permittedModes.contains(currentMode)) {
            return ItemPortMode.DISABLED;
        }

        return currentMode;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Доступность определяется динамически через
     * переданную функцию проверки.</p>
     *
     * <p>Для неизвестного порта возвращается
     * {@code false} без вызова функции доступности.</p>
     *
     * <p>Метод не обращается к провайдеру текущих
     * режимов портов.</p>
     *
     * @throws NullPointerException если {@code portId}
     *                              равен {@code null}
     */
    @Override
    public boolean isAvailable(@NonNull ItemPortId portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.allowedModes.containsKey(portId)) {
            return false;
        }

        return this.availability.test(portId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет наличие запрошенного режима
     * в неизменяемом наборе допустимых режимов порта.</p>
     *
     * <p>Метод не изменяет текущий режим и не зависит
     * от физической доступности порта.</p>
     *
     * <p>Проверка не вызывает провайдер текущего режима
     * или функцию проверки доступности.</p>
     *
     * @throws NullPointerException если {@code portId}
     *                              или {@code newMode}
     *                              равен {@code null}
     */
    @Override
    public boolean canChangeMode(
        @NonNull ItemPortId portId,
        @NonNull ItemPortMode newMode
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        Set<ItemPortMode> permittedModes = this.allowedModes.get(portId);
        if (permittedModes == null) {
            return false;
        }

        return permittedModes.contains(newMode);
    }

    /**
     * Проверяет и создаёт неизменяемую копию
     * набора допустимых режимов предметного порта.
     *
     * <p>Набор должен содержать хотя бы один режим
     * и не должен содержать {@code null}.</p>
     *
     * <p>Последующие изменения исходного набора
     * не влияют на возвращаемую коллекцию.</p>
     *
     * <p>Порядок элементов возвращаемого набора
     * не гарантируется.</p>
     *
     * @param modes исходный набор допустимых режимов
     * @return неизменяемый набор допустимых режимов
     * @throws NullPointerException     если modes равен
     *                                  {@code null} или
     *                                  содержит {@code null}
     * @throws IllegalArgumentException если набор пуст
     */
    private static @NonNull @Unmodifiable Set<ItemPortMode> copyAllowedModes(
        Set<ItemPortMode> modes
    )
    {
        Objects.requireNonNull(modes, "modes cannot be null");

        if (modes.isEmpty()) {
            throw new IllegalArgumentException("Allowed modes cannot be empty");
        }

        return Set.copyOf(modes);
    }
}
