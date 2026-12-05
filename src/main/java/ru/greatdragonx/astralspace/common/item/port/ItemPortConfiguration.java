package ru.greatdragonx.astralspace.common.item.port;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Хранит текущие настройки режимов предметных портов
 * механизма.
 *
 * <p>Начальная конфигурация копируется при создании объекта.
 * Последующие изменения исходного словаря не влияют
 * на сохранённые режимы.</p>
 *
 * <p>Отсутствующие в конфигурации идентификаторы портов
 * возвращают {@link ItemPortMode#DISABLED}.</p>
 *
 * <p>Изменение режимов допускается только после проверки
 * через {@link ItemPortPolicy}. При фактическом изменении
 * режима вызывается переданный обработчик уведомления,
 * получающий идентификатор изменённого порта.
 * Уведомление выполняется после сохранения нового режима.</p>
 *
 * <p>Компонент не выполняет передачу предметов и не отвечает
 * непосредственно за сериализацию NBT или синхронизацию
 * с клиентом.</p>
 */
public final class ItemPortConfiguration {
    private final Map<ItemPortId, ItemPortMode> currentModes;
    private final Consumer<ItemPortId> onConfigurationChanged;

    /**
     * Создаёт хранилище настроек предметных портов.
     *
     * <p>Начальные режимы копируются во внутреннюю изменяемую
     * карту, недоступную вызывающему коду.</p>
     *
     * <p>Обработчик изменений сохраняется, но не вызывается
     * при создании конфигурации. При последующем фактическом
     * изменении режима обработчику передаётся идентификатор
     * изменённого предметного порта.</p>
     *
     * @param initialModes           начальные режимы предметных портов
     * @param onConfigurationChanged обработчик изменения настроек,
     *                               принимающий идентификатор
     *                               изменённого порта
     * @throws NullPointerException если любой аргумент равен
     *                              {@code null} либо начальная
     *                              конфигурация содержит
     *                              {@code null} в ключах или значениях
     */
    public ItemPortConfiguration(
        @NonNull Map<ItemPortId, ItemPortMode> initialModes,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    )
    {
        this.currentModes = new HashMap<>(Map.copyOf(Objects.requireNonNull(
            initialModes,
            "initialModes cannot be null"
        )));
        this.onConfigurationChanged = Objects.requireNonNull(
            onConfigurationChanged,
            "onConfigurationChanged cannot be null"
        );
    }

    /**
     * Возвращает текущий сохранённый режим предметного порта.
     *
     * <p>Если указанный порт отсутствует во внутренней
     * конфигурации, возвращается {@link ItemPortMode#DISABLED}.</p>
     *
     * <p>Метод только читает текущее состояние.
     * Он не проверяет допустимость режима через
     * {@link ItemPortPolicy} и не учитывает физическую
     * доступность порта.</p>
     *
     * <p>Вызов метода не изменяет конфигурацию,
     * не добавляет отсутствующие записи
     * и не вызывает обработчик уведомления.</p>
     *
     * @param portId идентификатор предметного порта
     * @return сохранённый режим порта или
     * {@link ItemPortMode#DISABLED},
     * если запись отсутствует
     * @throws NullPointerException если {@code portId}
     *                              равен {@code null}
     */
    public @NonNull ItemPortMode getMode(
        @NonNull ItemPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        return this.currentModes.getOrDefault(portId, ItemPortMode.DISABLED);
    }

    /**
     * Создаёт неизменяемый снимок текущей конфигурации
     * предметных портов.
     *
     * <p>Возвращаемый словарь содержит все записи,
     * сохранённые во внутренней конфигурации
     * на момент вызова метода.</p>
     *
     * <p>Снимок является независимой копией.
     * Последующие изменения конфигурации не влияют
     * на ранее созданные снимки.</p>
     *
     * <p>Изменение возвращённого словаря запрещено.
     * Попытка выполнить модифицирующую операцию
     * приводит к {@link UnsupportedOperationException}.</p>
     *
     * <p>Метод предназначен, в частности, для получения
     * состояния перед сериализацией и сохранением
     * настроек механизма.</p>
     *
     * @return неизменяемая независимая копия
     * текущих режимов предметных портов
     */
    @Contract(pure = true)
    public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> snapshot() {
        return Map.copyOf(this.currentModes);
    }

    /**
     * Изменяет текущий режим предметного порта,
     * если запрошенная настройка разрешена политикой.
     *
     * <p>Перед изменением проверяется допустимость нового
     * режима через
     * {@link ItemPortPolicy#canChangeMode(ItemPortId, ItemPortMode)}.</p>
     *
     * <p>Если изменение запрещено либо запрошенный режим
     * уже установлен, состояние остаётся прежним,
     * а обработчик изменений не вызывается.</p>
     *
     * <p>При успешном изменении новый режим сохраняется,
     * после чего однократно вызывается обработчик изменения
     * конфигурации с идентификатором изменённого порта.
     * На момент вызова обработчика новый режим уже доступен
     * для чтения.</p>
     *
     * <p>Если обработчик изменения конфигурации выбрасывает
     * исключение, оно передаётся вызывающему коду.
     * Сохранённый режим автоматически не восстанавливается.</p>
     *
     * <p>Метод не выполняет сериализацию настроек
     * и не управляет напрямую Minecraft capabilities.</p>
     *
     * @param portId  идентификатор настраиваемого порта
     * @param newMode запрашиваемый режим порта
     * @param policy  политика, определяющая допустимость
     *                изменения режима
     * @return {@code true}, если режим был изменён;
     * {@code false}, если изменение запрещено
     * или режим уже установлен
     * @throws NullPointerException если {@code portId},
     *                              {@code newMode} или
     *                              {@code policy} равен
     *                              {@code null}
     */
    public boolean changeMode(
        @NonNull ItemPortId portId,
        @NonNull ItemPortMode newMode,
        @NonNull ItemPortPolicy policy
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(newMode, "newMode cannot be null");
        Objects.requireNonNull(policy, "policy cannot be null");

        if (!policy.canChangeMode(portId, newMode)) {
            return false;
        }

        ItemPortMode currentMode = this.getMode(portId);
        if (currentMode == newMode) {
            return false;
        }

        this.currentModes.put(portId, newMode);
        this.onConfigurationChanged.accept(portId);

        return true;
    }

    /**
     * Восстанавливает сохранённые режимы предметных портов.
     *
     * <p>Каждый восстанавливаемый режим проверяется через
     * {@link ItemPortPolicy#canChangeMode(ItemPortId, ItemPortMode)}.
     * Неизвестные порты и запрещённые режимы игнорируются.</p>
     *
     * <p>Порты, отсутствующие в восстановленных данных,
     * сохраняют свои текущие настройки.</p>
     *
     * <p>Перед изменением конфигурации создаётся защитная
     * копия всей переданной карты. Наличие {@code null}
     * в ключах или значениях приводит к отклонению
     * восстановленных данных до изменения конфигурации.</p>
     *
     * <p>Восстановление не вызывает обработчик изменения
     * конфигурации и не выполняет сериализацию NBT.</p>
     *
     * <p>Если политика выбрасывает исключение,
     * оно передаётся вызывающему коду.
     * Уже восстановленные записи не откатываются.</p>
     *
     * @param restoredModes восстановленные режимы портов
     * @param policy        политика проверки допустимых режимов
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     *                              либо карта содержит
     *                              {@code null} в ключах
     *                              или значениях
     */
    public void restoreModes(
        @NonNull Map<ItemPortId, ItemPortMode> restoredModes,
        @NonNull ItemPortPolicy policy
    )
    {
        Objects.requireNonNull(policy, "policy cannot be null");

        Map<ItemPortId, ItemPortMode> validatedModes = Map.copyOf(Objects.requireNonNull(restoredModes,
            "restoredModes cannot be null"
        ));

        for (Map.Entry<ItemPortId, ItemPortMode> entry : validatedModes.entrySet()) {
            if (!policy.canChangeMode(entry.getKey(), entry.getValue())) {
                continue;
            }

            this.currentModes.put(entry.getKey(), entry.getValue());
        }
    }
}
