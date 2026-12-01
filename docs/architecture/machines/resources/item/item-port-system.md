# Предметные порты (Item)

**Статус:** согласованные целевые технические контракты A.4.1–A.4.6 (2026-11-28); Java-реализация и тесты впереди.  
**Область:** common/item/port, девять компонентов идентичности, режимов, правил, политики, конфигурации и фабрики.  
**Связанные решения:** [AS-MACHINE-030](../../decisions/AS-MACHINE-030.md), [AS-MACHINE-029](../../decisions/AS-MACHINE-029.md), [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md).  
**Источник:** [сохранённое решение PR #8, 9cd0bcf](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-030.md) и согласованная спецификация A.1–A.4 владельца.

## Назначение и границы

Каноническая техническая спецификация девяти компонентов из [предметной архитектуры A.2](item-system.md#целевая-архитектура-предметной-подсистемы-a2). Переиспользуются принципы [FE-портов](../energy/energy-port-system.md), но Item-контракты самостоятельны. Сигнатуры ниже — согласованный API, не компилируемая реализация. Порядок жизненного цикла — [machine-lifecycle.md](../../core/machine-lifecycle.md); [Предметное хранилище](item-storage-system.md) спроектировано; конкретный Item-runtime, маршруты, обработчики и физическая интеграция остаются предметом A.6–A.9. Не выводить из аналогии с FE новые методы или гарантии.

## A.4.1. ItemPortId и ItemPortMode

```java
public record ItemPortId(String value) {}

public enum ItemPortMode {
    INPUT, OUTPUT, DISABLED, SERVICE;
    public boolean allowsInsert();
    public boolean allowsExtract();
}
```

ID по аналогии с EnergyPortId/FluidPortId: null → NPE; isBlank или неравенство strip → IAE. Не нормализовать: регистр и внутренние пробелы сохраняются; равенство/hashCode по строке внутри собственного типа. Уникальность — ответственность rules/routing/topology; не мировая позиция, грань или режим. `machine_name.port_name` — соглашение, не валидация. Строки Energy и Item могут совпадать, типы и NBT-секции независимы.

| Режим | allowsInsert | allowsExtract | Маршрут |
|---|---|---|---|
| INPUT | true | false | Разрешённые входные слоты |
| OUTPUT | false | true | Выходные слоты |
| DISABLED | false | false | Нет |
| SERVICE | false | true | Явно разрешённые входные слоты |

Ровно один режим на порт. Нет BOTH/ABSENT; конструктивное отсутствие не DISABLED. SERVICE пассивный, не обычный OUTPUT и не извлечение уже оплаченного ресурса. Дополнительные enum-методы не нужны. NBT — точное name()/valueOf(), GUI — явный MachinePortDataCodec, ordinal не формат. Числовые Item-коды ещё не утверждены.

## A.4.2. ItemPortRule и ItemPortRules

```java
public record ItemPortRule(
    @NonNull ItemPortId portId,
    @NonNull ItemPortMode defaultMode,
    @NonNull Set<ItemPortMode> allowedModes
) {
    public boolean allowsMode(@NonNull ItemPortMode mode);
}

public record ItemPortRules(
    @NonNull ConfigurationType configurationType,
    @NonNull List<ItemPortRule> rules
) {
    public enum ConfigurationType { FIXED, CONFIGURABLE }
    public @NonNull @Unmodifiable List<ItemPortId> portIds();
    public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> defaultModes();
    public @NonNull @Unmodifiable Map<ItemPortId, Set<ItemPortMode>> allowedModes();
}
```

ItemPortRule: null аргументы/элементы → NPE; пустой allowedModes и default вне набора → IAE; Set.copyOf. allowsMode только membership, null NPE.

ItemPortRules: List.copyOf, уникальные ID по equals (дубликат IAE), порядок rules/portIds сохраняется, все включая DISABLED, карты без гарантии порядка. Результаты неизменяемые, вложенные sets тоже. Равенство record учитывает значения и порядок списка. FIXED ровно один режим у каждого порта; CONFIGURABLE минимум два. Пустые правила обоих типов допустимы. Смешанный тип на уровне одного контура пока не поддерживается. Не проверять физическую топологию, маршруты и хранилище.

**Важное уточнение:** DISABLED у каждого CONFIGURABLE-порта обязателен на уровне владельца при сборке предметного контура (A.8), НЕ ItemPortRule, ItemPortRules, политики или фабрики. Rules без DISABLED сами по себе допустимы, полноценная машина — нет. Симметрично FE.

## A.4.3. ItemPortPolicy

```java
public interface ItemPortPolicy {
    ItemPortMode getMode(@NonNull ItemPortId portId);
    boolean isAvailable(@NonNull ItemPortId portId);
    boolean canChangeMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode);
    default boolean allowsInsert(@NonNull ItemPortId portId);
    default boolean allowsExtract(@NonNull ItemPortId portId);
}
```

- getMode не зависит от доступности; неизвестный ID → DISABLED; isAvailable/canChangeMode → false. Null всех обязательных аргументов NPE.
- isAvailable независимо от режима (DISABLED может быть физически доступен). canChangeMode независимо от доступности: FIXED всегда false, CONFIGURABLE membership, включая текущий режим.
- Default-методы после проверки ID используют `isAvailable && getMode().allowsInsert/allowsExtract` с коротким замыканием. Политика не мутирует настройки, не передаёт ресурсы, не выбирает маршрут, не владеет миром/runtime/инвалидацией. Проверять динамически при каждой операции, не кешировать разрешения.
- Нет hasPort/allowsService/универсального ResourcePortPolicy. Предикат доступности использует подготовленность Item-runtime, не исключительно OPEN; внешний endpoint проверяет полный допуск по A.3. Точный предикат A.8.

## A.4.4. ItemPortConfiguration

```java
public final class ItemPortConfiguration {
    private final Map<ItemPortId, ItemPortMode> currentModes;
    private final Consumer<ItemPortId> onConfigurationChanged;

    public ItemPortConfiguration(
        @NonNull Map<ItemPortId, ItemPortMode> initialModes,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    );
    public @NonNull ItemPortMode getMode(@NonNull ItemPortId portId);
    @Contract(pure = true)
    public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> snapshot();
    public boolean changeMode(@NonNull ItemPortId portId,
        @NonNull ItemPortMode newMode, @NonNull ItemPortPolicy policy);
    public void restoreModes(@NonNull Map<ItemPortId, ItemPortMode> restoredModes,
        @NonNull ItemPortPolicy policy);
}
```

Конструктор: HashMap из защитной Map.copyOf; пустая карта допустима; null карты, ключа, значения, callback → NPE. Нет внешних эффектов конструктора/чтения. getMode отсутствующего ID → DISABLED без добавления. snapshot независимая неизменяемая копия, не live view. Политика передаётся при изменении, не в конструкторе (избегаем цикла зависимостей).

changeMode:

1. Проверить аргументы.
2. Проверить policy.canChangeMode.
3. Сравнить с текущим. Запрещённый/повторный → false без побочных эффектов.
4. Записать новый режим.
5. Синхронно вызвать адресный callback ровно один раз после записи, затем true.

При исключении callback проброс, режим остаётся записан, автоматический откат/повтор отсутствуют. Обработка несогласованности инфраструктуры — владелец, A.8. Недоступность не запрещает допустимое изменение на уровне конфигурации (владелец проверяет runtime). Известный политике, но отсутствующий в карте ID можно добавить; установка ему DISABLED — no-op. Неизвестный политике ID отклоняется.

restoreModes:

- Предварительная Map.copyOf всей карты (null отклоняется до изменений).
- Применить допустимые записи, игнорировать неизвестные/запрещённые, сохранить остальные (частичное обновление, пустая карта no-op); может явно добавить DISABLED.
- Без callback, NBT, dirty, мира, lifecycle; исключение политики пробрасывается, общая атомарность всех записей при таком исключении не обещается.
- Владелец NBT каждый раз формирует полную карту с defaults, повреждённые/запрещённые заменяет DISABLED.
- Не добавлять setMode/reset/clear/remove/serialize/deserialize и конкурентные коллекции; последовательный игровой поток, сетевой владелец обеспечивает контекст.

## A.4.5. FixedItemPortPolicy и ConfigurableItemPortPolicy

```java
public final class FixedItemPortPolicy implements ItemPortPolicy {
    private final Map<ItemPortId, ItemPortMode> modes;
    private final Predicate<ItemPortId> availability;
    public FixedItemPortPolicy(@NonNull Map<ItemPortId, ItemPortMode> modes,
        @NonNull Predicate<ItemPortId> availability);
    // overrides getMode, isAvailable, canChangeMode
}

public final class ConfigurableItemPortPolicy implements ItemPortPolicy {
    private final Map<ItemPortId, Set<ItemPortMode>> allowedModes;
    private final Function<ItemPortId, ItemPortMode> modeProvider;
    private final Predicate<ItemPortId> availability;
    public ConfigurableItemPortPolicy(
        @NonNull Map<ItemPortId, Set<ItemPortMode>> allowedModes,
        @NonNull Function<ItemPortId, ItemPortMode> modeProvider,
        @NonNull Predicate<ItemPortId> availability
    );
    // overrides getMode, isAvailable, canChangeMode
}
```

Обе final, без общей абстрактной базы; наследуют default-методы. Защитные неизменяемые карты, для configurable глубокая копия sets. Пустая карта допустима; null аргументы/ключи/значения/элементы NPE; пустой allowedModes set IAE, singleton и набор без DISABLED допустимы у низкоуровневой политики. Конструкторы не вызывают зависимости.

**Fixed:** getMode из modes или DISABLED, не вызывает availability; isAvailable сначала containsKey, затем predicate; canChangeMode после null-check всегда false. Все четыре одиночных режима допустимы.

**Configurable:** getMode сначала ищет allowedModes; неизвестный → DISABLED без вызова provider. Иначе provider динамически; null/недопустимый → эффективный DISABLED даже если сам DISABLED не входит в набор (не меняет конфигурацию и не разрешает change). isAvailable только known + predicate, не provider. canChangeMode только membership, без provider/availability. Неизвестные порты не вызывают внешних зависимостей. Исключения provider/predicate пробрасываются, не заменяются DISABLED/false. Function ограничивает зависимость чтением; не передавать полную mutable configuration.

## A.4.6. ItemPortPolicyFactory

```java
public final class ItemPortPolicyFactory {
    private ItemPortPolicyFactory();

    public record Result(
        @NonNull ItemPortPolicy policy,
        @Nullable ItemPortConfiguration configuration
    ) {}

    public static @NonNull Result create(
        @NonNull ItemPortRules rules,
        @NonNull Predicate<ItemPortId> availability,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    );
}
```

- Все аргументы обязательны, включая callback для FIXED (можно no-op). Result проверяет non-null policy, не instanceof/соответствие вручную собранной пары.
- FIXED: FixedItemPortPolicy(defaultModes, availability), configuration=null.
- CONFIGURABLE: новая ItemPortConfiguration(defaultModes, callback), ConfigurableItemPortPolicy(allowedModes, configuration::getMode, availability), вернуть именно связанную пару.
- Пустые правила поддерживаются обоих типов (для configurable — пустая конфигурация). Каждый вызов создаёт независимые экземпляры; shared immutable rules допустимы, кеш результата нет.
- Не вызывать callback/availability при создании. Не проверять DISABLED (владелец A.8), не создавать storage/handlers/топологию, не регистрировать участников, не открывать runtime, не читать NBT.

## Границы дальнейшей интеграции и проверки

- Девять компонентов полностью спроектированы, остальные девять компонентов первоначальной структуры остаются предварительным направлением [A.2](item-system.md#целевая-архитектура-предметной-подсистемы-a2). Контракты владельца, подготовленности Item-runtime, обычных ресурсных событий, физических endpoints и NBT не считаются утверждёнными реализациями.
- В [Coal Generator Mk I](../../generators/coal-generator-mk1.md) разрешены INPUT/SERVICE/DISABLED, не OUTPUT; это ограничение конкретной машины, не универсальная семантика ItemPortMode.
- A.4.7 — девять независимых JUnit 5 классов в common/item/port, 196 проектных сценариев и обязательная регрессия энергетических аналогов. Полная матрица — [A.4.7](../../test-matrix.md#a4--девять-item-компонентов). Происхождение ID — [сохранённая матрица PR #8](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md). Наличие спецификации не означает наличия Java-кода, тестов или нового результата их выполнения.
