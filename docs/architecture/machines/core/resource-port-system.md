# Общая инфраструктура ресурсных портов

**Статус:** PortId, PortMode, PortIdValidator, PortRule, PortRules, PortPolicy, FixedPortPolicy, ConfigurablePortPolicy, PortConfiguration, PortPolicyFactory, PortPoint, PortTopology и PortRuntimeValidator реализованы и непосредственно используются Energy, Item и Fluid; `ResourceEndpointHandler<R>` реализован и непосредственно используется Item и Fluid; `PortEndpointRegistry<I,H>` и `PortExposureTracker<I>` реализованы и непосредственно используются всеми тремя участниками; `PortConfigurationSerializer` описывает согласованный целевой контракт.  
**Область:** common.machine.port.  
**Связанные решения:** [AS-MACHINE-029](../decisions/AS-MACHINE-029.md), [AS-MACHINE-030](../decisions/AS-MACHINE-030.md).  
**Проверки:** [матрица тестирования](../test-matrix.md#общая-инфраструктура-ресурсных-портов).

## Назначение и границы

Общие типизированные компоненты используются напрямую, без специализированных обёрток и наследования runtime-участников. Направление зависимостей — от ресурсного контура к общему пакету; общий пакет не зависит от конкретных ID, режимов, хранилищ или участников. Экземпляры конфигураций, правил, топологий и привязок разных контуров независимы. Общие records не содержат runtime-тег типа ресурса: пустые топологии и пустые правила одного ConfigurationType могут быть равны при разных generic-параметрах. Равенство контейнера не определяет идентичность ресурсного контура; специализированные PortId разных ресурсов по-прежнему не равны.

Каждый контур определяет собственные идентификаторы, перечисление режимов, маршруты, логические обработчики, хранилище и алгоритмы передачи. Координация допуска, lifecycle и публикации принадлежит [Machine Core](machine-lifecycle.md). Общие компоненты не меняют ресурсные контракты, форматы содержимого хранилищ или сетевые коды. Согласованное исключение касается только целевого версионированного формата пользовательских режимов портов. До замены действующих типов их технические спецификации описывают реализованный API.

В сигнатурах далее NPE — NullPointerException, IAE — IllegalArgumentException. Все обязательные аргументы и элементы обязательных коллекций проверяются на null, если не указано иное.

## PortId и PortMode

**Реализация:** общие интерфейсы и валидатор используются всеми тремя контурами. Поведение и Java-сигнатуры соответствуют контракту.

```java
public interface PortMode {
    boolean allowsInsert();
    boolean allowsExtract();
}

public interface PortId<M extends Enum<M> & PortMode> {
    @NonNull String value();
}

public final class PortIdValidator {
    public static void validate(@NonNull String value);
}
```

- PortId связывает конкретный record идентификатора с конкретным перечислением режимов на уровне типов; не хранит фактический режим и не определяет мировую позицию, грань, владельца или маршрут. Generic-пара `I extends PortId<M>, M extends Enum<M> & PortMode` исключает несовместимые ID/режимы без raw types и небезопасных приведений.
- PortIdValidator — статический компонент без экземпляров. Конструктор каждого специализированного ID делегирует проверку PortIdValidator: null → NPE; isBlank или неравенство strip → IAE. Не нормализовать значение: регистр и внутренние пробельные символы сохраняются; уникальность внутри контура проверяют потребители ID. Сообщение ошибки должно описывать нарушенный инвариант.
- Равенство и hashCode — по значению record в пределах собственного типа; идентификаторы разных ресурсов не равны при одинаковой строке. Не вводить общий record с полем типа ресурса.
- PortMode отражает только разрешённые направления операций, не доступность, маршрутизацию, возможность конфигурации или активную автоматизацию. Методы не изменяют состояние. Не вводить универсальное перечисление, не выводить направление из имени/ordinal режима.

Существующие перечисления сохраняют имена, порядок и семантику констант:

| Режим | allowsInsert | allowsExtract | Семантика |
|---|---|---|---|
| INPUT | true | false | Приём |
| OUTPUT | false | true | Выдача |
| DISABLED | false | false | Запрет передачи |
| SERVICE (если поддерживается контуром) | false | true | Явно разрешённое сервисное извлечение |

SERVICE не является обычным OUTPUT или двунаправленным режимом. Фактический маршрут определяет специализированный логический обработчик. Generic-инфраструктура не требует наличия всех перечисленных констант или определённого количества режимов.

## PortRule и PortRules

**Реализация:** общие records и `PortRules.ConfigurationType` используются всеми тремя контурами без специализированных обёрток.

```java
public record PortRule<I extends PortId<M>, M extends Enum<M> & PortMode>(
    @NonNull I portId,
    @NonNull M defaultMode,
    @NonNull Set<M> allowedModes
) {
    public boolean allowsMode(@NonNull M mode);
}

public record PortRules<I extends PortId<M>, M extends Enum<M> & PortMode>(
    @NonNull ConfigurationType configurationType,
    @NonNull List<PortRule<I, M>> rules
) {
    public enum ConfigurationType { FIXED, CONFIGURABLE }
    public @NonNull @Unmodifiable List<I> portIds();
    public @NonNull @Unmodifiable Map<I, M> defaultModes();
    public @NonNull @Unmodifiable Map<I, Set<M>> allowedModes();
}
```

- PortRule: null ID, defaultMode, allowedModes или элемент → NPE. Set.copyOf; пустой набор либо defaultMode вне него → IAE. allowsMode только membership, null → NPE. Равенство по значениям record.
- PortRules: null типа, списка или элемента → NPE; List.copyOf. Повтор ID по equals → IAE. FIXED требует ровно один режим на порт, CONFIGURABLE — минимум два; нарушение → IAE. Пустой список допустим у обоих типов. Один ConfigurationType применяется ко всему контуру.
- rules/portIds сохраняют порядок объявления, включая отключённые порты; карты содержат все порты, порядок их обхода не гарантирован. Коллекции и вложенные множества неизменяемы. Равенство record учитывает порядок списка.
- Ни правило, ни набор правил, ни политика, ни фабрика не требуют присутствия DISABLED в allowedModes. Обязательность DISABLED у CONFIGURABLE-порта проверяется только при сборке runtime-контура. Правила не знают о физической топологии и маршрутах.

## PortPolicy

**Реализация:** Общий интерфейс используется тремя контурами без специализированных обёрток.

```java
public interface PortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode> {
    @NonNull M getMode(@NonNull I portId);
    boolean isAvailable(@NonNull I portId);
    boolean canChangeMode(@NonNull I portId, @NonNull M newMode);
    default boolean allowsInsert(@NonNull I portId);
    default boolean allowsExtract(@NonNull I portId);
}
```

getMode возвращает эффективный режим независимо от доступности, никогда null; неизвестный ID → переданный disabledMode. isAvailable для неизвестного ID → false, для известного зависит только от живого предиката, включая DISABLED. canChangeMode не зависит от доступности или текущего режима. Null обязательного аргумента → NPE.

Default-методы проверяют ID, затем используют `isAvailable(portId) && getMode(portId).allowsInsert()` / allowsExtract() с коротким замыканием; при недоступности режим не читается. Политика не мутирует настройки, не выбирает маршрут, не передаёт ресурс, не инициирует инвалидацию. Разрешения не кешируются; предикат доступности и полный runtime-допуск определяет участник.

## FixedPortPolicy и ConfigurablePortPolicy

**Реализация:** Обе общие политики используются непосредственно с типизированным режимом отказа каждого контура.

```java
public final class FixedPortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode>
    implements PortPolicy<I, M> {
    public FixedPortPolicy(@NonNull Map<I, M> modes,
        @NonNull M disabledMode, @NonNull Predicate<I> availability);
}

public final class ConfigurablePortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode>
    implements PortPolicy<I, M> {
    public ConfigurablePortPolicy(@NonNull Map<I, Set<M>> allowedModes,
        @NonNull M disabledMode, @NonNull Function<I, M> modeProvider,
        @NonNull Predicate<I> availability);
}
```

**Режим отказа.** disabledMode — явная константа собственного M, неизменная для экземпляра; текущие контуры передают свой DISABLED. Во всех конструкторах и фабрике null → NPE, разрешение хотя бы одного направления → IAE. Не искать константу по имени, не определять тип M по первому порту; допустимы пустые правила и карты. Fallback не обязан входить в allowedModes, его чтение не изменяет настройки.

Обе политики защитно копируют карты, ConfigurablePortPolicy — также вложенные множества; null ключ/значение/элемент → NPE, пустое множество порта → IAE. Пустая карта и одноэлементное множество разрешённых режимов допустимы. Конструкторы не вызывают availability/modeProvider. isAvailable известного порта каждый раз вызывает availability, не читает режим; неизвестного — false без зависимости.

- FixedPortPolicy: getMode известного порта → фиксированный режим, неизвестного → disabledMode. canChangeMode всегда false, даже для текущего режима, без вызова доступности.
- ConfigurablePortPolicy: getMode неизвестного ID → disabledMode без modeProvider; известного — текущее значение modeProvider, если оно не null и входит в allowedModes, иначе disabledMode. canChangeMode проверяет membership, неизвестный ID → false; не вызывает modeProvider/availability. Исключения переданных предиката и поставщика режима пробрасываются, не заменяются режимом отказа или false.

## PortConfiguration

**Реализация:** Общая изменяемая конфигурация используется независимо в каждом ресурсном контуре.

```java
public final class PortConfiguration<I extends PortId<M>, M extends Enum<M> & PortMode> {
    public PortConfiguration(@NonNull Map<I, M> initialModes,
        @NonNull M disabledMode, @NonNull Consumer<I> onConfigurationChanged);
    public @NonNull M getMode(@NonNull I portId);
    public @NonNull M getDisabledMode();
    public @NonNull @Unmodifiable Map<I, M> snapshot();
    public boolean changeMode(@NonNull I portId, @NonNull M newMode,
        @NonNull PortPolicy<I, M> policy);
    public void restoreModes(@NonNull Map<I, M> restoredModes,
        @NonNull PortPolicy<I, M> policy);
}
```

Конструктор создаёт HashMap из защитной Map.copyOf; пустая карта допустима, null аргументов/ключа/значения → NPE; disabledMode проверяется по общему контракту. Конструктор и чтения без callback. getMode отсутствующего ID → disabledMode без вставки записи. getDisabledMode возвращает исходную константу (в том числе для определения класса перечисления при чтении NBT). snapshot — независимая неизменяемая копия, без гарантии порядка. Политика передаётся при изменении, не хранится конфигурацией.

changeMode: проверить все аргументы, затем policy.canChangeMode. Запрет либо совпадение текущего режима с newMode → false без изменения/уведомления. Разрешённый новый режим записать, синхронно вызвать onConfigurationChanged с точным ID один раз после записи, затем true. Callback видит новое состояние; исключение пробрасывается, записанный режим не откатывается. Недоступность не запрещает допустимое изменение на уровне конфигурации. Известный политике, но отсутствующий в карте ID можно добавить; запрос его эффективного disabledMode — no-op.

restoreModes: Map.copyOf всей входной карты до первой записи; null карты, ключа, значения или policy → NPE без частичной мутации. Применить только разрешённые policy.canChangeMode записи, игнорировать запрещённые/неизвестные, сохранить отсутствующие; пустая карта — no-op. Допустимая запись disabledMode может быть добавлена явно. Не вызывать callback, dirty, NBT или lifecycle; исключение политики пробрасывается, атомарность всех записей при таком исключении не обещается.

## PortPolicyFactory

**Реализация:** Общая фабрика используется при сборке самостоятельных ресурсных участников; типизированный режим отказа передаётся явно.

```java
public final class PortPolicyFactory {
    public record Result<I extends PortId<M>, M extends Enum<M> & PortMode>(
        @NonNull PortPolicy<I, M> policy,
        @Nullable PortConfiguration<I, M> configuration
    ) {}

    public static <I extends PortId<M>, M extends Enum<M> & PortMode>
    @NonNull Result<I, M> create(@NonNull PortRules<I, M> rules,
        @NonNull M disabledMode, @NonNull Predicate<I> availability,
        @NonNull Consumer<I> onConfigurationChanged);
}
```

Статическая фабрика без состояния, экземпляров и кеша; все обязательные аргументы проверяются даже в FIXED (NPE), disabledMode нейтрален (IAE при нарушении), Result отклоняет null policy. FIXED создаёт FixedPortPolicy из defaultModes; configuration == null, callback обязателен, но не используется. CONFIGURABLE создаёт PortConfiguration из defaultModes и ConfigurablePortPolicy из allowedModes с configuration::getMode, возвращает оба связанных экземпляра. Передаёт один и тот же typed disabledMode всем созданным компонентам.

Фабрика принимает пустые rules обоих типов и CONFIGURABLE без разрешённого DISABLED; полноценный runtime проверяет обязательность отключения отдельно. Не вызывает availability, modeProvider или callback при сборке, не изменяет исходные правила. Каждый вызов создаёт независимый набор компонентов. Действия через конфигурацию наблюдаются политикой сразу, без пересборки.

## PortPoint и PortTopology

**Реализация:** общие records непосредственно используются тремя ресурсными контурами; специализированные геометрические типы заменены.

```java
public record PortPoint<I extends PortId<?>>(
    @NonNull I portId,
    @NonNull BlockPos localOffset,
    @NonNull Direction localOutwardFace
) {}

public record PortTopology<I extends PortId<?>>(
    @NonNull List<PortPoint<I>> points
) {
    public @NonNull @Unmodifiable List<I> portIds();
    public @NonNull Optional<WorldPortPoint> resolvePort(@NonNull I portId,
        @NonNull BlockPos origin, @NonNull Direction facing);
    public @NonNull Optional<I> findPort(@NonNull BlockPos worldPos,
        @NonNull Direction outwardFace, @NonNull BlockPos origin,
        @NonNull Direction facing);
}
```

**PortPoint.** Null любого компонента → NPE; localOffset сохраняется через immutable(). Локальная базовая ориентация — NORTH. Допустимы нулевые, отрицательные и вертикальные смещения, все шесть локальных внешних граней. Равенство и hashCode — по значениям record. Точка не определяет разрешённые режимы, наличие физического блока, маршрут, хранилище или доступность.

**PortTopology.** List.copyOf; пустая топология допустима, null списка или элемента → NPE. Повтор ID по equals либо пары localOffset/localOutwardFace → IAE. Один порт имеет одну физическую точку в пределах топологии; разные грани одного блока и одинаковые грани разных блоков допустимы. Уникальность проверяется только внутри экземпляра: разные ресурсные контуры могут использовать одну физическую пару. points и portIds неизменяемы, сохраняют порядок объявления, включая отключённые порты; равенство record учитывает значения и порядок точек. Параметр M не нужен: тип I сохраняется на входе и выходе, топология не знает о режимах.

**Преобразование в мировую точку.** Поворот относительно NORTH вокруг оси Y; origin — мировая позиция начала координат механизма. После поворота смещения worldPos = origin.offset(rotatedOffset). Внешняя грань поворачивается независимо от смещения.

| facing | Поворот localOffset (x,y,z) | Горизонтальная localOutwardFace |
|---|---|---|
| NORTH | (x,y,z) | Без изменения |
| EAST | (-z,y,x) | getClockWise() |
| SOUTH | (-x,y,-z) | getOpposite() |
| WEST | (z,y,-x) | getCounterClockWise() |

y и вертикальные внешние грани UP/DOWN при любой допустимой ориентации неизменны. Сам facing должен быть горизонтальным; null → NPE, UP/DOWN → IAE. Внешняя грань порта и facing — разные параметры. Используется существующий [WorldPortPoint](machine-lifecycle.md#worldportpoint) без изменения его API и пакета: мировая позиция блока порта, а не соседнего блока; мировая пара не содержит ID. Результат не удерживает изменяемый origin.

**Поиск.** resolvePort находит точку по ID и вычисляет мировую пару для переданных origin/facing; неизвестный ID → Optional.empty(). findPort ищет точное совпадение обеих частей мировой пары (worldPos и outwardFace) и возвращает типизированный I; отсутствие совпадения → Optional.empty(). Null любого обязательного аргумента и вертикальный facing отклоняются до поиска, даже при пустой топологии или неизвестном ID. Прямое и обратное преобразования согласованы. Топология не читает мир, не проверяет политику, не кеширует мировые точки и не изменяет сохраняемое состояние. Сохраняется линейный поиск, без дополнительных индексов.

## PortRuntimeValidator

**Реализация:** общий runtime-валидатор непосредственно используется тремя участниками.

```java
public final class PortRuntimeValidator {
    public static <I extends PortId<M>, M extends Enum<M> & PortMode>
    void validate(@NonNull PortRules<I, M> rules,
        @NonNull PortTopology<I> topology, @NonNull M disabledMode);
}
```

Статический валидатор без состояния и экземпляров, не создаёт компоненты. Energy, Item и Fluid runtime-участники непосредственно вызывают validate при сборке собственного контура, до создания политик и обработчиков, передавая собственный DISABLED. Типы I и M согласованы между rules, topology и переданным режимом отказа.

1. Проверить обязательные аргументы (null → NPE).
2. Сравнить множества ID из rules.portIds() и topology.portIds() на равенство, независимо от порядка объявления. Недостающий или лишний ID → IAE. Дубликаты отклонены самими правилами и топологией; два пустых множества допустимы.
3. Проверить нейтральность disabledMode по общему контракту (любой разрешённый поток → IAE); не выводить его из имени перечисления.
4. Для FIXED не проверять membership disabledMode. Для CONFIGURABLE каждый набор allowedModes обязан содержать именно переданный disabledMode, иначе IAE с ID порта. Иной нейтральный режим не заменяет выбранный режим отказа. Пустая конфигурация обоих типов допустима при пустой топологии.

validate не сравнивает порядок точек и правил, не изменяет аргументы, не обращается к контексту, миру, поставщикам режимов или callbacks. Не проверяет резервуары, слоты, маршруты, готовность структуры, присутствие физического порта или общую подготовленность runtime. Эти проверки остаются обязанностью специализированных компонентов и участника. Ограничение для CONFIGURABLE не переносится в PortRule/PortRules или фабрику.

## ResourceEndpointHandler

Реализован в `common.machine.port`; используется напрямую, с типизированным пустым ресурсом соответствующего контура.

```java
public final class ResourceEndpointHandler<R extends Resource>
    implements ResourceHandler<R> {
    public ResourceEndpointHandler(@NonNull ResourceHandler<R> delegate,
        @NonNull BooleanSupplier validity, @NonNull R emptyResource);

    @Override public int size();
    @Override public @NonNull R getResource(int index);
    @Override public long getAmountAsLong(int index);
    @Override public long getCapacityAsLong(int index, @NonNull R resource);
    @Override public boolean isValid(int index, @NonNull R resource);
    @Override public int insert(int index, @NonNull R resource, int amount,
        @NonNull TransactionContext transaction);
    @Override public int extract(int index, @NonNull R resource, int amount,
        @NonNull TransactionContext transaction);
}
```

Внешняя обёртка стандартного NeoForge ResourceHandler<R>. Не хранит содержимое и не определяет маршрут, допустимый режим, ограничения ресурса или действительность привязки самостоятельно. Переданные delegate, validity и emptyResource неизменны; null любого аргумента → NPE, !emptyResource.isEmpty() → IAE. Конструктор не обращается к delegate или validity. Пустое значение предоставляется вызывающей стороной в собственном типе R, не определяется по имени класса и не создаётся обёрткой. EnergyEndpointHandler остаётся самостоятельным, поскольку EnergyHandler не реализует индексный ResourceHandler<R>.

**Чтения.** При true от validity точно делегировать соответствующую операцию с исходными аргументами и вернуть её результат. При false не обращаться к делегату и не проверять индекс:

| Метод | Результат при недействительной привязке |
|---|---|
| size() | 0 |
| getResource(index) | Переданный emptyResource |
| getAmountAsLong(index) | 0L |
| getCapacityAsLong(index, resource) | 0L |
| isValid(index, resource) | false |

getCapacityAsLong/isValid проверяют resource на null до validity (NPE); пустой ресурс допустим как аргумент этих чтений, дополнительные проверки принадлежат делегату.

**Индексные insert/extract.** Сохранить последовательность:

1. Проверить resource, затем transaction на null (NPE).
2. TransferPreconditions.checkNonEmptyNonNegative(resource, amount): отклонить пустой ресурс и отрицательное количество (IAE), включая неправильные аргументы при недействительной привязке.
3. При amount == 0 вернуть 0, не проверяя validity и индекс, не вызывая делегат.
4. Проверить validity; при false вернуть 0 без проверки индекса и делегирования.
5. При true передать исходные index, resource, amount и TransactionContext делегату, вернуть фактический результат, в том числе частичный. Проверка индекса и допустимости передачи принадлежит делегату.

Не выполнять дополнительную симуляцию, повтор операции, замену транзакции или собственное уведомление об изменении содержимого. Исключения validity и delegate пробрасываются. validity читается заново при каждой достигнутой индексной операции/чтении, а не кешируется между вызовами.

Агрегатные методы остаются унаследованными от ResourceHandler: последовательный обход индексов, исходная транзакция, остановка при выполнении запроса или исчерпании доступных элементов; validity проверяется повторно индексными методами. Аргументы ресурса/количества проверяет также стандартная агрегатная операция; при пустом endpoint корректный агрегатный запрос может не достигнуть индексной проверки transaction. Не переопределять эти методы и не добавлять независимое условие доступности поверх существующего поведения.

Действительность физической привязки не равна предоставлению порта: временный DISABLED или отказ в передаче по политике не требует отзыва физической ссылки. При действительной привязке чтения делегируются, разрешение передачи определяет логический обработчик.

## PortEndpointRegistry

Реализован в `common.machine.port`. Каждый ресурсный участник создаёт собственный экземпляр с логическим поставщиком, фабрикой внешнего обработчика, проверкой runtime-допуска и физического присутствия. Используется непосредственно, без специализированных реестров.

```java
public final class PortEndpointRegistry<I extends PortId<?>, H> {
    public PortEndpointRegistry(
        @NonNull Function<I, H> delegateProvider,
        @NonNull BiFunction<H, BooleanSupplier, H> handlerFactory,
        @NonNull BooleanSupplier accessGate,
        @NonNull BiPredicate<I, WorldPortPoint> endpointValidity
    );
    public @NonNull H getOrCreate(@NonNull I portId,
        @NonNull WorldPortPoint worldPoint);
    public void revoke(@NonNull I portId);
    public void revokeMoved(
        @NonNull Function<I, Optional<WorldPortPoint>> resolvePort);
    public void clear();
}
```

Реестр принадлежит одному ресурсному участнику, хранит не более одной привязки на I. Не предъявляет ограничений к H (участник использует интерфейс соответствующего внешнего/логического обработчика, например ResourceHandler<R> либо EnergyHandler), не знает его операционный API, направление, правила, политику, мир, контекст машины или тип ресурса. Не публикует MachineResourceChanges и не отвечает за выдачу/скрытие capability. Используется в том же серверном контексте, что и участник; отдельная модель конкурентного доступа не вводится.

Все зависимости обязательны (null → NPE), конструктор не вызывает ни одну из них. delegateProvider лениво получает логический обработчик; handlerFactory принимает его и отдельный живой BooleanSupplier действительности. Фабрика обязана создавать новую внешнюю обёртку для новой привязки, не возвращать логический делегат напрямую или ранее созданную обёртку; она не должна выполнять передачу или преждевременно проверять validity. Реестр не знает операционный API H.

**Идентичность.** Внутренняя привязка содержит неизменные I, WorldPortPoint и внешнюю обёртку H. Для отличия поколений используется идентичность объекта привязки (==), не equals, не равенство точки/ID или обработчика. Supplier захватывает конкретную привязку; новая привязка не действительна до регистрации. Отозванная привязка не регистрируется повторно.

**getOrCreate.** Проверить portId/worldPoint на null; если существует привязка того же ID с равной мировой парой, сразу вернуть прежний H, не обращаясь к delegateProvider, handlerFactory, accessGate или endpointValidity. Иначе лениво получить делегат (отсутствие → IllegalStateException), создать новую привязку и обёртку с её собственным validity, проверить nonnull результат фабрики (NPE), затем зарегистрировать привязку вместо прежней. Исключение провайдера/фабрики пробрасывается, предыдущая запись сохраняется до успешного создания новой. Метод не определяет, следует ли предоставлять запрошенную точку: вызывается участником только после проверки допуска, поиска точки и предоставления.

**Живая действительность.** Supplier при каждом вызове выполняет с коротким замыканием именно этот порядок:

1. accessGate.getAsBoolean(); false → false.
2. Проверить, что под захваченным I в реестре находится тот же объект привязки; иначе false.
3. endpointValidity.test(I, worldPoint) — результат окончательной проверки владельцем.

При создании участник передаёт в accessGate свою проверку полного runtime-допуска; endpointValidity проверяет ownerPresent, наличие и равенство актуальной мировой пары через resolvePort, затем endpointPresent. Эти зависимости не проверяют предоставление или режим порта. При false предыдущего шага следующий не выполняется; исключения пробрасываются без повторов. Временный отказ проверки сам по себе не удаляет привязку.

**Отзыв и замена.**

- revoke(id): null ID → NPE; удалить зарегистрированную привязку независимо от её доступности; неизвестная запись — no-op.
- revokeMoved(resolvePort): null функции → NPE; проверить только зарегистрированные привязки, включая скрытые порты. Для каждого ID получить актуальный Optional мировой пары; пустой Optional или несовпадение позиции/грани удаляет запись, совпадение сохраняет идентичность. Null результата функции → NPE; исключение распространяется, атомарность всех удалений при исключении не обещается. Не вызывать delegateProvider, handlerFactory или проверки доступа. Порядок обхода привязок не гарантируется.
- clear(): удалить все записи, включая скрытые; пустой реестр — no-op. Не вызывать переданные зависимости.
- После удаления/замены supplier прежней обёртки уже не может вернуть true, даже при повторном создании такого же ID/позиции/грани или повторном открытии. Не отзывать привязки только из-за временной недоступности или смены режима.

**Граница участника.** getHandlerAt сохраняет прежний порядок: обязательная worldPos, проверка runtime, null side → null, поиск типизированного ID по точной паре, проверка предоставления через policy, только затем getOrCreate. Не проверять физическое присутствие раньше существующего live validity. При повороте участник вызывает revokeMoved до синхронизации предоставляемых точек; при явной физической замене известного порта — revoke даже если порт DISABLED; при закрытии — clear с сохранением гарантий [общего lifecycle](machine-lifecycle.md#открытие-закрытие-исключения). Участник сохраняет свои проверки применимости callbacks, порядок публикации, специальную синхронизацию энергетической передачи и обработку ошибок. Реестр не меняет момент вызова этих операций.

## PortExposureTracker

Реализован в `common.machine.port`. Каждый ресурсный участник создаёт собственный экземпляр по ID правил и использует его непосредственно для хранения снимка и накопления изменений. При закрытии Item/Fluid отзывают привязки в finally, FE сохраняет отдельное накопление ошибок для последующей синхронизации передачи.

```java
public final class PortExposureTracker<I extends PortId<?>> {
    public PortExposureTracker(@NonNull List<I> portIds);
    public void synchronize(@NonNull Map<I, WorldPortPoint> current,
        @NonNull Set<BlockPos> additionalCapabilityPositions,
        @NonNull MachineResourceChanges changes);
    public @NonNull Optional<WorldPortPoint> getExposedPoint(@NonNull I portId);
    public void close(@NonNull MachineResourceChanges changes);
}
```

Компонент хранит последний согласованный снимок предоставляемых мировых точек одного ресурсного контура. Порядок обхода определяется защитно скопированным List<I> portIds в порядке декларации правил, не порядком обхода карт. Начальный снимок — Map.of(). Null списка/элемента → NPE, дубликат ID → IAE, пустой список допустим. getExposedPoint возвращает значение из последнего снимка либо Optional.empty() для отсутствующего/неизвестного ID, null ID → NPE. Чтение не вычисляет доступность заново.

Только участник вычисляет полную актуальную карту предоставления: если подготовлен, для каждого ID в порядке правил проверяет policy.allowsInsert(id) || policy.allowsExtract(id), разрешённый порт преобразует в мировую пару; отсутствие точки для известного предоставляемого ID → IllegalStateException до синхронизации. Предоставление не зависит от наличия созданной внешней обёртки. Tracker не получает контекст, мир, policy, сторонние предикаты или реестр привязок; не проверяет runtimePrepared и не создаёт обработчики.

**synchronize.** Проверить обязательные аргументы (NPE), создать неизменяемую Map.copyOf(current) (null ID/значение → NPE), отклонить с IAE неизвестный ID в current до добавления изменений. Переданная карта содержит полный снимок, не частичное обновление; отсутствие записи означает, что порт не предоставляется. Для каждого объявленного I сравнить предыдущую и текущую WorldPortPoint по equals (обе части пары), включая отсутствие записи.

| Переход | Добавление в changes |
|---|---|
| Отсутствовал, появился | Capability и neighbor новой позиции |
| Был, исчез | Capability и neighbor прежней позиции |
| Изменение позиции или грани | Capability и neighbor прежней позиции, затем новой |
| Обе пары равны или обе отсутствуют | Нет изменений |

Для каждой затронутой точки сначала добавить capability change, затем neighbor change. После обхода всех ID добавить additionalCapabilityPositions **только** как capability changes, в порядке итерации переданного множества (null позиции → NPE при добавлении). [MachineResourceChanges](machine-lifecycle.md#machineresourcechanges) независимо дедуплицирует обе категории по позиции с сохранением порядка первого добавления; при смене одной грани одной позиции добавится по одному уведомлению каждой категории. Уже накопленные изменения не очищаются.

Только после успешного накопления всех изменений заменить снимок на новую неизменяемую карту; внешние изменения входной карты не изменяют снимок. Исключения синхронизации пробрасываются; последняя согласованная карта остаётся прежней, уже добавленные изменения не откатываются. Tracker не публикует changes.

**close.** Проверить changes на null до мутации. Независимо от готовности runtime пройти прежние предоставленные точки в порядке portIds и добавить capability/neighbor для каждой. RuntimeException/Error при обработке одной точки не прерывает обход остальных ID; первый сбой сохраняется, последующие отличные экземпляры добавляются как suppressed, без self-suppression. После обхода безусловно очистить снимок; затем пробросить первый сбой, если был. Повторный close пустого снимка не добавляет изменений. Не обращаться к живой доступности и не отзывать bindings самостоятельно.

**Граница участника и порядок событий.** Участник сохраняет проверку isRuntimePrepared() перед обычной синхронизацией и вычисление current вне Tracker; если runtime не подготовлен, обычная синхронизация не изменяет снимок и не добавляет дополнительные позиции. Lifecycle собирает изменения в переданном MachineResourceChanges без самостоятельной публикации; обычные события формируют собственный накопитель и публикуют только непустой после успешного обновления снимка.

| Событие | Последовательность |
|---|---|
| open | runtimePrepared = true; специальная синхронизация FE, если есть; собрать current и synchronize |
| onFacingChanged | Отозвать перемещённые bindings; специальная синхронизация FE; собрать current и synchronize |
| onPortAvailabilityChanged | При runtimeReady: специальная синхронизация FE, synchronize, публикация; не отзывать bindings |
| onPortEndpointChanged | При runtimeReady и известном ID: revoke, получить прежнюю предоставленную точку, передать её позицию как дополнительную capability; специальная синхронизация FE, synchronize и публикация |
| Callback изменения режима | markDirty, специальная синхронизация FE, synchronize; при наличии текущей точки добавить её neighbor change; публикация, затем адресный callback владельца |
| close | runtimePrepared = false; close Tracker с накоплением ошибок, clear Registry даже при сбое; оба состояния очищены до специальной синхронизации FE и повторного выброса первого сбоя с suppressed |

Действия специального FE-контура остаются у его участника. Переключение между предоставляемыми режимами без изменения точки не требует capability-инвалидации, но callback добавляет neighbor change; явная физическая замена требует отзыва даже без предоставления и дополнительной capability по прежней предоставленной позиции, если была. Не объединять предоставление с действительностью привязки и не менять порядок [общей публикации и ошибок закрытия](machine-lifecycle.md#открытие-закрытие-исключения).

## PortConfigurationSerializer

Пакет common.machine.port.serialization. Сериализация только режимов runtime-контура, не его содержимого, lifecycle или сетевых данных.

```java
public final class PortConfigurationSerializer {
    public static <I extends PortId<M>, M extends Enum<M> & PortMode>
    void save(@NonNull ValueOutput output, @NonNull String key,
        @NonNull PortConfiguration<I, M> configuration);

    public static <I extends PortId<M>, M extends Enum<M> & PortMode>
    void load(@NonNull ValueInput input, @NonNull String key,
        @NonNull PortRules<I, M> rules,
        @NonNull PortConfiguration<I, M> configuration,
        @NonNull PortPolicy<I, M> policy);
}
```

**Статус:** согласованный целевой контракт; до реализации участники используют плоские карты режимов. Решение о версионировании уточнено 2026-12-22 по [AS-MACHINE-029](../decisions/AS-MACHINE-029.md).

Статический компонент без состояния и экземпляров, все аргументы обязательны (null → NPE до работы с NBT). Участник передаёт собственный неизменный ключ секции; публичные save/load участника не получают ключ от владельца. Сериализатор владеет общей версией формата `FORMAT_VERSION = 1` и внутренними ключами `version` и `modes`. Сохраняются существующие внешние ключи `energy_ports`, `item_ports`, `fluid_ports`; каждый имеет самодостаточную секцию с собственной записью версии. FIXED не создаёт изменяемой конфигурации и не вызывает сериализатор режимов; содержимое хранилища сохраняет независимо.

Формат версии 1 (пример для произвольного ключа ресурсного контура):

```snbt
energy_ports: {
    version: 1,
    modes: {
        back: "OUTPUT",
        top: "INPUT"
    }
}
```

Секция — CompoundTag; `version` — IntTag, `modes` — CompoundTag со строковым ключом portId.value() и StringTag с точным mode.name(). Не использовать ordinal, список записей или тег типа ресурса. Идентификаторы `version` и `modes` внутри карты режимов допустимы и не конфликтуют с метаданными секции.

**save.** Создать дочернюю секцию output.child(key), записать putInt("version", FORMAT_VERSION) и создать дочернюю секцию modes. Получить configuration.snapshot() и для каждой записи выполнить putString(id.value(), mode.name()) в modes. Сохраняются все текущие записи, включая отключённые. Пустая CONFIGURABLE-конфигурация содержит version=1 и пустой CompoundTag modes. Порядок обхода карты не является частью формата. Не проверять живую доступность, не вызывать policy/callback.

**load.**

1. Создать полную изменяемую карту-кандидат из rules.defaultModes() независимо от прежнего состояния configuration. Взять disabledMode из configuration.getDisabledMode(), класс M — disabledMode.getDeclaringClass().
2. Прочитать исходный Tag секции через input.read(key, ExtraCodecs.NBT). Отсутствующую секцию оставить в defaults, присутствующую не CompoundTag — заменить все значения кандидата на disabledMode и перейти к применению.
3. Для CompoundTag проверить исходный тег version: отсутствие или тип, отличный от IntTag, — заменить все значения на disabledMode и перейти к применению. При IntTag со значением, отличным от FORMAT_VERSION, выбросить IllegalStateException с указанием ключа секции, обнаруженной и поддерживаемой версий **до** чтения modes и вызова restoreModes. Не преобразовывать числовые теги и не пытаться распознавать прежние форматы.
4. Для поддерживаемой версии проверить modes: отсутствие или тип, отличный от CompoundTag, — заменить все значения на disabledMode и перейти к применению. Для CompoundTag пройти только объявленные ID из карты-кандидата. Отсутствующий ключ оставляет соответствующий default. Присутствующую запись не StringTag заменить на disabledMode. StringTag разобрать через Enum.valueOf(modeClass, value) строго, без trim, нормализации, ordinal или числовых преобразований; IllegalArgumentException от разбора → disabledMode. Затем проверить policy.canChangeMode(ID, режим); запрещённый → disabledMode. Не создавать идентификаторы из неизвестных NBT-ключей.
5. Если не возникло исключение, один раз вызвать configuration.restoreModes(кандидат, policy), в том числе при отсутствующей секции, повреждённых данных или пустых правилах. Проверка допустимости при restoreModes сохраняется, а его merge-контракт не меняется. Режим отказа обязан быть допустим у CONFIGURABLE-порта по PortRuntimeValidator; сериализатор не должен принудительно записывать запрещённые значения в обход политики.

| Состояние входа | Результат |
|---|---|
| Секция отсутствует | defaultMode для всех объявленных портов |
| Секция неправильного типа | disabledMode для всех объявленных портов |
| version отсутствует или не IntTag | disabledMode для всех объявленных портов |
| version — IntTag с неподдерживаемым значением | IllegalStateException; конфигурация не изменяется, restoreModes не вызывается |
| modes отсутствует или не CompoundTag при version=1 | disabledMode для всех объявленных портов |
| Запись ID в корректной карте modes отсутствует | defaultMode данного порта |
| Запись неправильного типа, неизвестное имя или запрещённый режим | disabledMode для данного порта |
| Корректная разрешённая запись | Разобранный режим |
| Неизвестный ID внутри modes | Игнорируется |

Тип режима выводится из переданной константы, не из первой записи карты, имени DISABLED или конкретного ресурсного класса. Восстановление не публикует уведомления, не меняет содержимое, не вызывает dirty/runtime/configuration callback. Ошибка чтения или проверки политики до restoreModes не изменяет конфигурацию; исключение распространяется, сохраняются границы атомарности restoreModes. Исключение неподдерживаемой версии не перехватывается участником для подмены режимов defaults или disabledMode; это отказ восстановления конфигурации, не гарантия атомарности загрузки всего механизма или предотвращения перезаписи мира внешним вызывающим кодом. См. [контракты сохранения](persistence-and-networking.md).

Автоматическая миграция промежуточных форматов неопубликованного мода не поддерживается: плоские карты без метаданных не читаются как прежний формат, отдельная секция astralspace_energy_ports не читается и не записывается общим сериализатором. Не адаптировать автоматически потребителей другого контракта восстановления; удаление прежнего API рассматривается отдельно после проверки потребителей и регрессий.
