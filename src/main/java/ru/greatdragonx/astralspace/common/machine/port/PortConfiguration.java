package ru.greatdragonx.astralspace.common.machine.port;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Хранит изменяемую конфигурацию режимов
 * ресурсных портов механизма.
 *
 * <p>Допустимость изменения режимов определяется
 * переданной {@link PortPolicy} независимо
 * от текущей физической доступности портов.</p>
 *
 * <p>При фактическом изменении режима вызывает
 * адресное уведомление владельца конфигурации
 * после записи нового значения.</p>
 *
 * <p>Поддерживает тихое восстановление разрешённых
 * режимов без вызова уведомлений.</p>
 *
 * <p>Конфигурация не управляет физическими
 * привязками, доступностью портов
 * и передачей ресурсов.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @param <M> тип режимов работы портов
 */
public final class PortConfiguration<I extends PortId<M>, M extends Enum<M> & PortMode> {
    private final Map<I, M> currentModes;
    private final M disabledMode;
    private final Consumer<I> onConfigurationChanged;

    /**
     * Создаёт изменяемую конфигурацию режимов
     * ресурсных портов.
     *
     * <p>Начальная карта режимов защитно копируется.
     * Последующие изменения исходной карты
     * не влияют на конфигурацию.</p>
     *
     * <p>Пустая начальная карта допускается.</p>
     *
     * <p>Режим отказа не должен разрешать ни вставку,
     * ни извлечение ресурса.</p>
     *
     * <p>Уведомление об изменении конфигурации
     * при её создании не вызывается.</p>
     *
     * @param initialModes           начальные режимы портов
     * @param disabledMode           режим отказа
     * @param onConfigurationChanged адресное уведомление
     *                               об изменении конфигурации
     * @throws NullPointerException     если один из аргументов,
     *                                  ключ или значение карты
     *                                  равен {@code null}
     * @throws IllegalArgumentException если режим отказа
     *                                  разрешает вставку
     *                                  или извлечение ресурса
     */
    public PortConfiguration(
        @NonNull Map<I, M> initialModes,
        @NonNull M disabledMode,
        @NonNull Consumer<I> onConfigurationChanged
    )
    {
        this.currentModes = new HashMap<>(Map.copyOf(Objects.requireNonNull(
            initialModes,
            "initialModes cannot be null"
        )));
        this.disabledMode = Objects.requireNonNull(disabledMode, "disabledMode cannot be null");
        this.onConfigurationChanged = Objects.requireNonNull(
            onConfigurationChanged,
            "onConfigurationChanged cannot be null"
        );
        if (disabledMode.allowsInsert() || disabledMode.allowsExtract()) {
            throw new IllegalArgumentException("disabledMode must not allow insertion or extraction");
        }
    }

    /**
     * Возвращает сохранённый режим указанного порта.
     *
     * <p>Если идентификатор отсутствует в конфигурации,
     * возвращается заданный режим отказа без добавления
     * новой записи.</p>
     *
     * <p>Чтение режима не изменяет конфигурацию
     * и не вызывает уведомлений.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return сохранённый режим или режим отказа
     * @throws NullPointerException если portId равен {@code null}
     */
    public @NonNull M getMode(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.currentModes.getOrDefault(portId, this.disabledMode);
    }

    /**
     * Возвращает режим отказа, заданный
     * при создании конфигурации.
     *
     * <p>Позволяет определить тип перечисления режимов
     * независимо от содержимого конфигурации.</p>
     *
     * <p>Метод не изменяет конфигурацию
     * и не вызывает уведомлений.</p>
     *
     * @return заданный режим отказа
     */
    public @NonNull M getDisabledMode() {
        return this.disabledMode;
    }

    /**
     * Возвращает неизменяемый снимок сохранённых
     * режимов ресурсных портов.
     *
     * <p>Последующие изменения конфигурации
     * не влияют на ранее полученный снимок.</p>
     *
     * <p>Порядок обхода возвращаемой карты
     * не гарантируется.</p>
     *
     * @return неизменяемая копия текущих режимов
     */
    @Contract(pure = true)
    public @NonNull @Unmodifiable Map<I, M> snapshot() {
        return Map.copyOf(this.currentModes);
    }

    /**
     * Изменяет сохранённый режим ресурсного порта,
     * если изменение разрешено переданной политикой.
     *
     * <p>Запрещённое изменение или повторная установка
     * текущего режима не изменяет конфигурацию
     * и не вызывает уведомлений.</p>
     *
     * <p>При фактическом изменении новый режим сначала
     * записывается в конфигурацию, после чего синхронно
     * вызывается уведомление с идентификатором
     * изменённого порта.</p>
     *
     * <p>Если уведомление выбрасывает исключение,
     * оно передаётся вызывающему коду.
     * Записанный режим не откатывается.</p>
     *
     * @param portId  идентификатор ресурсного порта
     * @param newMode запрашиваемый режим порта
     * @param policy  политика проверки допустимости изменения
     * @return {@code true}, если режим был изменён;
     * иначе {@code false}
     * @throws NullPointerException если один из аргументов
     *                              равен {@code null}
     */
    public boolean changeMode(
        @NonNull I portId,
        @NonNull M newMode,
        @NonNull PortPolicy<I, M> policy
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");
        Objects.requireNonNull(policy, "policy cannot be null");

        if (!policy.canChangeMode(portId, newMode)) {
            return false;
        }

        M currentMode = this.getMode(portId);
        if (currentMode == newMode) {
            return false;
        }

        this.currentModes.put(portId, newMode);
        this.onConfigurationChanged.accept(portId);

        return true;
    }

    /**
     * Восстанавливает разрешённые режимы ресурсных
     * портов без вызова уведомлений об изменении
     * конфигурации.
     *
     * <p>Входная карта проверяется и защитно копируется
     * до первого изменения конфигурации.</p>
     *
     * <p>Записи, запрещённые переданной политикой,
     * игнорируются. Отсутствующие во входной карте
     * режимы сохраняют прежние значения.</p>
     *
     * <p>Допустимый режим может быть записан
     * для отсутствующего в конфигурации порта,
     * включая режим отказа.</p>
     *
     * <p>Исключение политики передаётся вызывающему
     * коду. Уже применённые записи не откатываются.</p>
     *
     * @param restoredModes восстанавливаемые режимы портов
     * @param policy        политика проверки допустимости режимов
     * @throws NullPointerException если один из аргументов,
     *                              ключ или значение карты
     *                              равен {@code null}
     */
    public void restoreModes(@NonNull Map<I, M> restoredModes, @NonNull PortPolicy<I, M> policy) {
        Objects.requireNonNull(policy, "policy cannot be null");

        Map<I, M> validatedModes = Map.copyOf(Objects.requireNonNull(
            restoredModes,
            "restoredModes cannot be null"
        ));

        for (Map.Entry<I, M> entry : validatedModes.entrySet()) {
            if (!policy.canChangeMode(entry.getKey(), entry.getValue())) {
                continue;
            }

            this.currentModes.put(entry.getKey(), entry.getValue());
        }
    }
}
