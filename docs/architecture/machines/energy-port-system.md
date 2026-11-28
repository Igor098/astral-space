# Энергетические порты (FE)

**Статус:** логические идентификаторы, режимы, правила, политики, конфигурация, фабрика и GeneratorConfiguration реализованы.  
**Область:** common/energy/port и common/energy/generation.  
**Связанные решения:** [001](decisions/AS-MACHINE-001.md), [003](decisions/AS-MACHINE-003.md), [023](decisions/AS-MACHINE-023.md), [024](decisions/AS-MACHINE-024.md).  
**Источник:** согласованные контракты AS-MACHINE-024 и Java-исходники на `1051886e877405438425703d5e0e0685a518a653`. Здесь описана реализация этапа 9; расширение общего lifecycle A.3 интегрируется отдельно.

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
- Компонент не хранит policy как поле, не владеет NBT, topology, world, capability или dirty-маркировкой. Допускает неполную карту; фабрика создаёт полную defaultModes. Выбор defaultMode или DISABLED при повреждении NBT — обязанность владельца, не restoreModes. Точные правила — [persistence-and-networking.md](persistence-and-networking.md).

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

Configuration отклоняет null компонентов (NPE). Сравнивает множества portRules.portIds() и topology.portIds() — требуется точное совпадение, не одинаковый порядок. Несовпадение или любой Rule, разрешающий INPUT, — IAE. Поэтому CONFIGURABLE генератора допускает OUTPUT и DISABLED, FIXED — единственный допустимый режим. Пустые согласованные правила и топология допустимы. Равенство наборов — текущий контракт генератора, не универсальная обязанность всех будущих типов машин. Уникальность точек валидируется топологией; record не дублирует её проверки.

Передаётся базовому генератору одним аргументом super(..., configuration). Конструирование, фактическое использование, согласование и callbacks владельца — [generator-system.md](generator-system.md).

## Физическая топология

Источник: EnergyPortPoint.java, EnergyPortTopology.java, MachineSide.java и MachineSideDirections.java, сверено на `78228e34d322c2efa47dbebae3c764f81f9a538e`. Топология — чистое геометрическое определение, без доступа к миру и без runtime-проверок.

### EnergyPortPoint и WorldPortPoint

```java
public record EnergyPortPoint(
    @NonNull EnergyPortId portId,
    @NonNull BlockPos localOffset,
    @NonNull Direction localOutwardFace
) {}
// Вложенный record EnergyPortTopology:
public record WorldPortPoint(
    @NonNull BlockPos worldPos,
    @NonNull Direction outwardFace
) {}
```

- Обе записи отклоняют null любого компонента (NPE). BlockPos сохраняется через immutable(), поэтому последующее изменение переданного MutableBlockPos не меняет позицию, равенство или hashCode записи.
- EnergyPortPoint содержит логический ID и локальные целочисленные координаты относительно NORTH; допускаются ZERO, отрицательные координаты, ненулевой Y и все шесть внешних граней. Сам record не проверяет уникальность в топологии.
- WorldPortPoint описывает исключительно физическую пару мировых позиции и внешней грани; ID в нём нет. Сравнение record по значениям всех компонентов. Совпадение геометрии не доказывает актуальность привязки или принадлежность хэтча.

### EnergyPortTopology

```java
public record EnergyPortTopology(@NonNull List<EnergyPortPoint> points) {
    // Вложенный WorldPortPoint описан выше.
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
- points() и portIds() — неизменяемые списки; portIds() сохраняет порядок. Равенство топологий учитывает порядок и значения точек. Согласование набора ID с правилами выполняет GeneratorConfiguration, не сама топология.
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

У одноблочной машины origin = getBlockPos(), точки имеют ZERO offset и различаются гранями. У будущего мультиблока текущий проект использует origin контроллера и ненулевые смещения; математический API не требует такого выбора origin. Общая геометрия не требует отдельного ControllerBlockEntity у обычного блока. Не добавлять ветвление isMultiblock ради поворота. getFacing() генератора возвращает HORIZONTAL_FACING или NORTH при отсутствии свойства; не хранит отдельный NBT ориентации. Поворот обрабатывается владельцем в setBlockState, физические привязки отзываются избирательно. Порядок lifecycle — [generator-system.md](generator-system.md); актуальность физических обёрток и инвалидация пока подробно описаны в [024](decisions/AS-MACHINE-024.md).

### Покрытие геометрии

В исходниках существуют EnergyPortPointTest, EnergyPortTopologyTest и MachineSideDirectionsTest. Сверены перечни тестовых методов: проверки неизменяемости BlockPos, уникальности ID/физических точек, порядка объявления, отрицательных/вертикальных координат, всех 24 комбинаций facing и наружной грани, смены origin/facing, двух портов с одной гранью, прямого/обратного поиска, некорректных аргументов и взаимной обратимости локальных сторон. Это перечисление имеющихся сценариев, не новый подтверждённый результат тестового запуска. Проверки реальной структуры и физической привязки выходят за пределы чистой геометрии.

## Границы и проверки

Мировые привязки обработчиков и capability пока подробно описаны в [AS-MACHINE-024](decisions/AS-MACHINE-024.md); следующим этапом их технические контракты будут вынесены в этот документ. Текущая топология поддерживает только горизонтальные повороты и неизменяемые локальные точки. Свободное 3D-вращение, зеркальное отражение и пользовательское перемещение точек не утверждены. Реальные хэтчи и смешанные FIXED/CONFIGURABLE-порты не объявляются реализованными. Статус внедрения — [implementation-plan.md](implementation-plan.md), тесты — [test-matrix.md](test-matrix.md). Новый прогон тестов при переносе документации не выполнялся.
