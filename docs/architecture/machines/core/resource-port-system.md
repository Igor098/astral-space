# Общая инфраструктура ресурсных портов

**Статус:** целевая техническая спецификация; архитектурное решение утверждено, предложенный API подлежит ревью до реализации.  
**Область:** common.machine.port.  
**Связанные решения:** [AS-MACHINE-029](../decisions/AS-MACHINE-029.md), [AS-MACHINE-030](../decisions/AS-MACHINE-030.md).  
**Проверки:** [матрица тестирования](../test-matrix.md#общая-инфраструктура-ресурсных-портов).

## Назначение и границы

Общие типизированные компоненты используются напрямую, без специализированных обёрток и наследования runtime-участников. Направление зависимостей — от ресурсного контура к общему пакету; общий пакет не зависит от конкретных ID, режимов, хранилищ или участников. Экземпляры конфигураций, правил, топологий и привязок разных контуров независимы. Общие records не содержат runtime-тег типа ресурса: пустые топологии и пустые правила одного ConfigurationType могут быть равны при разных generic-параметрах. Равенство контейнера не определяет идентичность ресурсного контура; специализированные PortId разных ресурсов по-прежнему не равны.

Каждый контур определяет собственные идентификаторы, перечисление режимов, маршруты, логические обработчики, хранилище и алгоритмы передачи. Координация допуска, lifecycle и публикации принадлежит [Machine Core](machine-lifecycle.md). Общие компоненты не меняют ресурсные контракты, форматы NBT или сетевые коды. До замены действующих типов их технические спецификации описывают реализованный API.

В сигнатурах далее NPE — NullPointerException, IAE — IllegalArgumentException. Все обязательные аргументы и элементы обязательных коллекций проверяются на null, если не указано иное.

## PortId и PortMode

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
- Конструктор каждого специализированного ID делегирует проверку PortIdValidator: null → NPE; isBlank или неравенство strip → IAE. Не нормализовать значение: регистр и внутренние пробельные символы сохраняются; уникальность внутри контура проверяют потребители ID. Сообщение ошибки должно описывать нарушенный инвариант.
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

Обе политики защитно копируют карты, ConfigurablePortPolicy — также вложенные множества; null ключ/значение/элемент → NPE, пустое множество порта → IAE. Пустая карта допустима. Конструкторы не вызывают availability/modeProvider. isAvailable известного порта каждый раз вызывает availability, не читает режим; неизвестного — false без зависимости.

- FixedPortPolicy: getMode известного порта → фиксированный режим, неизвестного → disabledMode. canChangeMode всегда false, даже для текущего режима, без вызова доступности.
- ConfigurablePortPolicy: getMode неизвестного ID → disabledMode без modeProvider; известного — текущее значение modeProvider, если оно не null и входит в allowedModes, иначе disabledMode. canChangeMode проверяет membership, неизвестный ID → false; не вызывает modeProvider/availability.

## PortConfiguration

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

Фабрика без состояния и кеша; все обязательные аргументы проверяются даже в FIXED (NPE), disabledMode нейтрален (IAE при нарушении), Result отклоняет null policy. FIXED создаёт FixedPortPolicy из defaultModes; configuration == null, callback обязателен, но не используется. CONFIGURABLE создаёт PortConfiguration из defaultModes и ConfigurablePortPolicy из allowedModes с configuration::getMode, возвращает оба связанных экземпляра. Передаёт один и тот же typed disabledMode всем созданным компонентам.

Фабрика принимает пустые rules обоих типов и CONFIGURABLE без разрешённого DISABLED; полноценный runtime проверяет обязательность отключения отдельно. Не вызывает availability, modeProvider или callback при сборке, не изменяет исходные правила. Каждый вызов создаёт независимый набор компонентов. Действия через конфигурацию наблюдаются политикой сразу, без пересборки.

## PortPoint и PortTopology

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

```java
public final class PortRuntimeValidator {
    public static <I extends PortId<M>, M extends Enum<M> & PortMode>
    void validate(@NonNull PortRules<I, M> rules,
        @NonNull PortTopology<I> topology, @NonNull M disabledMode);
}
```

Валидатор без состояния, не создаёт компоненты. Runtime-участник вызывает validate при сборке собственного контура, до создания политик и обработчиков. Типы I и M согласованы между rules, topology и переданным режимом отказа.

1. Проверить обязательные аргументы (null → NPE).
2. Сравнить множества ID из rules.portIds() и topology.portIds() на равенство, независимо от порядка объявления. Недостающий или лишний ID → IAE. Дубликаты отклонены самими правилами и топологией; два пустых множества допустимы.
3. Проверить нейтральность disabledMode по общему контракту (любой разрешённый поток → IAE); не выводить его из имени перечисления.
4. Для FIXED не проверять membership disabledMode. Для CONFIGURABLE каждый набор allowedModes обязан содержать именно переданный disabledMode, иначе IAE с ID порта. Иной нейтральный режим не заменяет выбранный режим отказа. Пустая конфигурация обоих типов допустима при пустой топологии.

validate не сравнивает порядок точек и правил, не изменяет аргументы, не обращается к контексту, миру, поставщикам режимов или callbacks. Не проверяет резервуары, слоты, маршруты, готовность структуры, присутствие физического порта или общую подготовленность runtime. Эти проверки остаются обязанностью специализированных компонентов и участника. Ограничение для CONFIGURABLE не переносится в PortRule/PortRules или фабрику.
