package ru.greatdragonx.astralspace.common.machine.port;

import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Реализация {@link PortPolicy} для механизмов
 * с настраиваемыми режимами ресурсных портов.
 *
 * <p>Для каждого зарегистрированного порта определяется
 * неизменяемое множество разрешённых режимов.</p>
 *
 * <p>Текущий режим порта определяется динамически
 * через переданный {@link Function}, а его доступность —
 * через {@link Predicate}.</p>
 *
 * <p>Для неизвестного порта, отсутствующего
 * или недопустимого текущего режима возвращается
 * заданный режим отказа.</p>
 *
 * <p>Политика не хранит пользовательскую конфигурацию
 * и не изменяет режимы портов самостоятельно.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @param <M> тип режимов работы портов
 */
public final class ConfigurablePortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode> implements
    PortPolicy<I, M>
{
    private final Map<I, Set<M>> allowedModes;
    private final M disabledMode;
    private final Function<I, M> modeProvider;
    private final Predicate<I> availability;

    /**
     * Создаёт политику с настраиваемыми режимами
     * ресурсных портов.
     *
     * <p>Переданная карта и содержащиеся в ней
     * множества разрешённых режимов защитно копируются
     * и сохраняются в неизменяемом виде.</p>
     *
     * <p>Пустая карта допускается. Множество разрешённых
     * режимов отдельного порта не может быть пустым.</p>
     *
     * <p>Режим отказа не должен разрешать ни вставку,
     * ни извлечение ресурса. Его присутствие
     * в разрешённых множествах не требуется.</p>
     *
     * <p>Поставщик режима и предикат доступности
     * при создании политики не вызываются.</p>
     *
     * @param allowedModes отображение идентификаторов портов
     *                     на множества разрешённых режимов
     * @param disabledMode режим отказа
     * @param modeProvider поставщик текущих режимов портов
     * @param availability предикат динамической проверки
     *                     доступности портов
     * @throws NullPointerException     если один из аргументов,
     *                                  ключ, значение карты
     *                                  или элемент множества
     *                                  равен {@code null}
     * @throws IllegalArgumentException если множество
     *                                  разрешённых режимов пустое
     *                                  или режим отказа разрешает
     *                                  вставку либо извлечение
     *                                  ресурса
     */
    public ConfigurablePortPolicy(
        @NonNull Map<I, Set<M>> allowedModes,
        @NonNull M disabledMode,
        @NonNull Function<I, M> modeProvider,
        @NonNull Predicate<I> availability
    )
    {
        Objects.requireNonNull(modeProvider, "modeProvider cannot be null");
        Objects.requireNonNull(availability, "availability cannot be null");
        Objects.requireNonNull(disabledMode, "disabledMode cannot be null");

        if (disabledMode.allowsInsert() || disabledMode.allowsExtract()) {
            throw new IllegalArgumentException("disabledMode must not allow insertion or extraction");
        }

        this.allowedModes = Objects.requireNonNull(allowedModes, "allowedModes cannot be null")
            .entrySet()
            .stream()
            .collect(Collectors.toUnmodifiableMap(
                Map.Entry::getKey,
                entry -> copyAllowedModes(entry.getValue())
            ));
        this.modeProvider = modeProvider;
        this.availability = availability;
        this.disabledMode = disabledMode;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Для зарегистрированного порта запрашивает
     * текущий режим у переданного поставщика
     * при каждом вызове метода.</p>
     *
     * <p>Если полученный режим равен {@code null}
     * или не входит в множество разрешённых режимов,
     * возвращается заданный режим отказа.</p>
     *
     * <p>Для неизвестного порта возвращает режим отказа
     * без обращения к поставщику.</p>
     *
     * <p>Предикат доступности не вызывается.</p>
     */
    @Override
    public @NonNull M getMode(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        Set<M> permittedModes = this.allowedModes.get(portId);
        if (permittedModes == null) {
            return this.disabledMode;
        }

        M currentMode = this.modeProvider.apply(portId);
        if (currentMode == null) {
            return this.disabledMode;
        }

        if (!permittedModes.contains(currentMode)) {
            return this.disabledMode;
        }

        return currentMode;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Для зарегистрированного порта вызывает
     * предикат доступности при каждом обращении.</p>
     *
     * <p>Для неизвестного порта возвращает
     * {@code false} без вызова предиката.</p>
     *
     * <p>Поставщик текущего режима не вызывается.</p>
     */
    @Override
    public boolean isAvailable(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.allowedModes.containsKey(portId)) {
            return false;
        }

        return this.availability.test(portId);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет принадлежность запрашиваемого режима
     * множеству разрешённых режимов указанного порта.</p>
     *
     * <p>Повторная установка текущего режима считается
     * допустимой, если режим входит в разрешённое множество.</p>
     *
     * <p>Для неизвестного порта возвращает
     * {@code false}.</p>
     *
     * <p>Поставщик текущего режима и предикат
     * доступности не вызываются.</p>
     */
    @Override
    public boolean canChangeMode(@NonNull I portId, @NonNull M newMode) {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");

        Set<M> permittedModes = this.allowedModes.get(portId);
        if (permittedModes == null) {
            return false;
        }

        return permittedModes.contains(newMode);
    }

    /**
     * Создаёт неизменяемую копию множества
     * разрешённых режимов ресурсного порта.
     *
     * @param <M>   тип режимов работы порта
     * @param modes исходное множество разрешённых режимов
     * @return неизменяемая копия множества
     * @throws NullPointerException     если множество или
     *                                  один из его элементов
     *                                  равен {@code null}
     * @throws IllegalArgumentException если множество пустое
     */
    private static <M extends Enum<M> & PortMode> @NonNull @Unmodifiable Set<M> copyAllowedModes(
        @NonNull Set<M> modes
    )
    {
        Objects.requireNonNull(modes, "modes cannot be null");

        if (modes.isEmpty()) {
            throw new IllegalArgumentException("Allowed modes cannot be empty");
        }

        return Set.copyOf(modes);
    }
}
