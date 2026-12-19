# Энергетические порты (FE)

**Статус:** общие FE-порты, самостоятельный runtime, физические привязки и публикация ресурсных изменений реализованы и проверены.  
**Область:** common/energy/port, common/energy/generation, common/energy/runtime.  
**Связанные решения:** [001](../../decisions/AS-MACHINE-001.md), [003](../../decisions/AS-MACHINE-003.md), [023](../../decisions/AS-MACHINE-023.md), [024](../../decisions/AS-MACHINE-024.md), [029](../../decisions/AS-MACHINE-029.md).  
**Источник:** `common/energy/port`, `common/energy/generation`, `common/energy/runtime`; [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md), [AS-MACHINE-029](../../decisions/AS-MACHINE-029.md).

## Разделение ответственности

Статическое правило определяет допустимые режимы, конфигурация хранит пользовательский выбор, политика вычисляет актуальное разрешение операции. Физическая топология независима от них. Наличие EnergyComponent или визуального порта само по себе не предоставляет capability. Общие компоненты FE-портов не ограничены генераторами; правила конкретной машины задаются её определением. Ниже описан действующий FE API; базовые [общие контракты портов](../../core/resource-port-system.md) уже используются без изменения ресурсной семантики; остальные общие компоненты остаются целевыми.

## EnergyPortId и EnergyPortMode

```java
public record EnergyPortId(String value) implements PortId<EnergyPortMode> {}
public enum EnergyPortMode implements PortMode {
    INPUT, OUTPUT, DISABLED;
    public boolean allowsInsert();
    public boolean allowsExtract();
}
```

ID идентифицирует логический порт внутри одной машины, не мировую позицию, Direction или текущий режим. Конструктор делегирует проверку `PortIdValidator.validate`: отвергает null (NPE), isBlank() и значение, отличное от собственного strip() (IAE). Внутренние пробелы и регистр сохраняются; равенство record по точной строке. Имена вида machine.back — соглашение, а не проверяемый шаблон. Поворот и недоступность не меняют ID.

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

Configuration отклоняет null компонентов (NPE). Сравнивает множества portRules.portIds() и topology.portIds() — требуется точное совпадение, не одинаковый порядок. Несовпадение или любой Rule, разрешающий INPUT, — IAE. Поэтому CONFIGURABLE генератора допускает OUTPUT и DISABLED, FIXED — единственный допустимый режим. Пустые согласованные правила и топология допустимы. Равенство наборов — инвариант GeneratorConfiguration и общей FE-базы; не переносить его автоматически на другие ресурсные подсистемы. Для CONFIGURABLE каждый порт обязан разрешать DISABLED на уровне владельца FE-контура, не на уровне EnergyPortRules или фабрики. FIXED допускает любой одиночный режим, с учётом запрета INPUT для генератора. Уникальность точек валидируется топологией; record не дублирует её проверки.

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

[WorldPortPoint](../../core/machine-lifecycle.md#worldportpoint) — самостоятельный общий тип пакета common.machine; resolvePort и потребители FE используют его.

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
- points() и portIds() — неизменяемые списки; portIds() сохраняет порядок. Равенство топологий учитывает порядок и значения точек. Совпадение набора ID с правилами проверяют GeneratorConfiguration и EnergyRuntimeParticipant, не сама топология.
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

У одноблочной машины origin = getBlockPos(), точки имеют ZERO offset и различаются гранями. У будущего мультиблока текущий проект использует origin контроллера и ненулевые смещения; математический API не требует такого выбора origin. Общая геометрия не требует отдельного ControllerBlockEntity у обычного блока. Не добавлять ветвление isMultiblock ради поворота. getFacing() общего координатора возвращает HORIZONTAL_FACING или NORTH при отсутствии свойства; не хранит отдельный NBT ориентации. Поворот координируется AbstractMachineBlockEntity в setBlockState, физические привязки отзываются избирательно. Порядок lifecycle — [generator-system.md](../../generators/generator-system.md); актуальность физических обёрток и инвалидация описаны в следующих разделах.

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

<a id="целевой-runtime-и-физические-привязки"></a>

## Runtime и физические привязки

В реализованной архитектуре общие FE-порты находятся в самостоятельном EnergyRuntimeParticipant, которым владеет AbstractEnergyMachineBlockEntity; общий жизненный цикл, facing и публикация инвалидации принадлежат AbstractMachineBlockEntity. Конструкторы, однократный bind, поля и API владельца — [energy-system.md](energy-system.md#целевой-контракт-общей-fe-базы); общий координатор — [machine-lifecycle.md](../../core/machine-lifecycle.md).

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

Плюс три метода MachineRuntimeParticipant. getHandlerForSide использует context.origin; resolvePort — текущие origin/facing. Не раскрывать mutable configuration, карты и снимки. Prepared использует runtimePrepared && context.serverContext; ready дополнительно context.runtimeOpen. Физический допуск требует context.ownerPresent и endpointPresent наряду с идентичностью binding и актуальной топологией. portPhysicallyAvailable/structureReady — внутренняя доступность передачи, не физическая идентичность. Обычная публикация через context.resourceChangesPublisher, lifecycle через общий MachineResourceChanges. При изменении запаса context.markDirty предшествует onEnergyChanged. При фактической смене режима после записи конфигурации порядок: context.markDirty → synchronizeTransferPorts → согласование snapshot и публикация затронутых позиций → onConfigurationChanged(portId); synchronizeTransferPorts делегирует специализированному уровню, не требует OPEN при подготовке/закрытии, не выполняет передачу. save/load охватывают energy и energy_ports тихо, без изменения форматов. [FE-база и bind](energy-system.md#конструирование-и-bind).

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

- open: prepared=true, synchronizeEnergyTransferPorts(), synchronizeExposedEnergyPorts(emptySet, changes); без передачи и внешней публикации.
- close: prepared=false; добавить старые exposed positions в обе категории, очистить bindings и snapshot, sync transfer ports (пустой список). Продолжать очистку даже если один шаг бросает; передать первичное/suppressed координатору. Не пересоздавать FE, логические обработчики, контроллеры, процесс/бюджет; распределитель может удалить историю недоступных портов.
- rotation: revokeMovedEnergyEndpointBindings, sync transfer, sync snapshot с changes; prepared сохраняется. BlockState уже обновлён.
- private `synchronizeExposedEnergyPorts(Set<BlockPos> additionalCapabilityPositions, MachineResourceChanges changes)`: вычислить новый snapshot, собрать различия в обе категории (rules, старая затем новая точка), добавить дополнительные позиции только в capability changes, сохранить snapshot. Обычная перегрузка создаёт локальный накопитель и публикует через контекст, если он непустой. Согласование при open/close/rotation/фактической смене режима/доступности/endpoint replacement, не при чтении, NBT или одинаковом режиме.

Физические обработчики:

- `isEnergyPortExposed = policy.allowsInsert || policy.allowsExtract`, не только extract. `getEnergyHandlerAt` проверяет ready, side, топологию, exposed; возвращает только физический endpoint, не логический handler.
- Одинаковая физическая привязка — стабильный handler. INPUT↔OUTPUT не инвалидирует и не отзывает при неизменном предоставлении, но добавляет neighbor change. ENABLE↔DISABLED инвалидирует предоставление, но сохраняет привязку. Временная недоступность может восстановиться; перенос, replacement, закрытие отзывают навсегда.
- Endpoint проверяет ready, идентичность binding в карте, context.ownerPresent (сервер, загруженный чанк и идентичность BE), равенство актуальной WorldPortPoint и endpointPresent(portId, worldPoint); живая policy при insert/extract. Физически действительный временно отключённый handler может читать amount/capacity, операции запрещены. Старый handler после закрытия или поворота назад не оживает. Никакого force-load.

### Сохраняемые условия и границы

Сохраняются существующие инварианты логических и физических обработчиков: одна логическая карта над общим буфером; ленивый физический binding на ID, идентичность записи по ссылке, равенство WorldPortPoint по позиции и грани, живые проверки без мутаций, сканирования или принудительной загрузки. У отсутствующей ожидаемой логической записи — нарушение инварианта, не создание фиктивного порта. Регистрация capability остаётся за конкретным типом BE. Проверка принадлежности реального хэтча — обязанность специализированного владельца.

Внутренняя доступность использует prepared; внешняя выдача и validity — ready. isStructureReady и наличие известной точки с isEnergyPortPhysicallyAvailable остаются отдельными условиями внутренней доступности, а режим проверяет policy. По умолчанию физически доступны точки с localOffset == BlockPos.ZERO по значению. Не изменять запас или конфигурацию при изменении ориентации.

При обычных событиях фактическое изменение режима проходит в порядке dirty → transfer sync → согласование предоставления и публикация → адресный hook владельца. Снимок сохраняется до внешней публикации; Если изменённый порт предоставляется после согласования, добавляется его мировая позиция для уведомления соседей; INPUT↔OUTPUT не создаёт позиций инвалидации при неизменном предоставлении. События доступности/замены endpoint согласуют transfer ports и snapshot без dirty и hook изменения режима; при замене прежняя привязка удаляется и учитывается ранее представленная позиция для инвалидации. Если экспозиция не изменилась, neighbor change не добавляется. Операции выполняются вне FE-транзакций; ошибка обычного события не означает rollback записанного режима или уже начатой передачи.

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

Сценарий иллюстрирует действующий контракт, не расширяет API.

<a id="физические-привязки-генератора"></a>
<a id="три-набора-данных"></a>

### Данные и идентичность привязок

| Поле участника | Содержимое и срок жизни |
|---|---|
| portHandlers | Неизменяемая карта логических EnergyPortHandler после bind; один на известный ID, общий policy и operations |
| endpointBindings | Mutable карта: не более одной актуальной физической привязки на ID, создаваемой лениво |
| exposedPorts | Неизменяемый снимок предоставляемых точек, первоначально пустой; заменяется при согласовании |

EnergyEndpointBinding — приватный нестатический вложенный класс участника, хранит final portId, worldPoint и handler. EnergyEndpointHandler делегирует логическому обработчику и использует validity конкретного binding.

<a id="предоставление-capability"></a>
<a id="проверка-актуальности-и-доступности"></a>

getHandlerAt проверяет ненулевую worldPos до ready, затем ненулевую сторону, обратный геометрический поиск и разрешение allowsInsert или allowsExtract. При отказе возвращает null. Запас/бюджет не определяют наличие capability. При одинаковой мировой точке возвращает прежний handler; при иной — заменяет запись, окончательно лишая старую validity. Отсутствие ожидаемого логического handler — ISE. Создание/замена записи при запросе сами по себе не публикуют инвалидацию. Правила актуальности и присутствия — в разделе [prepared/ready](#подготовка-vs-внешний-допуск). Регистрация capability выполняется для конкретного типа BE.

<a id="временная-недоступность-и-окончательный-отзыв"></a>

### Жизненный цикл физической привязки

| Событие | Последствие |
|---|---|
| Изменение режима / временное отключение | Привязка сохраняется, передача ограничена живой policy |
| Временная приостановка структуры | Привязка может сохраняться при непрерывной физической идентичности |
| Изменение FACING | Отзываются только записи без равной актуальной WorldPortPoint, включая отключённые |
| Физическая замена / разрушение / новая сборка | Адресный окончательный отзыв даже при прежней геометрии |
| Закрытие runtime, удаление/выгрузка | Все физические привязки отозваны, снимок очищен |

Неизменившийся TOP/BOTTOM с ZERO offset при горизонтальном повороте сохраняет handler. Поворот назад не оживляет отозванную запись. Логические handlers, настройки и буфер сохраняются на том же экземпляре. Временная потеря validity не равна окончательному отзыву. Владелец сообщает о доступности через onEnergyPortAvailabilityChanged(), о физической замене — через onEnergyPortEndpointChanged(id); оба вызова вне незавершённых FE-транзакций.

## Инвалидация capabilities

Снимок exposedPorts отличен от карты созданных handler и не является источником права передачи. Включение порта должно инвалидировать cached null даже если физический handler ещё не создавался. Сравнение WorldPortPoint формирует обе категории по [MachineResourceChanges](../../core/machine-lifecycle.md#machineresourcechanges). Явная замена при неизменной экспозиции — только capability change; фактическая смена активного режима при неизменной экспозиции — только neighbor change. При обычном событии новый снимок сохранён до публикации; lifecycle передаёт накопитель координатору. Инвалидация не уничтожает удерживаемые ссылки: validity и живая policy блокируют их операции. Изменения запаса, бюджета и одинаковый режим не публикуются. Правила ошибок, порядка и закрытия — [общий lifecycle](../../core/machine-lifecycle.md#поворот-и-централизованная-инвалидация).

## Границы проверки физических подключений

В коде присутствуют EnergyPortHandlerTest (16 тестовых методов) и EnergyEndpointHandlerTest (21 тестовый метод); сверены перечни сценариев в исходниках. Для первого покрываются live mode/availability, общий буфер, идентичность ID, делегирование, запреты и отрицательные/нулевые запросы; для второго — валидация transaction до штатных отказов, живая validity при чтении и передаче, переключение validity, исключения и отсутствие делегирования при запрете. Количество методов не является новым результатом выполнения тестов.

По ранее подтверждённой [матрице](../../test-matrix.md) G10–G25 проверяют предоставление capabilities и cached handler/null, G68–G75 — ориентацию и избирательный отзыв, G76–G88 — моделируемую готовность структуры, временную недоступность и физическую замену. G57 проверяет отсутствие загруженного соседнего чанка до и после операций в моделируемой удалённой точке, но не исключает кратковременные запросы загрузки. Эти сценарии не являются полноценной проверкой физической выгрузки, живой принадлежности хэтча или произвольного reentry. Реальные мультиблоки должны самостоятельно обеспечить непрерывность endpoint, окончательный отзыв при новой сборке даже в прежних координатах, проверку принадлежности и доставку событий ([026](../../decisions/AS-MACHINE-026.md)). Сам hook не заменяет живую проверку; идентичность энергетической привязки не равна assemblyId. Не вводить отдельный универсальный реестр, UUID на порт или счётчики поколений без подтверждённой необходимости.

## Границы и проверки

Архитектурные принципы логических портов, топологии и физических привязок — [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md). Текущая топология поддерживает только горизонтальные повороты и неизменяемые локальные точки. Свободное 3D-вращение, зеркальное отражение и пользовательское перемещение точек не утверждены. Реальные хэтчи и смешанные FIXED/CONFIGURABLE-порты не объявляются реализованными. Статус внедрения — [implementation-plan.md](../../implementation-plan.md), тесты — [test-matrix.md](../../test-matrix.md). Фактические результаты FE Integration и MR-G — [матрица](../../test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05).
