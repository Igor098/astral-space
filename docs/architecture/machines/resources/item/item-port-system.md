# Предметные порты (Item)

**Статус:** технические контракты четырнадцати компонентов Item-портов спроектированы; Java-реализация и тесты впереди.  
**Область:** common/item/port: идентичность, режимы, правила, политики, конфигурация, фабрика, маршрутизация, логический и физический обработчики.  
**Связанные решения:** [AS-MACHINE-030](../../decisions/AS-MACHINE-030.md), [AS-MACHINE-029](../../decisions/AS-MACHINE-029.md), [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md).  
**Источник:** [сохранённое решение PR #8, 9cd0bcf](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-030.md) и сохранённая техническая спецификация.

## Назначение и границы

Каноническая техническая спецификация компонентов портов из [предметной архитектуры](item-system.md#целевая-архитектура-предметной-подсистемы). Переиспользуются принципы [FE-портов](../energy/energy-port-system.md), но Item-контракты самостоятельны. Сигнатуры ниже — согласованный API, не компилируемая реализация. Порядок жизненного цикла — [machine-lifecycle.md](../../core/machine-lifecycle.md); [Предметное хранилище](item-storage-system.md) спроектировано; маршрутизация и оба обработчика спроектированы; топология и Item-runtime спроектированы; NBT спроектирован; конкретная интеграция Coal спроектирована. Не выводить из аналогии с FE новые методы или гарантии.

<a id="a41-itemportid-и-itemportmode"></a>

## ItemPortId и ItemPortMode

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

Ровно один режим на порт. Нет BOTH/ABSENT; конструктивное отсутствие не DISABLED. SERVICE пассивный, не обычный OUTPUT и не извлечение уже оплаченного ресурса. Дополнительные enum-методы не нужны. NBT — точное name()/valueOf(), GUI — явный MachinePortDataCodec, ordinal не формат. Целевые Item-коды: null=-1, DISABLED=0, INPUT=1, OUTPUT=2, SERVICE=3; encodeItem/decodeItem в MachinePortDataCodec, неизвестный код IAE. Energy унифицируется с Fluid/Item.

<a id="a42-itemportrule-и-itemportrules"></a>

## ItemPortRule и ItemPortRules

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

**Важное уточнение:** DISABLED у каждого CONFIGURABLE-порта обязателен на уровне владельца при сборке предметного контура, НЕ ItemPortRule, ItemPortRules, политики или фабрики. Rules без DISABLED сами по себе допустимы, полноценная машина — нет. Симметрично FE.

<a id="a43-itemportpolicy"></a>

## ItemPortPolicy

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
- Нет hasPort/allowsService/универсального ResourcePortPolicy. Предикат доступности использует подготовленность Item-runtime, не исключительно OPEN; внешний endpoint проверяет полный допуск по [общему lifecycle](../../core/machine-lifecycle.md). Предикат определён в [сборке владельца](#сборка-владельца-и-item-runtime).

<a id="a44-itemportconfiguration"></a>

## ItemPortConfiguration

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

При исключении callback проброс, режим остаётся записан, автоматический откат/повтор отсутствуют. Обработка несогласованности инфраструктуры — владелец; реакции определены в [контракте событий](#обычные-события-и-ошибки-callbacks). Недоступность не запрещает допустимое изменение на уровне конфигурации (владелец проверяет runtime). Известный политике, но отсутствующий в карте ID можно добавить; установка ему DISABLED — no-op. Неизвестный политике ID отклоняется.

restoreModes:

- Предварительная Map.copyOf всей карты (null отклоняется до изменений).
- Применить допустимые записи, игнорировать неизвестные/запрещённые, сохранить остальные (частичное обновление, пустая карта no-op); может явно добавить DISABLED.
- Без callback, NBT, dirty, мира, lifecycle; исключение политики пробрасывается, общая атомарность всех записей при таком исключении не обещается.
- Владелец NBT каждый раз формирует полную карту с defaults, повреждённые/запрещённые заменяет DISABLED; [формат сохранения](../../core/persistence-and-networking.md#сохранение-предметного-контура).
- Не добавлять setMode/reset/clear/remove/serialize/deserialize и конкурентные коллекции; последовательный игровой поток, сетевой владелец обеспечивает контекст.

<a id="a45-fixeditemportpolicy-и-configurableitemportpolicy"></a>

## FixedItemPortPolicy и ConfigurableItemPortPolicy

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

<a id="a46-itemportpolicyfactory"></a>

## ItemPortPolicyFactory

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
- Не вызывать callback/availability при создании. Не проверять DISABLED (ответственность владельца), не создавать storage/handlers/топологию, не регистрировать участников, не открывать runtime, не читать NBT.

## ItemPortRoute

Неизменяемое описание связей одного логического Item-порта с внутренними слотами. Пакет `ru.greatdragonx.astralspace.common.item.port`; основа — [FluidPortRoute](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRoute.java).

```java
public record ItemPortRoute(
    @NonNull List<ItemSlotId> inputSlots,
    @NonNull List<ItemSlotId> outputSlots,
    @NonNull List<ItemSlotId> serviceSlots
) {}
```

- `inputSlots` — слоты для вставки в INPUT; `outputSlots` — слоты для обычного извлечения в OUTPUT; `serviceSlots` — явно разрешённые входные слоты для сервисного извлечения в SERVICE. DISABLED не имеет собственного списка.
- Каждый список защитно копируется через `List.copyOf()`; порядок сохраняется, последующие изменения исходных списков не влияют на маршрут, accessors возвращают неизменяемые списки. Пустые списки допустимы, в том числе все три пустые. Null списка или элемента → NullPointerException.
- Конструктор не удаляет повторы и не проверяет существование ID, роли слотов или допустимые режимы. Семантическая проверка принадлежит [ItemPortRoutingValidator](#itemportroutingvalidator). Один входной слот может одновременно присутствовать в inputSlots и serviceSlots.
- Стандартные accessors, equals, hashCode и toString record; равенство учитывает содержимое и порядок списков. Дополнительные методы, поля и зависимости от хранилища/политики не нужны.
- Маршрут не хранит предметы, не определяет текущий режим или доступность, не разрешает внутренние индексы и не выполняет передачу. Порядок внешних индексов и живые проверки принадлежат логическому обработчику.
- Для Coal маршрут каждого из пяти Item-портов содержит один ID топливного слота в inputSlots и serviceSlots, outputSlots пуст. Сборка владельца определена ниже; интеграция топлива и GUI согласована в спецификации Coal.

## ItemPortRouting

Неизменяемая проверенная конфигурация маршрутов логических Item-портов механизма. Пакет `ru.greatdragonx.astralspace.common.item.port`; основа — [FluidPortRouting](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRouting.java). В отличие от Fluid, обязательная валидация учитывает ItemPortRules.

```java
public final class ItemPortRouting {
    private final Map<ItemPortId, ItemPortRoute> routes;

    public ItemPortRouting(
        @NonNull Map<ItemPortId, ItemPortRoute> routes,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull ItemPortRules rules
    );

    public @NonNull Optional<ItemPortRoute> findRoute(
        @NonNull ItemPortId portId
    );

    public boolean hasRoute(
        @NonNull ItemPortId portId
    );
}
```

- Конструктор принимает обязательные аргументы, делает защитную неизменяемую копию карты через Map.copyOf(), передаёт снимок карты, определения слотов и правила валидатору. При успешной проверке сохраняет только карту маршрутов. Не хранит определения, правила, политику, storage или индексы. Последующие изменения исходной карты не влияют на конфигурацию.
- Null любого обязательного аргумента, ключа или значения карты, элемента списка определений → NullPointerException. Некорректная семантическая конфигурация → IllegalArgumentException. Пустая карта допустима при пустых правилах и корректных определениях слотов.
- findRoute/hasRoute ищут по значению ItemPortId; null ID → NullPointerException, отсутствующий ID → Optional.empty()/false. Зарегистрированный пустой маршрут считается существующим независимо от доступности и текущего режима.
- Порядок обхода карты не гарантируется. Порядок ID в списках ItemPortRoute сохраняется. Не добавлять дополнительные getters, изменяемые коллекции или методы изменения маршрутов.

## ItemPortRoutingValidator

Статическая семантическая проверка конфигурации; пакет `ru.greatdragonx.astralspace.common.item.port`. Основа — [FluidPortRoutingValidator](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRoutingValidator.java); Item добавляет проверку повторов внутри каждого списка и согласованности с правилами портов.

```java
public final class ItemPortRoutingValidator {

    private ItemPortRoutingValidator();

    public static void validate(
        @NonNull Map<ItemPortId, ItemPortRoute> routes,
        @NonNull List<ItemSlotDefinition> slotDefinitions,
        @NonNull ItemPortRules rules
    );
}
```

Валидатор не имеет собственного состояния. Для проверки создаёт временную карту определений слотов по ID. Проверяет все определения, включая не используемые маршрутами: ID уникальны. Каждый ID в маршрутах должен существовать в определениях. Повтор одного ID внутри отдельного списка запрещён; совпадение INPUT и SERVICE для входного слота и использование одного слота разными портами разрешены. Сравнение идентификаторов по значению.

| Список | Допустимая роль слота |
|---|---|
| inputSlots | INPUT |
| outputSlots | OUTPUT |
| serviceSlots | INPUT |

SERVICE требует явного указания слота в serviceSlots; наличие ID только в inputSlots не разрешает сервисное извлечение. BIDIRECTIONAL не вводится. Фильтры и вместимость, фактическое содержимое, состояние порта и физическая доступность не проверяются.

**Соответствие правилам портов.** Множество ключей routes должно совпадать с множеством ID из ItemPortRules. Ни отсутствующие маршруты известных портов, ни маршруты неизвестных правилам портов недопустимы. Для каждого порта проверяется полный набор allowedModes, а не только defaultMode или текущий режим.

| Режим | Если разрешён | Если не разрешён |
|---|---|---|
| INPUT | inputSlots непустой | inputSlots пустой |
| OUTPUT | outputSlots непустой | outputSlots пустой |
| SERVICE | serviceSlots непустой | serviceSlots пустой |
| DISABLED | Нет требования к списку | Нет требования к списку |

Полностью пустой маршрут допустим для FIXED-порта с единственным режимом DISABLED. Пустые правила допускают пустую карту. Не требуется использование всех определений слотов; пустые определения допустимы при отсутствии ссылок на слоты. Обязательность DISABLED у CONFIGURABLE-порта остаётся ответственностью владельца, а не валидатора; правила без DISABLED сами по себе не отклоняются. Не проверять соответствие физической топологии и не подменять ItemPortRules или фабрику политики.

Null обязательного аргумента, ключа/значения маршрутов или элемента определений → NullPointerException; нарушения семантических требований → IllegalArgumentException. Валидация не исправляет конфигурацию, не удаляет повторы и не переставляет ID, не изменяет входные структуры. При нескольких одновременно некорректных данных порядок обнаружения ошибок не является отдельным контрактом.

**Границы.** Проверка маршрутизации статическая; она не вызывает предикаты слотов, провайдеры режима, проверки доступности или callback, не открывает транзакции, не знает о мире, runtime и фактических ресурсах. ItemPortPolicy отвечает за текущий режим и доступность, ItemPortHandler — за живые проверки, внешние индексы и передачу в переданном контексте. Владелец передаёт согласованные определения слотов и правила при сборке.

Для Coal пять зарегистрированных портов имеют allowedModes INPUT/SERVICE/DISABLED, inputSlots и serviceSlots содержат один и тот же ID топливного слота, outputSlots пуст. Четыре порта с defaultMode DISABLED всё равно имеют оба разрешённых маршрута; FRONT отсутствует в правилах и карте. Конкретный код интеграции остаётся открытым.

## ItemPortHandler

Логический предметный обработчик одного порта. Пакет `ru.greatdragonx.astralspace.common.item.port`. Основа — [FluidPortHandler](https://github.com/Igor098/astral-space/blob/d4dd363f17efd130c4faab2f258a61b0b04a990f/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortHandler.java); платформенный контракт — [ResourceHandler](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/ResourceHandler.java). Стабильное сопоставление внешних индексов с внутренними слотами, прямые чтения и динамические ограничения передачи сохраняются по аналогии с Fluid. Не смешивать логическую маршрутизацию с физической привязкой.

```java
public final class ItemPortHandler implements ResourceHandler<ItemResource> {
    private final ItemPortId portId;
    private final ItemPortPolicy policy;
    private final MachineItemStorage storage;
    private final ItemPortRoute route;
    private final List<ItemSlotId> slotIds;
    private final int[] slotIndices;

    public ItemPortHandler(
        @NonNull ItemPortId portId,
        @NonNull ItemPortPolicy policy,
        @NonNull ItemPortRouting routing,
        @NonNull MachineItemStorage storage
    );

    @Override public int size();
    @Override public ItemResource getResource(int index);
    @Override public long getAmountAsLong(int index);
    @Override public long getCapacityAsLong(int index, @NonNull ItemResource resource);
    @Override public boolean isValid(int index, @NonNull ItemResource resource);
    @Override public int insert(
        int index, @NonNull ItemResource resource, int amount,
        @NonNull TransactionContext transaction
    );
    @Override public int extract(
        int index, @NonNull ItemResource resource, int amount,
        @NonNull TransactionContext transaction
    );
}
```

**Создание и индексы.** Все аргументы обязательны; null → NullPointerException. Найти маршрут по portId через routing.findRoute; отсутствующий маршрут → IllegalArgumentException. Собрать объединение inputSlots, outputSlots, serviceSlots в этом порядке через LinkedHashSet, исключая повторы с сохранением первого появления, и сохранить неизменяемый список (List.copyOf). Каждый ID разрешить через storage.findSlotIndex в соответствующий внутренний индекс; неизвестный ID → IllegalArgumentException. Массив не выдаётся наружу и после создания не изменяется. Пустой зарегистрированный маршрут допустим. Routing не сохраняется в полях. Конструктор не запрашивает текущий режим, доступность, фильтры или содержимое; согласованность экземпляров правил, маршрутизации и storage обеспечивает владелец, без дополнительных getters. Смена режима, содержимого и доступности не пересобирает индексы.

Пример: inputSlots=[ore, coal], outputSlots=[result], serviceSlots=[coal]; внешние индексы 0=ore, 1=coal, 2=result. При внутреннем порядке [result, upgrade, coal, ore] массив slotIndices=[3, 2, 0]. upgrade вообще не представлен этим портом. Для Coal INPUT/SERVICE ведут в один и тот же слот, size()=1 независимо от логического режима.

**Чтения.** size() возвращает число уникальных слотов всех списков маршрута, не число активных слотов. getResource, getAmountAsLong, getCapacityAsLong, isValid напрямую делегируют соответствующему внутреннему индексу. Не проверять policy.isAvailable/getMode при чтениях; не скрывать неактивные маршруты, не подменять реальные ресурс/количество/вместимость на EMPTY/0 из-за режима или доступности. Это относится к логическому обработчику, не к внешней capability. isValid — фильтр слота, не разрешение на вставку; результат может быть true в OUTPUT, SERVICE или DISABLED. Для корректного индекса EMPTY в isValid → false, в getCapacityAsLong — общий hint вместимости по контракту storage. Не добавлять собственных фильтров/проверок вместимости и не кешировать их результаты. Некорректный внешний индекс (включая isValid) → IndexOutOfBoundsException; null ресурса в чтениях с корректным индексом → NullPointerException. Встроенные int-методы чтения количества/вместимости не переопределять.

**Передача.** Для индексной операции проверить внешний индекс, обязательные аргументы (ресурс и транзакция), непустой ресурс и неотрицательное количество (TransferPreconditions.checkNonEmptyNonNegative). Некорректный индекс → IndexOutOfBoundsException, null → NullPointerException, пустой ресурс/отрицательное количество → IllegalArgumentException, включая запрещённый режим и нулевой запрос. После проверок amount=0 возвращает 0 без обращения к политике и storage. При нескольких ошибках отдельный приоритет между всеми ошибками не гарантируется. Для положительного количества проверить isAvailable(portId), при false вернуть 0, иначе получить getMode(portId) один раз и выбрать разрешение по таблице.

| Текущий режим | Вставка | Извлечение |
|---|---|---|
| INPUT | Только ID из inputSlots | Нет |
| OUTPUT | Нет | Только ID из outputSlots |
| SERVICE | Нет | Только ID из serviceSlots |
| DISABLED | Нет | Нет |

Проверка по ID соответствующего внешнего индекса, не по роли или порядку слотов. Не кешировать разрешения и не запрашивать getMode повторно через allowsInsert/allowsExtract. Запрещённая операция → 0 без обращения к storage. Разрешённая → соответствующий индексный insert/extract в storage с исходными resource, amount и TransactionContext. Вернуть фактическое количество; частичные операции допустимы. Не выполнять дополнительные проверки фильтра, совместимости ресурса, вместимости или количества сверх требований API; storage отвечает за них. В частности, извлечение ранее сохранённого ресурса не зависит от текущего фильтра вставки.

**Без индекса.** Наследовать стандартные ResourceHandler.insert(resource, amount, transaction) и extract(resource, amount, transaction). Они проверяют непустой ресурс и неотрицательное количество, обходят внешние индексы в фиксированном порядке объединения, передают оставшееся количество индексной операции и останавливаются при выполнении запроса или исчерпании индексов. Не делегировать агрегатный вызов всему storage. Порядок обхода не пересортировывается по активному списку: общие INPUT/SERVICE-слоты сохраняют позицию первого появления. Живая проверка выполняется каждой индексной операцией; для amount=0 непустой обработчик может посетить первый индекс, но не обращается к storage/политике. У стандартных агрегатных методов нет отдельной проверки transaction на null при size()=0; не переопределять их только ради этой проверки. Активный корректный контекст текущего потока — предусловие вызывающего кода. Никаких собственных root/nested транзакций, commit/rollback, снимков, прямого set или уведомлений; исключения делегатов не преобразовывать в 0.

**Границы.** ItemPortHandler не знает о мире, физической позиции, runtime, NBT и capability-кеше. Не выдавать raw storage или сам логический обработчик наружу в обход физической обёртки. Физический допуск, внешняя видимость, предоставление capability и инвалидация определены ниже в [ItemEndpointHandler](#itemendpointhandler); сборка определена ниже. Дополнительные публичные методы не нужны.

## ItemEndpointHandler

Физическая обёртка одного логического предметного обработчика. Пакет `ru.greatdragonx.astralspace.common.item.port`. Основа — [EnergyEndpointHandler](https://github.com/Igor098/astral-space/blob/d4dd363f17efd130c4faab2f258a61b0b04a990f/src/main/java/ru/greatdragonx/astralspace/common/energy/port/EnergyEndpointHandler.java) и [целевой FE-runtime](../energy/energy-port-system.md#целевой-runtime-и-физические-привязки), с учётом индексного интерфейса ResourceHandler<ItemResource>.

```java
public final class ItemEndpointHandler implements ResourceHandler<ItemResource> {
    private final ResourceHandler<ItemResource> delegate;
    private final BooleanSupplier validity;

    public ItemEndpointHandler(
        @NonNull ResourceHandler<ItemResource> delegate,
        @NonNull BooleanSupplier validity
    );

    @Override public int size();
    @Override public ItemResource getResource(int index);
    @Override public long getAmountAsLong(int index);
    @Override public long getCapacityAsLong(int index, @NonNull ItemResource resource);
    @Override public boolean isValid(int index, @NonNull ItemResource resource);
    @Override public int insert(
        int index, @NonNull ItemResource resource, int amount,
        @NonNull TransactionContext transaction
    );
    @Override public int extract(
        int index, @NonNull ItemResource resource, int amount,
        @NonNull TransactionContext transaction
    );
}
```

Оба аргумента конструктора обязательны, null → NullPointerException. Не проверять validity в конструкторе и не кешировать её результат. Владелец передаёт логический ItemPortHandler; тип поля и аргумента — ResourceHandler<ItemResource>, как EnergyHandler в FE-аналоге. Не передавать raw storage вместо логического обработчика. Обёртка не знает о мире, позиции, стороне, владельце, маршрутах или политике; дополнительные публичные методы не нужны.

**Делегирование и отсутствие допуска.** При действительной привязке передавать вызовы delegate без изменения индексов, ресурса, количества и TransactionContext. Проверять validity при каждом чтении и индексной передаче положительного количества. При false не обращаться к delegate:

| Метод | Нейтральный результат |
|---|---|
| size() | 0 |
| getResource(index) | ItemResource.EMPTY |
| getAmountAsLong(index) | 0L |
| getCapacityAsLong(index, resource) | 0L |
| isValid(index, resource) | false |
| insert(index, resource, amount, transaction) | 0 |
| extract(index, resource, amount, transaction) | 0 |

Физическая обёртка имеет динамический size() из-за допуска. При false допустимы обращения по ранее полученным индексам: возвращать нейтральное значение, не проверять индекс относительно исчезнувших слотов. При true проверка индекса принадлежит delegate. Null ресурса в чтениях проверять до validity; для передачи до допуска проверить ненулевые ресурс и контекст, непустой ресурс и неотрицательное количество. После этих проверок amount=0 возвращает 0 без проверки validity или delegate. Некорректный индекс при действительной положительной операции/чтении обрабатывается delegate. Исключения validity и delegate не маскировать. Активный корректный контекст текущего потока — предусловие вызывающего кода.

Int-методы и агрегатные insert/extract наследовать от ResourceHandler. При агрегатной операции сначала действует стандартная проверка непустого ресурса/количества, затем size() и индексные вызовы обёртки. При size()=0 стандартный метод не проверяет transaction отдельно; не переопределять его только ради этой проверки. Допуск проверяется повторно при индексных вызовах. Не передавать агрегатную операцию напрямую delegate в обход проверки. Не создавать транзакции, не выполнять commit/rollback и не повторять фильтры, маршрутизацию или проверку текущего режима.

### Физическая действительность и предоставление capability

Разделять действительность привязки и доступность передачи. По аналогу FE validity, формируемая владельцем, проверяет готовность Item-runtime и общий внешний допуск, идентичность конкретной записи binding в карте (==), действительный серверный контекст, наличие загруженного чанка владельца, идентичность BE и равенство исходной мировой точки текущей по позиции и outwardFace. Не загружать чанки принудительно, не мутировать карты при проверке. Для удалённых точек специализированный владелец подтверждает принадлежность физического endpoint. Точные типы топологии, API владельца, условия prepared/ready и сборка участника определены ниже.

DISABLED сам по себе не отзывает binding и не делает физически действительную ссылку недействительной. Удерживаемая ссылка с true validity сохраняет логические индексы и прямые чтения даже при DISABLED или временной недоступности передачи, пока сохранён физический допуск; живая policy блокирует передачу. Если отсутствует сам физический допуск, действуют нейтральные результаты выше. Новая выдача capability требует ready, конкретной стороны, соответствующей физической точки и разрешения передачи по живой policy (allowsInsert или allowsExtract); иначе null. Выдавать только физический endpoint, не raw storage и не логический handler напрямую.

Участник хранит постоянные логические обработчики portHandlers, лениво создаваемые endpointBindings и отдельный снимок предоставляемых точек exposedPorts. Снимок не является источником разрешений; он нужен для обнаружения изменений предоставления, даже если никто ещё не запросил handler. Один актуальный binding на логический ID; одинаковую действительную физическую точку переиспользовать. Перенос/замена, в том числе при той же геометрии, и закрытие runtime отзывают соответствующую старую запись окончательно. Возвращение к прежней геометрии или повторное открытие не оживляет отозванную ссылку. Временная недоступность при сохранении идентичности допускает восстановление. Не сбрасывать ресурсы, настройки или постоянные логические обработчики при этих событиях.

### Изменения предоставления и инвалидация

| Событие | Старая привязка | Новая выдача | Инвалидация |
|---|---|---|---|
| Смена активного режима (INPUT/OUTPUT/SERVICE) | Сохраняется | Да при доступности | Нет, если предоставление и точка не меняются |
| Активный режим → DISABLED | Сохраняется | Нет | Исчезновение предоставляемой точки |
| DISABLED → активный режим | Сохраняется при непрерывности | Да при доступности | Появление предоставляемой точки |
| Временная недоступность | Может восстановиться | Нет | При изменении предоставления |
| Перенос или физическая замена | Отозвана окончательно | Новая привязка при разрешении | Затронутые предоставляемые позиции, включая явную замену |
| Закрытие runtime | Отозвана окончательно | Нет | Старые предоставляемые позиции |

Поскольку ItemPortHandler не меняет индексы и чтения при смене режима, INPUT↔SERVICE не требует отдельной инвалидации. Не инвалидировать только из-за изменения содержимого или режима без изменения предоставления. При повороте сохранять равные мировые точки (например, TOP/BOTTOM Coal), отзывать переместившиеся даже при отключении. Позиции для общей публикации собирать по контракту [lifecycle](../../core/machine-lifecycle.md); не дублировать алгоритм. Инвалидация кеша не заменяет живую проверку удерживаемой ссылки. Сборка топологии, runtime и обработка ошибок обычных callbacks определены ниже.

## ItemPortPoint и ItemPortTopology

Топология — чистая геометрия, отдельная от правил, хранилища и runtime. Пакет `ru.greatdragonx.astralspace.common.item.port`. Мировой результат — общий [WorldPortPoint](../../core/machine-lifecycle.md#worldportpoint) из common.machine, не вложенный Item-тип.

```java
public record ItemPortPoint(
    @NonNull ItemPortId portId,
    @NonNull BlockPos localOffset,
    @NonNull Direction localOutwardFace
) {}

public record ItemPortTopology(@NonNull List<ItemPortPoint> points) {
    public @NonNull @Unmodifiable List<ItemPortId> portIds();

    public @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull ItemPortId portId,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    );

    public @NonNull Optional<ItemPortId> findPort(
        @NonNull BlockPos worldPos,
        @NonNull Direction outwardFace,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    );
}
```

- ItemPortPoint проверяет все аргументы на null (NPE), сохраняет localOffset.immutable(); локальная ориентация NORTH, любые целочисленные смещения и все шесть граней допустимы.
- ItemPortTopology использует List.copyOf, допускает пустой список; null списка/элемента — NPE. Дубликат ID по equals или пары offset/face — IAE. Порядок объявления сохраняется, portIds() возвращает неизменяемый список. Уникальность проверяется только внутри Item; совпадение с точкой другого ресурса допустимо.
- resolvePort и findPort валидируют все обязательные аргументы до поиска, даже при пустой топологии; null — NPE, вертикальный facing — IAE. Неизвестный ID или отсутствие точного совпадения позиции и грани — Optional.empty(). Мировая позиция относится к блоку порта, не соседу. Никакого кеша преобразования, доступа к миру или проверки policy.
- Поворот относительно NORTH: NORTH (x,y,z), EAST (-z,y,x), SOUTH (-x,y,-z), WEST (z,y,-x); прибавить origin. Горизонтальные грани соответственно без изменения, clockwise, opposite, counterclockwise; UP/DOWN неизменны. Алгоритмы аналогичны FE; generic-топологию не вводить.

## Сборка владельца и Item-runtime

Владелец первого предметного контура — CoalGeneratorBlockEntity, приватно хранит самостоятельный ItemRuntimeParticipant и регистрирует его. Общие FE и генераторная базы не знают о предметах. Пакет common.item.runtime, public final класс реализует MachineRuntimeParticipant. Не вводить AbstractItemMachineBlockEntity, generic runtime или фабрику участника.

```java
public ItemRuntimeParticipant(
    @NonNull MachineRuntimeContext context,
    @NonNull List<ItemSlotDefinition> slotDefinitions,
    @NonNull ItemPortRules portRules,
    @NonNull ItemPortTopology portTopology,
    @NonNull Map<ItemPortId, ItemPortRoute> routes,
    @NonNull BooleanSupplier structureReady,
    @NonNull Predicate<ItemPortPoint> portPhysicallyAvailable,
    @NonNull BiPredicate<ItemPortId, WorldPortPoint> endpointPresent,
    @NonNull Consumer<ItemPortId> onConfigurationChanged
);

private final MachineRuntimeContext context;
private final MachineItemStorage storage;
private final ItemPortRules portRules;
private final ItemPortTopology portTopology;
private final ItemPortRouting portRouting;
private final ItemPortPolicy portPolicy;
private final @Nullable ItemPortConfiguration portConfiguration;
private final Map<ItemPortId, ItemPortHandler> portHandlers;
private final Map<ItemPortId, ItemEndpointBinding> endpointBindings;
private Map<ItemPortId, WorldPortPoint> exposedPorts;
private boolean runtimePrepared = false;
```

Предикаты и callback final, все зависимости обязательны. Участник создаёт storage с callback handleItemChanged, routing из той же защитной копии definitions и rules, policy/configuration через фабрику и один handler на ID. Не передавать заранее независимо собранные storage и routing. Множества ID rules/routes/topology совпадают; CONFIGURABLE требует DISABLED (IAE); остальные валидации сохраняются. Логическая карта неизменяема, bindings исходно пустая изменяемая карта, exposed — пустой неизменяемый снимок. Конструктор не обращается к миру, не вызывает предикаты/hooks и не открывает runtime. Без bindOperations. Машина передаёт определения, правила, геометрию и операции владельца; регистрирует после инициализации зависимостей.

### Подготовка и внешний допуск

```java
private boolean isRuntimePrepared();
private boolean isRuntimeReady();
```

Prepared = runtimePrepared && context.serverContext().getAsBoolean(); Ready = isRuntimePrepared() && context.runtimeOpen().getAsBoolean(). Внутренний предикат доступности использует prepared, готовность структуры, известную физическую точку и физическую доступность; режим проверяет policy. Для одноблочного Coal допустимы точки с ZERO offset. Для внешней выдачи, validity и изменения настройки требуется ready.

| Состояние при серверном контексте | Prepared | Ready |
|---|---|---|
| CLOSED | false | false |
| OPENING после подготовки Item | true | false |
| OPEN | true | true |
| Согласование поворота | true | false |
| CLOSING до Item.close | true | false |
| После Item.close | false | false |

### Участник жизненного цикла

```java
public final class ItemRuntimeParticipant implements MachineRuntimeParticipant {
    @Override public void open(@NonNull Consumer<BlockPos> capabilityChanges);
    @Override public void close(@NonNull Consumer<BlockPos> capabilityChanges);
    @Override public void onFacingChanged(
        @NonNull Direction previousFacing,
        @NonNull Direction currentFacing,
        @NonNull Consumer<BlockPos> capabilityChanges
    );
}
```

- open: установить prepared, вычислить снимок предоставляемых точек, сообщить позиции collector. Без самостоятельной публикации в мир.
- close: снять prepared, сообщить старые предоставляемые позиции, очистить bindings и snapshot. Продолжить очистку при исключении одного шага; передать первичное/suppressed координатору по общему lifecycle. Не очищать предметы, конфигурацию и логические handlers.
- onFacingChanged: BlockState уже обновлён; отозвать bindings без равной текущей мировой точки (даже отключённые), сохранить остальные, согласовать snapshot и сообщить позиции. Не снимать prepared.
- Снимок строится по rules и живому allowsInsert || allowsExtract, не по запасу и не по наличию созданной привязки. Для разрешённого порта отсутствие ожидаемой геометрии — нарушение инварианта (ISE). Сравнивать старую и новую точки по значениям; сообщать появление, исчезновение, перенос, смену грани и явную замену по [общему lifecycle](../../core/machine-lifecycle.md#поворот-и-централизованная-инвалидация). Дедупликация по BlockPos; не дублировать общий алгоритм публикации. Item не требует согласования контроллеров передачи.

<a id="api-владельца-и-физические-привязки"></a>

### API участника и физические привязки

```java
public @NonNull MachineItemStorage getStorage();
public @NonNull ItemPortMode getPortMode(@NonNull ItemPortId portId);
public boolean changePortMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode);
public @Nullable ResourceHandler<ItemResource> getHandlerForSide(@Nullable Direction side);
public @Nullable ResourceHandler<ItemResource> getHandlerAt(
    @NonNull BlockPos worldPos, @Nullable Direction side
);

public void onPortAvailabilityChanged();
public void onPortEndpointChanged(@NonNull ItemPortId portId);
public void save(@NonNull ValueOutput output);
public void load(@NonNull ValueInput input);

private final class ItemEndpointBinding {
    private final ItemPortId portId;
    private final WorldPortPoint worldPoint;
    private final ItemEndpointHandler handler;
}
```

Чтение режима через policy не требует OPEN. Изменение требует ready и конфигурируемой политики; обязательные аргументы проверяются на null, фактическое изменение определяется контрактом ItemPortConfiguration. getHandlerForSide делегирует getHandlerAt(context.origin().get(), side). Проверить worldPos на null, ready, side, обратный поиск в топологии и живое предоставление. Штатный отказ — null. При успехе переиспользовать binding с равной мировой точкой либо создать новый с логическим delegate (отсутствие ожидаемого handler — ISE). Само создание binding не инвалидирует мир.

BooleanSupplier физического обработчика замыкает конкретный binding; проверка `endpointBindings.get(binding.portId) == binding` обязательна наряду с остальными проверками [ItemEndpointHandler](#itemendpointhandler). Удаление/замена записи навсегда отзывает старую ссылку. Не смешивать идентичность binding с равенством WorldPortPoint.

getStorage — доверенный внутренний доступ для владельца, меню и производственного процесса; не выдавать через capability. Mutable configuration, карты и snapshot не раскрывать. save/load сохраняют и восстанавливают весь предметный контур (item_storage и item_ports) по [общему NBT-контракту](../../core/persistence-and-networking.md#сохранение-предметного-контура); владелец делегирует сериализацию участнику. Validity проверяет ready, context.ownerPresent, идентичность binding и актуальную геометрию, endpointPresent подтверждает физическую принадлежность; не смешивать с structureReady/portPhysicallyAvailable и режимом. Для Coal локальные точки в ZERO; внешняя проверка не грузит чанки.

Coal хранит private final ItemRuntimeParticipant itemParticipant; прежние getItemPortMode/changeItemPortMode/getItemHandlerForSide/getItemHandlerAt — делегаты. Регистрация на конкретном BE type:

```java
event.registerBlockEntity(
    Capabilities.Item.BLOCK,
    EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
    CoalGeneratorBlockEntity::getItemHandlerForSide
);
```

### Обычные события и ошибки callbacks

```java
private void handleItemChanged();
private void handleItemPortConfigurationChanged(@NonNull ItemPortId portId);
public void onPortAvailabilityChanged();
public void onPortEndpointChanged(@NonNull ItemPortId portId);
```

| Событие | Dirty | Согласование предоставления |
|---|---|---|
| Подтверждённое изменение предметов | Да | Нет |
| Фактическое изменение режима | Да | Да |
| Изменение доступности | Не обязательно | Да |
| Замена физической точки | Не обязательно | Да, с отзывом binding |

Учитывать root commit хранилища; одинаковый режим не вызывает callback. При явной замене отозвать binding даже при той же геометрии; сообщить затронутые предоставляемые позиции. Обычные события используют локальный сборщик и context.capabilityInvalidator, без самостоятельной lifecycle-публикации. Сначала отметить изменённое постоянное состояние через context.markDirty, затем согласовать новый snapshot; сохранить успешно вычисленный snapshot до публикации инвалидации. При ошибке вычисления сохранить прежний snapshot для последующего контролируемого согласования. Исключения не подавлять; записанный режим или подтверждённое изменение предметов не откатываются автоматически. Не обещать автоматический повтор, rollback инфраструктуры или изменение FE-контракта. После успешного согласования фактической смены режима вызвать onConfigurationChanged(portId) машины; это не callback lifecycle/NBT и не замена dirty. Визуальные и клиентские эффекты конкретного Coal определены в [спецификации Coal](../../generators/coal-generator-mk1.md#сохранение-gui-сеть-и-визуализация); конкретные ресурсы и исполнение проверок впереди.

## Границы дальнейшей интеграции и проверки

- Четырнадцать компонентов портов и четыре компонента [хранилища](item-storage-system.md) спроектированы: все 18 исходных компонентов [предметной архитектуры](item-system.md#целевая-архитектура-предметной-подсистемы). Дополнительно спроектированы ItemPortPoint, ItemPortTopology, самостоятельный ItemRuntimeParticipant и общие WorldPortPoint/MachineRuntimeContext; NBT и конкретная интеграция Coal спроектированы, Java-реализация впереди.
- В [Coal Generator Mk I](../../generators/coal-generator-mk1.md) разрешены INPUT/SERVICE/DISABLED, не OUTPUT; это ограничение конкретной машины, не универсальная семантика ItemPortMode.
- Предусмотрены девять независимых JUnit 5 классов в common/item/port, 196 проектных сценариев и обязательная регрессия энергетических аналогов. Первоначальные требования — [матрица Item-портов](../../test-matrix.md#a4--девять-item-компонентов); дополнительные сценарии маршрутизации, handlers, топологии и runtime — [единая матрица](../../test-matrix.md#irt-23). Происхождение ID — [сохранённая матрица PR #8](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md). Наличие спецификации не означает наличия Java-кода, тестов или нового результата их выполнения.
