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

## Границы и проверки

Физическая топология, мировые привязки и capability пока описаны в [AS-MACHINE-024](decisions/AS-MACHINE-024.md); следующим этапом они будут вынесены в этот документ. Реальные хэтчи и смешанные FIXED/CONFIGURABLE-порты не объявляются реализованными. Статус внедрения — [implementation-plan.md](implementation-plan.md), тесты — [test-matrix.md](test-matrix.md). Новый прогон тестов при переносе документации не выполнялся.
