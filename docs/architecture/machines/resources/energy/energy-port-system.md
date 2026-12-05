# Энергетические порты (FE)

**Статус:** общие FE-порты, самостоятельный runtime, физические привязки и событийная инвалидация реализованы и проверены; генераторная база адаптирована. Реальные хэтчи и конкретные генераторы — отдельные задачи.  
**Область:** common/energy/port, common/energy/generation, common/energy/runtime.  
**Связанные решения:** [001](../../decisions/AS-MACHINE-001.md), [003](../../decisions/AS-MACHINE-003.md), [023](../../decisions/AS-MACHINE-023.md), [024](../../decisions/AS-MACHINE-024.md), [029](../../decisions/AS-MACHINE-029.md).  
**Источник:** согласованные контракты AS-MACHINE-024 и Java-исходники на `1051886e877405438425703d5e0e0685a518a653`. Реализованные компоненты и исторические интеграционные алгоритмы этапа 9 описаны отдельно от реализованного контракта FE-runtime (1902b1a, 8fee634, ceff14c); его проектный источник — [сохранённый ADR 029, PR #8](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-029.md) и согласованные спецификации.

## Разделение ответственности

Статическое правило определяет допустимые режимы, конфигурация хранит пользовательский выбор, политика вычисляет актуальное разрешение операции. Физическая топология независима от них. Наличие EnergyComponent или визуального порта само по себе не предоставляет capability. Общие компоненты портов не ограничены генераторами; правила конкретной машины задаются её определением.

## EnergyPortId и EnergyPortMode

```java
public record EnergyPortId(String value) {}
public enum EnergyPortMode {
    INPUT, OUTPUT, DISABLED;
    public boolean allowsInsert();
    public boolean allowsExtract();
}
```

ID идентифицирует логический порт внутри одной машины, не мировую позицию, Direction или текущий режим. Конструктор отвергает null (NPE), isBlank() и значение, отличное от собственного strip() (IAE). Внутренние пробелы и регистр сохраняются; равенство record по точной строке. Имена вида coal_generator.back — соглашение, а не проверяемый шаблон. Поворот и недоступность не меняют ID.

INPUT разрешает только вставку, OUTPUT — только извлечение, DISABLED — ни то, ни другое. BOTH и SERVICE для FE отсутствуют. Методы enum проверяют только направление, не физическую доступность. Режим не подменяет факт объявления порта.

## EnergyPortRule и EnergyPortRules

```java
public record EnergyPortRule(
    @NonNull EnergyPortId portId,
    @NonNull EnergyPortMode defaultMode,
    @NonNull Set<EnergyPortMode> allowedModes
) {
    public boolean allowsMode(@NonNull EnergyPortMode mode);
}

public record EnergyPortRules(
    @NonNull ConfigurationType configurationType,
    @NonNull List<EnergyPortRule> rules
) {
    public enum ConfigurationType { FIXED, CONFIGURABLE }
    public @NonNull @Unmodifiable List<EnergyPortId> portIds();
    public @NonNull @Unmodifiable Map<EnergyPortId, EnergyPortMode> defaultModes();
    public @NonNull @Unmodifiable Map<EnergyPortId, Set<EnergyPortMode>> allowedModes();
}
```

- Rule: обязательные ссылки и элементы множества, null — NPE. Защитная копия Set.copyOf. Пустое множество или defaultMode вне множества — IAE. allowsMode валидирует null и проверяет только принадлежность. Координат нет.
- Rules: явно заданный ConfigurationType, защитная List.copyOf, null аргументов/элементов — NPE, повтор ID — IAE. FIXED требует ровно один режим на каждый порт; CONFIGURABLE минимум два. Пустой список допустим для обоих типов. Смешанный тип на уровне одной машины не поддерживается текущим контрактом.
- portIds() сохраняет порядок объявления, включая DISABLED; defaultModes()/allowedModes() возвращают неизменяемые карты, множества в allowedModes также неизменяемы. Порядок обхода карт не гарантирован. Record сам по себе не гарантирует глубокой неизменяемости; её обеспечивают защитные копии.
- Общие Rule/Rules не требуют DISABLED в каждом наборе и не запрещают INPUT. Они не проверяют топологию, состояние мира или роль генератора. Генераторная CONFIGURABLE-модель с двумя допустимыми FE-режимами фактически требует OUTPUT и DISABLED.

## EnergyPortPolicy

```java
public interface EnergyPortPolicy {
    EnergyPortMode getMode(@NonNull EnergyPortId portId);
    boolean isAvailable(@NonNull EnergyPortId portId);
    boolean canChangeMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode);
    default boolean allowsInsert(@NonNull EnergyPortId portId);
    default boolean allowsExtract(@NonNull EnergyPortId portId);
}
```

Default-методы валидируют ID и вычисляют isAvailable(id) && getMode(id).allowsInsert()/allowsExtract() с коротким замыканием. При недоступности getMode не вызывается. Реальные операции проверяют живую политику, а не кэшируют разрешения. getMode независимо от доступности; недоступный OUTPUT не превращается в DISABLED. isAvailable не означает разрешение операции (DISABLED может быть физически доступен). canChangeMode — допустимость настройки, не фактическое изменение и не проверка runtime.

## FixedEnergyPortPolicy

```java
public FixedEnergyPortPolicy(
    Map<EnergyPortId, EnergyPortMode> modes,
    Predicate<EnergyPortId> availability
);
```

Final-класс, обязательные аргументы; Map.copyOf защищает карту и отклоняет null ключа/значения. Пустая карта допустима. Конструктор не вызывает предикат. getMode возвращает заданный режим или DISABLED для неизвестного ID. isAvailable для неизвестного ID возвращает false без вызова предиката, иначе вызывает переданный предикат каждый раз. canChangeMode после проверки обоих аргументов всегда false, даже для неизменного режима. Все методы отклоняют null аргументы. Изменяемая конфигурация не требуется.

## ConfigurableEnergyPortPolicy

```java
public ConfigurableEnergyPortPolicy(
    Map<EnergyPortId, Set<EnergyPortMode>> allowedModes,
    Function<EnergyPortId, EnergyPortMode> modeProvider,
    Predicate<EnergyPortId> availability
);
```

Final-класс, обязательные аргументы и элементы. Глубокая защитная копия неизменяемой карты и Set.copyOf каждого множества. Null — NPE, пустое множество — IAE. Пустая карта и одноэлементные множества допустимы на уровне политики: проверка cardinality FIXED/CONFIGURABLE принадлежит Rules. Конструктор не вызывает переданные функции.

- getMode для неизвестного порта — DISABLED без обращения к provider. Для известного читает provider заново; null или недопустимый результат даёт безопасный эффективный DISABLED, даже если его нет в разрешённом множестве. Не изменяет сохранённый режим.
- isAvailable для неизвестного порта false без предиката, для известного — живой предикат независимо от режима.
- canChangeMode проверяет принадлежность разрешённому множеству, независимо от availability и provider; неизвестный ID — false. При одинаковом режиме допустимость остаётся true, если он разрешён.
- Null аргументов методов — NPE. Исключения переданных функций не перехватываются. Нет обращения к миру или управления lifecycle внутри политики.

## EnergyPortConfiguration

```java
public EnergyPortConfiguration(
    Map<EnergyPortId, EnergyPortMode> initialModes,
    Consumer<EnergyPortId> onConfigurationChanged
);
public EnergyPortMode getMode(EnergyPortId portId);
public @NonNull @Unmodifiable Map<EnergyPortId, EnergyPortMode> snapshot();
public boolean changeMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode,
                          @NonNull EnergyPortPolicy policy);
public void restoreModes(@NonNull Map<EnergyPortId, EnergyPortMode> restoredModes,
                         @NonNull EnergyPortPolicy policy);
```

- Final-класс владеет mutable HashMap, созданной из Map.copyOf(initialModes), и обязательным Consumer<EnergyPortId>. Null карты, ключа, значения или callback — NPE. Пустая карта допустима; конструктор не проверяет правила и не уведомляет.
- getMode читает сохранённое значение или DISABLED для отсутствующего ID. snapshot() — отдельная неизменяемая копия.
- changeMode валидирует аргументы, сначала спрашивает policy.canChangeMode. При запрете или равенстве с текущим режимом возвращает false без записи и callback. Иначе записывает новый режим, синхронно вызывает callback с ID ровно один раз, возвращает true. При исключении callback уже записанный режим не откатывается, повторного вызова нет. Проверка физической доступности не входит в этот метод.
- restoreModes валидирует всю карту через Map.copyOf до мутации; null элементы не приводят к частичной записи. Для каждого допустимого по policy.canChangeMode значения обновляет запись; запрещённые пропускает. Не удаляет остальные записи, не вызывает callback, даже если значения изменились. Нет гарантии атомарности при исключении самой policy посреди обхода.
- Компонент не хранит policy как поле, не владеет NBT, topology, world, capability или dirty-маркировкой. Допускает неполную карту; фабрика создаёт полную defaultModes. Выбор defaultMode или DISABLED при повреждении NBT — обязанность владельца, не restoreModes. Точные правила — [persistence-and-networking.md](../../core/persistence-and-networking.md).

## EnergyPortPolicyFactory

```java
public record Result(
    @NonNull EnergyPortPolicy policy,
    @Nullable EnergyPortConfiguration configuration
) {}
public static @NonNull Result create(
    @NonNull EnergyPortRules rules,
    @NonNull Predicate<EnergyPortId> availability,
    @NonNull Consumer<EnergyPortId> onConfigurationChanged
);
```

Public final utility-класс с приватным конструктором, без состояния, кэширования и отдельного интерфейса. Result вложен в фабрику: требует ненулевую policy, допускает null configuration. Согласованность пары гарантирует create, не прямое создание Result.

- Все три аргумента обязательны, в том числе callback для FIXED.
- FIXED: new FixedEnergyPortPolicy(rules.defaultModes(), availability), configuration=null.
- CONFIGURABLE: new EnergyPortConfiguration(rules.defaultModes(), callback), new ConfigurableEnergyPortPolicy(rules.allowedModes(), configuration::getMode, availability). Возвращается именно та конфигурация, которую читает policy.
- Каждый вызов создаёт независимые компоненты; пустые правила обоих типов допустимы. Не запрещает INPUT и не добавляет ограничений конкретной машины.
- При создании нет вызова availability/callback, обращения к миру, изменения режима, NBT restore или refreshAvailablePorts. Фабрика не собирает FE-контроллеры. Владелец отвечает за доступность и последствия смены режима. Контракты Fluid и топливных callbacks этим не изменяются.

## GeneratorEnergySpec и GeneratorConfiguration

```java
public record GeneratorEnergySpec(
    long energyCapacity, int maxOutputPerTick, int generationPerTick
) {}
public record GeneratorConfiguration(
    @NonNull GeneratorEnergySpec energy,
    @NonNull EnergyPortRules portRules,
    @NonNull EnergyPortTopology topology
) {}
```

Оба record находятся в common/energy/generation. EnergySpec требует положительные параметры и generationPerTick <= energyCapacity; нарушение — IAE. generationPerTick и maxOutputPerTick независимы; последний может превышать ёмкость. Фактическая передача ограничивается запасом, бюджетом и policy. Отдельная GeneratorProductionSpec не нужна; длительность и расход топлива не входят в статические энергетические характеристики.

Configuration отклоняет null компонентов (NPE). Сравнивает множества portRules.portIds() и topology.portIds() — требуется точное совпадение, не одинаковый порядок. Несовпадение или любой Rule, разрешающий INPUT, — IAE. Поэтому CONFIGURABLE генератора допускает OUTPUT и DISABLED, FIXED — единственный допустимый режим. Пустые согласованные правила и топология допустимы. Равенство наборов — реализованный контракт GeneratorConfiguration и целевой инвариант общей FE-базы по целевому контракту FE-базы; не переносить его автоматически на другие ресурсные подсистемы. Для CONFIGURABLE каждый порт обязан разрешать DISABLED на уровне владельца FE-контура, не на уровне EnergyPortRules или фабрики. FIXED допускает любой одиночный режим, с учётом запрета INPUT для генератора. Уникальность точек валидируется топологией; record не дублирует её проверки.

Передаётся базовому генератору одним аргументом super(..., configuration). Конструирование, фактическое использование, согласование и callbacks владельца — [generator-system.md](../../generators/generator-system.md).

## Физическая топология

Источник: EnergyPortPoint.java, EnergyPortTopology.java, MachineSide.java и MachineSideDirections.java, сверено на `78228e34d322c2efa47dbebae3c764f81f9a538e`. Топология — чистое геометрическое определение, без доступа к миру и без runtime-проверок.

### EnergyPortPoint и WorldPortPoint

```java
public record EnergyPortPoint(
    @NonNull EnergyPortId portId,
    @NonNull BlockPos localOffset,
    @NonNull Direction localOutwardFace
) {}
// Общий тип в common.machine:
public record WorldPortPoint(
    @NonNull BlockPos worldPos,
    @NonNull Direction outwardFace
) {}
```

- Обе записи отклоняют null любого компонента (NPE). BlockPos сохраняется через immutable(), поэтому последующее изменение переданного MutableBlockPos не меняет позицию, равенство или hashCode записи.
- EnergyPortPoint содержит логический ID и локальные целочисленные координаты относительно NORTH; допускаются ZERO, отрицательные координаты, ненулевой Y и все шесть внешних граней. Сам record не проверяет уникальность в топологии.
- WorldPortPoint описывает исключительно физическую пару мировых позиции и внешней грани; ID в нём нет. Сравнение record по значениям всех компонентов. Совпадение геометрии не доказывает актуальность привязки или принадлежность хэтча.

В 359f443 вложенный EnergyPortTopology.WorldPortPoint перенесён в самостоятельный [WorldPortPoint](../../core/machine-lifecycle.md#worldportpoint) пакета common.machine. resolvePort и потребители FE используют общий тип, семантика геометрии сохранена; регрессия подтверждена.

### EnergyPortTopology

```java
public record EnergyPortTopology(@NonNull List<EnergyPortPoint> points) {
    // Общий тип — common.machine.WorldPortPoint.
    public @NonNull @Unmodifiable List<EnergyPortId> portIds();
    public @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull EnergyPortId portId,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    );
    public @NonNull Optional<EnergyPortId> findPort(
        @NonNull BlockPos worldPos,
        @NonNull Direction outwardFace,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    );
}
```

- Конструктор выполняет List.copyOf: null списка или элемента — NPE, пустая топология допустима, порядок объявления сохраняется. Повтор логического ID или физической пары (localOffset, localOutwardFace) — IAE, включая повтор той же записи. Один offset с разными гранями и одна грань в разных позициях допустимы.
- points() и portIds() — неизменяемые списки; portIds() сохраняет порядок. Равенство топологий учитывает порядок и значения точек. Согласование набора ID с правилами выполняет GeneratorConfiguration в реализации этапа 9; в целевой архитектуре его проверяет также владелец общей FE-базы, не сама топология.
- resolvePort валидирует ID, origin, facing перед поиском (даже при пустой топологии или неизвестном ID). Сравнение ID по equals; возвращает вычисленную WorldPortPoint или Optional.empty().
- findPort валидирует все аргументы до поиска, сравнивает одновременно мировую позицию и внешнюю грань каждой преобразованной точки. Возвращает соответствующий ID или Optional.empty(). Позиция соседа не является позицией порта; совпадения только грани либо только позиции недостаточно.
- Оба метода принимают только горизонтальный facing (NORTH/EAST/SOUTH/WEST), null — NPE, UP/DOWN — IAE. Внешняя грань может быть вертикальной. Результат вычисляется заново относительно переданных origin и facing; прежний origin/поворот не кэшируются. В текущем коде используется последовательный поиск по списку; отдельный mapper или индекс заранее не вводится.
- Топология не проверяет загруженность чанков, доступность, режим, принадлежность структуре и capability; успешный поиск не разрешает передачу.

### Преобразование координат

Minecraft: +X = EAST, +Y = UP, +Z = SOUTH. Локальные координаты и локальная внешняя грань заданы относительно FACING=NORTH. Реализованные private rotateOffset, rotateFace и toWorldPoint обеспечивают один и тот же поворот позиции и направления.

| FACING | Поворот смещения (x, y, z) | Поворот горизонтальной грани |
|---|---|---|
| NORTH | (x, y, z) | Без изменения |
| EAST | (-z, y, x) | getClockWise() |
| SOUTH | (-x, y, -z) | getOpposite() |
| WEST | (z, y, -x) | getCounterClockWise() |

worldPos = origin.offset(rotatedOffset). UP/DOWN и Y сохраняются при каждом повороте. Исходная топология, правила, ID и пользовательские режимы не меняются. Результирующая позиция не зависит от последующих изменений исходного mutable origin.

Контрольный пример из согласованного ADR: origin=(100,64,200), P1=(-1,0,1), P2=(1,0,1), обе локальные грани SOUTH.

| FACING | P1 (мировая позиция, грань) | P2 (мировая позиция, грань) |
|---|---|---|
| NORTH | (99,64,201), SOUTH | (101,64,201), SOUTH |
| EAST | (99,64,199), WEST | (99,64,201), WEST |
| SOUTH | (101,64,199), NORTH | (99,64,199), NORTH |
| WEST | (101,64,201), EAST | (101,64,199), EAST |

Последние две строки — применение тех же утверждённых формул. Для любого корректного origin/facing обратный поиск по полученной точке возвращает исходный ID.

### MachineSide и MachineSideDirections

Общие классы находятся в common/machine, не в FE-топологии. MachineSide — FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM. MachineSideDirections — final utility-класс с приватным конструктором.

```java
public static Direction toWorld(MachineSide side, Direction facing);
public static MachineSide fromWorld(Direction direction, Direction facing);
```

| MachineSide | Мировое направление | При NORTH |
|---|---|---|
| FRONT | facing | NORTH |
| BACK | facing.getOpposite() | SOUTH |
| LEFT | facing.getClockWise() | EAST |
| RIGHT | facing.getCounterClockWise() | WEST |
| TOP | UP | UP |
| BOTTOM | DOWN | DOWN |

LEFT/RIGHT соответствуют принятой ориентации машины, не зеркальной трактовке. toWorld и fromWorld взаимно обратны для шести сторон при любом горизонтальном facing. Null аргументов — NPE, вертикальный facing — IAE. fromWorld перебирает MachineSide.values() и сопоставляет toWorld; если соответствия нет, IllegalStateException (для корректных аргументов соответствие существует). EnergyPortTopology использует локальный Direction и собственные математические преобразования, не MachineSide как идентификатор.

### Использование владельцем

У одноблочной машины origin = getBlockPos(), точки имеют ZERO offset и различаются гранями. У будущего мультиблока текущий проект использует origin контроллера и ненулевые смещения; математический API не требует такого выбора origin. Общая геометрия не требует отдельного ControllerBlockEntity у обычного блока. Не добавлять ветвление isMultiblock ради поворота. getFacing() генератора возвращает HORIZONTAL_FACING или NORTH при отсутствии свойства; не хранит отдельный NBT ориентации. Поворот обрабатывается владельцем в setBlockState, физические привязки отзываются избирательно. Порядок lifecycle — [generator-system.md](../../generators/generator-system.md); актуальность физических обёрток и инвалидация описаны в следующих разделах.

### Покрытие геометрии

В исходниках существуют EnergyPortPointTest, EnergyPortTopologyTest и MachineSideDirectionsTest. Сверены перечни тестовых методов: проверки неизменяемости BlockPos, уникальности ID/физических точек, порядка объявления, отрицательных/вертикальных координат, всех 24 комбинаций facing и наружной грани, смены origin/facing, двух портов с одной гранью, прямого/обратного поиска, некорректных аргументов и взаимной обратимости локальных сторон. Это перечисление имеющихся сценариев, не новый подтверждённый результат тестового запуска. Проверки реальной структуры и физической привязки выходят за пределы чистой геометрии.

## Логический и физический обработчики

Источник: EnergyPortHandler.java, EnergyEndpointHandler.java и AbstractGeneratorBlockEntity.java, сверено на `264633ec49c24fbbc0d4076736dc4be6969b3ffa`. Два обработчика реализуют NeoForge EnergyHandler, но имеют разные обязанности. Логический обработчик связывает ID с политикой и операциями общего буфера; физический проверяет действительность подключения. Они не владеют отдельными запасами FE.

### EnergyPortHandler

```java
public final class EnergyPortHandler implements EnergyHandler {
    public EnergyPortHandler(
        EnergyPortId portId,
        EnergyPortPolicy policy,
        EnergyPortOperations operations
    );
    public long getAmountAsLong();
    public long getCapacityAsLong();
    public int insert(int amount, @NonNull TransactionContext transaction);
    public int extract(int amount, @NonNull TransactionContext transaction);
}
```

- Три обязательные зависимости сохраняются в final-полях; null — NPE. Конструктор не обращается к policy и operations.
- getAmountAsLong()/getCapacityAsLong() непосредственно читают общий запас и вместимость через operations.getStoredEnergy()/getCapacity(). Не проверяют режим и доступность, не ограничивают long диапазоном int.
- insert/extract сначала проверяют неотрицательность amount (IAE при отрицательном), затем возвращают 0 для нуля без policy/delegate. Для положительного запроса проверяют живую policy.allowsInsert()/allowsExtract(); запрет возвращает 0. При разрешении передают точные portId, amount и transaction в соответствующий метод operations; результат не пересчитывается.
- Важное отличие от внешней обёртки: логический handler в текущем коде не выполняет самостоятельную Objects.requireNonNull(transaction). Нулевые/запрещённые запросы завершаются до делегирования; при разрешении проверку контекста выполняет соответствующий operations. Это описание существующей реализации, не новое требование ослабить валидацию.
- Изменение режима и доступности учитывается без пересоздания handler. Исключения policy/operations не скрываются. Handler не вычисляет квоты, не управляет транзакциями и не проверяет физическую идентичность. Общий EnergyPortOperations и реализованный диспетчер — [energy-system.md](energy-system.md#energyportdispatcher).

### EnergyEndpointHandler

```java
public final class EnergyEndpointHandler implements EnergyHandler {
    public EnergyEndpointHandler(
        @NonNull EnergyHandler delegate,
        @NonNull BooleanSupplier validity
    );
    public long getAmountAsLong();
    public long getCapacityAsLong();
    public int insert(int amount, @NonNull TransactionContext transaction);
    public int extract(int amount, @NonNull TransactionContext transaction);
}
```

- Delegate и validity обязательны; null — NPE. Конструктор не вызывает зависимости.
- Чтение запаса/ёмкости каждый раз спрашивает validity; при false возвращает 0L без delegate, при true делегирует. При действительной, но временно недоступной привязке чтение по-прежнему может показать общий буфер — логическая политика ограничивает передачу, а не чтение.
- insert/extract сначала проверяют ненулевой transaction, затем неотрицательность amount, затем нулевой запрос (0 без проверки validity), затем живую validity. При false возвращают 0 без delegate; при true передают точный amount и transaction в соответствующую операцию. Ошибка аргумента не скрывается даже при недействительной привязке.
- Обёртка не управляет состоянием мира, бюджетом или политикой, не открывает транзакцию и не кэширует результат проверки. Исключение validity пробрасывается без делегирования, исключение delegate — без повторной попытки. Сам BooleanSupplier может переходить false → true; окончательность отзыва обеспечивает владелец, а не необратимый флаг внутри декоратора.

<a id="целевой-runtime-и-физические-привязки-a36"></a>

## Целевой runtime и физические привязки

В реализованной архитектуре общие FE-порты находятся в самостоятельном EnergyRuntimeParticipant, которым владеет AbstractEnergyMachineBlockEntity; общий жизненный цикл, facing и публикация инвалидации принадлежат AbstractMachineBlockEntity. Конструкторы, однократный bind, поля и API владельца — [energy-system.md](energy-system.md#целевой-контракт-общей-fe-базы); общий координатор — [machine-lifecycle.md](../../core/machine-lifecycle.md). Следующий раздел описывает реализованный контракт runtime; заголовок сохранён для стабильности ссылок.

### EnergyRuntimeParticipant

Самостоятельный public final класс в common.energy.runtime, реализует MachineRuntimeParticipant. FE-база владеет экземпляром и сохраняет свои делегаты; участник не знает о генераторе, контроллерах направлений, Push, редстоуне или игровом времени.

```java
public EnergyRuntimeParticipant(
    @NonNull MachineRuntimeContext context,
    long capacity,
    @NonNull EnergyPortRules portRules,
    @NonNull EnergyPortTopology portTopology,
    @NonNull BooleanSupplier structureReady,
    @NonNull Predicate<EnergyPortPoint> portPhysicallyAvailable,
    @NonNull BiPredicate<EnergyPortId, WorldPortPoint> endpointPresent,
    @NonNull Runnable onEnergyChanged,
    @NonNull Consumer<EnergyPortId> onConfigurationChanged,
    @NonNull Runnable synchronizeTransferPorts
);

private final MachineRuntimeContext context;
private final EnergyComponent energy;
private final EnergyPortRules portRules;
private final EnergyPortTopology portTopology;
private final EnergyPortPolicy portPolicy;
private final @Nullable EnergyPortConfiguration portConfiguration;
private @Nullable Map<EnergyPortId, EnergyPortHandler> portHandlers;
private final Map<EnergyPortId, EnergyEndpointBinding> endpointBindings;
private Map<EnergyPortId, WorldPortPoint> exposedPorts;
private boolean runtimePrepared = false;
```

Все зависимости и callbacks обязательны, кроме явно nullable состояния; capacity и правила проверяются по существующим контрактам. Предикаты/callbacks final. Конструктор не обращается к миру, не вызывает hooks, не открывает runtime. Создаёт EnergyComponent с callback dirty и onEnergyChanged, единственную policy/configuration; множества ID rules/topology совпадают, CONFIGURABLE требует DISABLED. Одноразовый bind после создания специализированных контроллеров: null-карта — объявленные несвязанные порты, пустая — нет портов (bind запрещён), непустая — связаны; повторный bind ISE. validateRuntimeDependencies проверяет bind даже без серверного контекста. EnergyEndpointBinding — приватный вложенный класс участника.

```java
public @NonNull EnergyComponent getEnergyComponent();
public @NonNull EnergyPortRules getPortRules();
public @NonNull EnergyPortTopology getPortTopology();
public @NonNull EnergyPortPolicy getPortPolicy();
public boolean isRuntimeReady();
public void bindPortOperations(@NonNull EnergyPortOperations operations);
public void validateRuntimeDependencies();
public @NonNull EnergyPortMode getPortMode(@NonNull EnergyPortId portId);
public boolean changePortMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode);
public @NonNull Optional<WorldPortPoint> resolvePort(@NonNull EnergyPortId portId);
public @Nullable EnergyHandler getHandlerForSide(@Nullable Direction side);
public @Nullable EnergyHandler getHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side);
public void onPortAvailabilityChanged();
public void onPortEndpointChanged(@NonNull EnergyPortId portId);
public void save(@NonNull ValueOutput output);
public void load(@NonNull ValueInput input);
```

Плюс три метода MachineRuntimeParticipant. getHandlerForSide использует context.origin; resolvePort — текущие origin/facing. Не раскрывать mutable configuration, карты и снимки. Prepared использует runtimePrepared && context.serverContext; ready дополнительно context.runtimeOpen. Физический допуск требует context.ownerPresent и endpointPresent наряду с идентичностью binding и актуальной топологией. portPhysicallyAvailable/structureReady — внутренняя доступность передачи, не физическая идентичность. Обычная инвалидация через context.capabilityInvalidator, lifecycle через collector. При изменении запаса context.markDirty предшествует onEnergyChanged. При фактической смене режима после записи конфигурации порядок: context.markDirty → synchronizeTransferPorts → согласование snapshot и публикация затронутых позиций → onConfigurationChanged(portId); synchronizeTransferPorts делегирует специализированному уровню, не требует OPEN при подготовке/закрытии, не выполняет передачу. save/load охватывают energy и energy_ports тихо, без изменения форматов. [FE-база и bind](energy-system.md#конструирование-и-bind).

<a id="a364-подготовка-vs-внешний-допуск"></a>

### Подготовка vs внешний допуск

В участнике private isRuntimePrepared = runtimePrepared && context.serverContext; public isRuntimeReady = prepared && context.runtimeOpen. FE-база сохраняет protected final isEnergyRuntimeReady() как делегат.

| Состояние | prepared | ready |
|---|---|---|
| CLOSED | false | false |
| OPENING после подготовки Energy | true | false |
| OPEN (штатно) | true | true |
| Согласование поворота | true | false |
| CLOSING до Energy.close | true | false |
| После Energy.close | false | false |

Внутренняя политика, сбор exposed snapshot и sync используют prepared; внешние запросы/операции, endpoint validity, тик, изменения конфигурации, статистика, соседи и редстоун — ready. Чтение FE/ёмкости/логического режима, NBT не требуют OPEN.

EnergyRuntimeParticipant:

- open: prepared=true, synchronizeEnergyTransferPorts(), synchronizeExposedEnergyPorts(emptySet, collector); без передачи и внешней публикации.
- close: prepared=false; сообщить старые exposed positions, очистить bindings и snapshot, sync transfer ports (пустой список). Продолжать очистку даже если один шаг бросает; передать первичное/suppressed координатору. Не пересоздавать FE, логические обработчики, контроллеры, процесс/бюджет; распределитель может удалить историю недоступных портов.
- rotation: revokeMovedEnergyEndpointBindings, sync transfer, sync snapshot с collector; prepared сохраняется. BlockState уже обновлён.
- private `synchronizeExposedEnergyPorts(Set<BlockPos> additionalPositions, Consumer<BlockPos> capabilityChanges)`: вычислить новый snapshot, собрать различия и дополнительные позиции, сообщить collector, сохранить snapshot. Обход по rules, старая затем новая точка. Обычные события используют локальный сборщик и общую инвалидацию, не lifecycle-публикацию. Согласование при open/close/rotation/фактической смене режима/доступности/endpoint replacement, не при чтении, NBT или одинаковом режиме.

Физические обработчики:

- `isEnergyPortExposed = policy.allowsInsert || policy.allowsExtract`, не только extract. `getEnergyHandlerAt` проверяет ready, side, топологию, exposed; возвращает только физический endpoint, не логический handler.
- Одинаковая физическая привязка — стабильный handler. INPUT↔OUTPUT не инвалидирует и не отзывает при неизменном предоставлении. ENABLE↔DISABLED инвалидирует предоставление, но сохраняет привязку. Временная недоступность может восстановиться; перенос, replacement, закрытие отзывают навсегда.
- Endpoint проверяет ready, идентичность binding в карте, context.ownerPresent (сервер, загруженный чанк и идентичность BE), равенство актуальной WorldPortPoint и endpointPresent(portId, worldPoint); живая policy при insert/extract. Физически действительный временно отключённый handler может читать amount/capacity, операции запрещены. Старый handler после закрытия или поворота назад не оживает. Никакого force-load.

### Сохраняемые условия и границы

Сохраняются существующие инварианты логических и физических обработчиков: одна логическая карта над общим буфером; ленивый физический binding на ID, идентичность записи по ссылке, равенство WorldPortPoint по позиции и грани, живые проверки без мутаций, сканирования или принудительной загрузки. У отсутствующей ожидаемой логической записи — нарушение инварианта, не создание фиктивного порта. Регистрация capability остаётся за конкретным типом BE. Проверка принадлежности реального хэтча — обязанность специализированного владельца.

В целевой внутренней доступности вместо старого runtime-флага используется prepared; для внешней выдачи и validity — ready. isStructureReady и наличие известной точки с isEnergyPortPhysicallyAvailable остаются отдельными условиями внутренней доступности, а режим проверяет policy. По умолчанию физически доступны точки с localOffset == BlockPos.ZERO по значению. Не изменять запас или конфигурацию при изменении ориентации.

При обычных событиях фактическое изменение режима проходит в порядке dirty → transfer sync → согласование предоставления и публикация → адресный hook владельца. Снимок сохраняется до внешней публикации; INPUT↔OUTPUT не создаёт позиций инвалидации при неизменном предоставлении. События доступности/замены endpoint согласуют transfer ports и snapshot без dirty и hook изменения режима; при замене прежняя привязка удаляется и учитывается ранее представленная позиция. Операции выполняются вне FE-транзакций; ошибка обычного события не означает rollback записанного режима или уже начатой передачи. Исторический порядок этапа 9 — [generator-system.md](../../generators/generator-system.md#согласование-портов-и-внешние-эффекты).

<a id="поясняющий-сценарий-из-подробного-a3"></a>

### Поясняющий сценарий

#### 5. Как работает запрос внешнего FE-handler

Пример: сосед обращается к BACK машины, где разрешён OUTPUT.

1. Проверяется общий допуск и готовность FE-контурa.
2. Мировая позиция и сторона сопоставляются с текущей топологией.
3. Проверяется, разрешено ли сейчас предоставление порта (allowsInsert или allowsExtract).
4. Выдаётся физический EnergyEndpointHandler, а не внутренний EnergyComponent и не логический handler напрямую.
5. При каждом чтении или передаче проверяется действительность физической привязки. При передаче дополнительно проверяется живая политика; фактическое количество определяется запасом, свободным местом и бюджетом.

Выданный handler может храниться у соседнего мода. Поэтому одной проверки в provider и одной инвалидации кеша недостаточно.

| Событие | Старая физическая ссылка | Новая выдача capability | Инвалидация |
|---|---|---|---|
| OUTPUT → DISABLED | Привязка сохраняется, передача запрещена | Нет | Да, исчезновение |
| DISABLED → OUTPUT без утраты привязки | Снова пригодна | Да | Да, появление |
| INPUT ↔ OUTPUT у поддерживающей оба режима FE-машины | Сохраняется, операции меняются | Да | Нет, если предоставление не изменилось |
| Временная недоступность без утраты идентичности | Передача запрещена до восстановления | Нет | При изменении предоставления |
| Перемещение или замена endpoint | Отозвана навсегда | Новая привязка при разрешении | Затронутые предоставляемые позиции, включая явную замену |
| Закрытие runtime | Отозвана навсегда | Нет | Отзыв прежних предоставляемых позиций |

Это FE-контракт. Coal не поддерживает INPUT для FE.

Сценарий иллюстрирует согласованную цель, не расширяет API. Исторический алгоритм этапа 9 ниже сохранён для переноса и регрессии, не как альтернативный действующий целевой контракт.

## Физические привязки генератора

### Три набора данных

**Историческая реализация этапа 9 до переноса ответственности (весь раздел).** Целевой владелец и отличия — выше.

В реализации этапа 9 AbstractGeneratorBlockEntity хранит:

| Поле | Содержимое и срок жизни |
|---|---|
| private final energyPortHandlers | Map<EnergyPortId, EnergyPortHandler>, неизменяемая карта всех объявленных ID; создаётся в конструкторе, один стабильный handler на ID |
| private final energyEndpointBindings | Map<EnergyPortId, EnergyEndpointBinding>, mutable HashMap, первоначально пустая; не более одной актуальной физической привязки на ID, создаётся лениво |
| private exposedEnergyPorts | Map<EnergyPortId, WorldPortPoint>, первоначально пустой неизменяемый снимок предоставляемых точек для инвалидации, заменяемый при согласовании |

Все логические обработчики используют одну policy и один EnergyPortDispatcher над общим EnergyComponent. Карты приватны. EnergyEndpointBinding — private final нестатический вложенный класс, содержит final portId, worldPoint и handler. Конструктор валидирует обязательные зависимости (NPE), создаёт EnergyEndpointHandler с логическим delegate и validity, замыкающей конкретный экземпляр binding через isEnergyEndpointValid(this).

### Предоставление capability

Публичный final getEnergyHandlerForSide(@Nullable Direction side) делегирует getEnergyHandlerAt(getBlockPos(), side). getEnergyHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side) проверяет worldPos, runtime, ненулевую сторону, обратный геометрический поиск и policy.allowsExtract(id). При штатном отказе возвращает null. При разрешении формирует WorldPortPoint и вызывает getOrCreateEnergyEndpointHandler(id, worldPoint). Запас и бюджет не определяют предоставление capability. OUTPUT-only относится к генератору, а не общей модели FE.

Private getOrCreateEnergyEndpointHandler проверяет ненулевые ID и точку; при имеющейся записи с равной мировой точкой возвращает прежний handler. Иначе находит логический handler (его отсутствие — IllegalStateException), создаёт новую запись и кладёт её в карту, возвращает её handler. Замена записи делает старую ссылку недействительной. Создание/замена в кэше само по себе не инвалидирует мир. Регистрация capability выполняется для конкретного типа BE. У будущего хэтча необходима дополнительная проверка владельца структуры.

### Проверка актуальности и доступности

Private isEnergyEndpointValid(binding) последовательно проверяет:

1. Ненулевую запись, готовность энергетического runtime.
2. Идентичность записи в карте: energyEndpointBindings.get(binding.portId) == binding.
3. ServerLevel и наличие загруженного чанка контроллера через hasChunk(pos.getX() >> 4, pos.getZ() >> 4).
4. serverLevel.getBlockEntity(pos) == this.
5. Наличие вычисленной через resolveEnergyPort(binding.portId) мировой точки, равной исходной binding.worldPoint по значению позиции и грани.

Проверка не меняет карты, не выполняет force-load и не подменяет mode/availability. Она проверяет владельца и геометрию, не принадлежность реального удалённого хэтча. Для передачи логический handler дополнительно проверяет живую policy. Предикат isEnergyPortAvailable(id) проверяет runtime, isStructureReady(), наличие объявленной точки и isEnergyPortPhysicallyAvailable(point). По умолчанию физически доступны точки localOffset == BlockPos.ZERO по значению; вынесенные точки требуют специализированного владельца. Готовность структуры, доступность точки и режим независимы. Проверки — лёгкое чтение без мутаций, сканирования, force-load, обращения к соседним capabilities или повторного входа. Детальный API владельца — [generator-system.md](../../generators/generator-system.md#api-портов-и-точки-расширения).

### Временная недоступность и окончательный отзыв

| Событие | Последствие для существующей физической привязки |
|---|---|
| Изменение режима / временное отключение | Сохраняется, передача ограничена живой policy |
| Временная приостановка структуры | Может сохраняться при подтверждённой непрерывности endpoint; режим не сбрасывается |
| Изменение FACING | revokeMovedEnergyEndpointBindings удаляет только записи без актуальной равной WorldPortPoint |
| Замена/разрушение точки, новая сборка | Отзыв конкретной записи, даже при той же геометрии |
| Закрытие runtime, удаление/выгрузка владельца | Все физические записи отозваны; снимок предоставляемых точек очищен |

Неизменившийся TOP/BOTTOM-порт с нулевым смещением при горизонтальном повороте сохраняет handler. При перемещении и обратном повороте удалённая запись никогда не возвращается в карту. Логические handlers, настройки и буфер сохраняются при этих событиях на том же экземпляре владельца. Временная потеря валидности сама по себе не равна окончательному отзыву записи.

Владелец вызывает onEnergyPortAvailabilityChanged() после изменения доступности и onEnergyPortEndpointChanged(id) после физической замены/утраты идентичности, вне FE-транзакций. Второй метод удаляет запись известного ID и дополнительно включает предыдущую представленную позицию в инвалидацию. Изменение режима и доступности согласует распределитель и снимок, не отзывая запись автоматически. В setBlockState сначала обновляется состояние, затем при реальном повороте и открытом runtime отзываются перемещённые привязки и выполняется согласование. Закрытие runtime очищает физическую карту и снимок до super; отдельной ручной инвалидации в closeEnergyRuntime нет. Штатное удаление/выгрузку обслуживает NeoForge. Согласованный порядок действий — [generator-system.md](../../generators/generator-system.md#серверный-runtime-и-lifecycle).

## Инвалидация capabilities

**Исторический алгоритм этапа 9.** В целевом контракте применяется целевой алгоритм сбора и публикации из раздела выше и [общего lifecycle](../../core/machine-lifecycle.md); порядок и гарантии ошибок старого алгоритма не являются целевыми.

Снимок exposedEnergyPorts не является источником разрешений и отличается от карты созданных handler: даже если сосед закэшировал null и физическая обёртка ещё не создана, появление предоставляемой точки должно инвалидировать её позицию.

Реализованный алгоритм:

1. collectExposedEnergyPorts() при закрытом runtime возвращает пустую карту. Иначе перебирает известные ID из portRules.portIds(), фильтрует живой policy.allowsExtract и вычисляет WorldPortPoint. Неразрешимая геометрия разрешённого порта — IllegalStateException. Возвращает Map.copyOf.
2. collectChangedEnergyPortPositions(previous, current) требует ненулевые карты. Берёт объединение ID, сравнивает старую и новую WorldPortPoint через Objects.equals. При изменении включает прежнюю и/или новую мировую позицию, если точка присутствует. Разные стороны в одной позиции дают одну инвалидацию; неизменная точка не добавляется. Возвращает Set.copyOf.
3. synchronizeExposedEnergyPorts(additionalPositions) проверяет ненулевой набор, при закрытом runtime выходит. Формирует текущий снимок, объединяет изменившиеся позиции с дополнительными (например, прежней точкой заменённого endpoint), сохраняет новый снимок до внешних эффектов.
4. invalidateEnergyPortCapabilities(positions) проверяет аргумент, runtime и ServerLevel. Для каждой уникальной позиции проверяет hasChunk; незагруженные пропускает без принудительной загрузки. Вызывает serverLevel.invalidateCapabilities(pos). Порядок обхода множества не гарантирован.

Не инвалидировать только позиции уже созданных wrappers и не считать инвалидацию гарантией исчезновения всех удерживаемых сторонним кодом ссылок. Старая ссылка блокируется собственным validity/живой политикой. Согласование распределителя выполняет refreshAvailablePorts() отдельно, вне транзакций; dirty и визуальные события выполняются по причине события, не безусловно при каждом refresh. При исключении внешней инвалидации этот алгоритм не обещает откат снимка или обязательную обработку всех оставшихся позиций; более строгий целевой lifecycle описан выше и в [machine-lifecycle.md](../../core/machine-lifecycle.md).

## Границы проверки физических подключений

В коде присутствуют EnergyPortHandlerTest (16 тестовых методов) и EnergyEndpointHandlerTest (21 тестовый метод); сверены перечни сценариев в исходниках. Для первого покрываются live mode/availability, общий буфер, идентичность ID, делегирование, запреты и отрицательные/нулевые запросы; для второго — валидация transaction до штатных отказов, живая validity при чтении и передаче, переключение validity, исключения и отсутствие делегирования при запрете. Количество методов не является новым результатом выполнения тестов.

По ранее подтверждённой [матрице](../../test-matrix.md) G10–G25 проверяют предоставление capabilities и cached handler/null, G68–G75 — ориентацию и избирательный отзыв, G76–G88 — моделируемую готовность структуры, временную недоступность и физическую замену. G57 проверяет отсутствие загруженного соседнего чанка до и после операций в моделируемой удалённой точке, но не исключает кратковременные запросы загрузки. Эти сценарии не являются полноценной проверкой физической выгрузки, живой принадлежности хэтча или произвольного reentry. Реальные мультиблоки должны самостоятельно обеспечить непрерывность endpoint, окончательный отзыв при новой сборке даже в прежних координатах, проверку принадлежности и доставку событий ([026](../../decisions/AS-MACHINE-026.md)). Сам hook не заменяет живую проверку; идентичность энергетической привязки не равна assemblyId. Не вводить отдельный универсальный реестр, UUID на порт или счётчики поколений без подтверждённой необходимости.

## Границы и проверки

Архитектурные принципы логических портов, топологии и физических привязок — [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md). Текущая топология поддерживает только горизонтальные повороты и неизменяемые локальные точки. Свободное 3D-вращение, зеркальное отражение и пользовательское перемещение точек не утверждены. Реальные хэтчи и смешанные FIXED/CONFIGURABLE-порты не объявляются реализованными. Статус внедрения — [implementation-plan.md](../../implementation-plan.md), тесты — [test-matrix.md](../../test-matrix.md). Новый прогон тестов при переносе документации не выполнялся.
