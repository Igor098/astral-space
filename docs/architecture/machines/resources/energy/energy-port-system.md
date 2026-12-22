# Энергетические порты (FE)

**Статус:** общие FE-порты, самостоятельный runtime, физические привязки и публикация ресурсных изменений реализованы и проверены.  
**Область:** common/energy/port, common/energy/generation, common/energy/runtime.  
**Связанные решения:** [001](../../decisions/AS-MACHINE-001.md), [003](../../decisions/AS-MACHINE-003.md), [023](../../decisions/AS-MACHINE-023.md), [024](../../decisions/AS-MACHINE-024.md), [029](../../decisions/AS-MACHINE-029.md).  
**Источник:** `common/energy/port`, `common/energy/generation`, `common/energy/runtime`; [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md), [AS-MACHINE-029](../../decisions/AS-MACHINE-029.md).

## Разделение ответственности

Статическое правило определяет допустимые режимы, конфигурация хранит пользовательский выбор, политика вычисляет актуальное разрешение операции. Физическая топология независима от них. Наличие EnergyComponent или визуального порта само по себе не предоставляет capability. Общие компоненты FE-портов не ограничены генераторами; правила конкретной машины задаются её определением. Ниже описан действующий FE API; базовые контракты, декларативные правила, политики, конфигурация, фабрика, топология, runtime-валидация, реестр физических привязок и отслеживание предоставления [общих портов](../../core/resource-port-system.md) используются непосредственно без изменения ресурсной семантики; общая сериализация режимов остаётся целевой.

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

<a id="energyportrule-и-energyportrules"></a>

## Декларативные правила FE-портов

Применяются общие `PortRule<EnergyPortId, EnergyPortMode>` и `PortRules<EnergyPortId, EnergyPortMode>` с вложенным `PortRules.ConfigurationType`. Инварианты, сигнатуры, неизменяемость и порядок — [канонический контракт правил](../../core/resource-port-system.md#portrule-и-portrules).

Правила сами по себе не требуют DISABLED и не запрещают INPUT, не проверяют топологию, состояние мира или функциональную роль машины. Наличие DISABLED у конфигурируемых портов проверяется при сборке FE-контура; генераторная CONFIGURABLE-модель с двумя допустимыми FE-режимами требует OUTPUT и DISABLED.

<a id="energyportpolicy"></a>

## Политика FE-портов

Применяется общий `PortPolicy<EnergyPortId, EnergyPortMode>`. [Контракт политики](../../core/resource-port-system.md#portpolicy) определяет живую проверку доступности, эффективного режима и разрешённости изменения; default-методы проверяют доступность перед режимом. Для FE передаётся `EnergyPortMode.DISABLED` как нейтральный режим отказа. Недоступный OUTPUT не превращается в DISABLED: режим не заменяет проверку физической доступности и действительности привязки.

<a id="fixedenergyportpolicy"></a>

<a id="configurableenergyportpolicy"></a>

## Фиксированная и настраиваемая политики FE

Используются `FixedPortPolicy<EnergyPortId, EnergyPortMode>` и `ConfigurablePortPolicy<EnergyPortId, EnergyPortMode>`; сигнатуры, копирование, режим отказа, динамическое чтение и проверки — [общий контракт](../../core/resource-port-system.md#fixedportpolicy-и-configurableportpolicy). На уровне политики допустимы INPUT, OUTPUT и DISABLED; ограничения функциональной роли и обязательность DISABLED у CONFIGURABLE-портов определяются правилами и сборкой владельца.

<a id="energyportconfiguration"></a>

## Конфигурация FE-портов

`PortConfiguration<EnergyPortId, EnergyPortMode>` хранит пользовательские режимы при CONFIGURABLE; режим отказа — `EnergyPortMode.DISABLED`. Снимок, адресный callback после записи, no-op и тихое восстановление определены [общим контрактом](../../core/resource-port-system.md#portconfiguration). Выбор defaultMode или DISABLED при повреждении NBT — обязанность владельца; [формат сохранения](../../core/persistence-and-networking.md). Политика не хранится конфигурацией.

<a id="energyportpolicyfactory"></a>

## Фабрика политик FE

`PortPolicyFactory.create(rules, EnergyPortMode.DISABLED, availability, onConfigurationChanged)` возвращает `PortPolicyFactory.Result<EnergyPortId, EnergyPortMode>`. Для FIXED изменяемая конфигурация отсутствует; CONFIGURABLE получает связанный набор из политики и конфигурации, инициализированной из defaultModes. [Общий контракт фабрики](../../core/resource-port-system.md#portpolicyfactory). Фабрика не собирает FE-контроллеры, не выполняет refreshAvailablePorts или NBT-восстановление. Владелец определяет доступность и последствия смены режима.

## GeneratorEnergySpec и GeneratorConfiguration

```java
public record GeneratorEnergySpec(
    long energyCapacity, int maxOutputPerTick, int generationPerTick
) {}
public record GeneratorConfiguration(
    @NonNull GeneratorEnergySpec energy,
    @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules,
    @NonNull PortTopology<EnergyPortId> topology
) {}
```

Оба record находятся в common/energy/generation. EnergySpec требует положительные параметры и generationPerTick <= energyCapacity; нарушение — IAE. generationPerTick и maxOutputPerTick независимы; последний может превышать ёмкость. Фактическая передача ограничивается запасом, бюджетом и policy. Отдельная GeneratorProductionSpec не нужна; длительность и расход топлива не входят в статические энергетические характеристики.

Configuration отклоняет null компонентов (NPE). Сравнивает множества portRules.portIds() и topology.portIds() — требуется точное совпадение, не одинаковый порядок. Несовпадение или любой Rule, разрешающий INPUT, — IAE. Поэтому CONFIGURABLE генератора допускает OUTPUT и DISABLED, FIXED — единственный допустимый режим. Пустые согласованные правила и топология допустимы. Равенство наборов — декларативный инвариант GeneratorConfiguration и общий runtime-инвариант PortRuntimeValidator; запрет INPUT остаётся отдельным ограничением генератора. Для CONFIGURABLE каждый порт обязан разрешать DISABLED на уровне владельца FE-контура, не на уровне `PortRules<EnergyPortId, EnergyPortMode>` или фабрики. FIXED допускает любой одиночный режим, с учётом запрета INPUT для генератора. Уникальность точек валидируется топологией; record не дублирует её проверки.

Передаётся базовому генератору одним аргументом super(..., configuration). Конструирование, фактическое использование, согласование и callbacks владельца — [generator-system.md](../../generators/generator-system.md).

## Физическая топология

FE использует общие `PortPoint<EnergyPortId>` и `PortTopology<EnergyPortId>` из `common.machine.port` непосредственно. Полный API, неизменяемость, уникальность, порядок, линейный поиск и ограничения facing определены в [канонической спецификации](../../core/resource-port-system.md#portpoint-и-porttopology).

<a id="energyportpoint-и-worldportpoint"></a>

### PortPoint и WorldPortPoint

Локальная точка связана с типизированным EnergyPortId. Мировой результат — [WorldPortPoint](../../core/machine-lifecycle.md#worldportpoint) из common.machine, не содержит ID или владельца. Совпадение геометрии не доказывает актуальность привязки или принадлежность хэтча.

<a id="energyporttopology"></a>

### PortTopology

Топология конкретного FE-контура хранит только объявленные точки независимо от режима. При сборке GeneratorConfiguration проверяет совпадение ID с правилами и ограничение генераторных режимов; EnergyRuntimeParticipant использует [PortRuntimeValidator](../../core/resource-port-system.md#portruntimevalidator). Успешный геометрический поиск не разрешает передачу.

### Преобразование координат

Повороты и преобразование позиции/грани выполняются общей топологией по [каноническому контракту](../../core/resource-port-system.md#portpoint-и-porttopology). Исходная топология, правила, ID и пользовательские режимы не изменяются.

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

LEFT/RIGHT соответствуют принятой ориентации машины, не зеркальной трактовке. toWorld и fromWorld взаимно обратны для шести сторон при любом горизонтальном facing. Null аргументов — NPE, вертикальный facing — IAE. fromWorld перебирает MachineSide.values() и сопоставляет toWorld; если соответствия нет, IllegalStateException (для корректных аргументов соответствие существует). `PortTopology<EnergyPortId>` использует локальный Direction и собственные математические преобразования, не MachineSide как идентификатор.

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
        PortPolicy<EnergyPortId, EnergyPortMode> policy,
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
    @NonNull PortRules<EnergyPortId, EnergyPortMode> portRules,
    @NonNull PortTopology<EnergyPortId> portTopology,
    @NonNull BooleanSupplier structureReady,
    @NonNull Predicate<PortPoint<EnergyPortId>> portPhysicallyAvailable,
    @NonNull BiPredicate<EnergyPortId, WorldPortPoint> endpointPresent,
    @NonNull Runnable onEnergyChanged,
    @NonNull Consumer<EnergyPortId> onConfigurationChanged,
    @NonNull Runnable synchronizeTransferPorts
);

private final MachineRuntimeContext context;
private final EnergyComponent energy;
private final PortRules<EnergyPortId, EnergyPortMode> portRules;
private final PortTopology<EnergyPortId> portTopology;
private final PortPolicy<EnergyPortId, EnergyPortMode> portPolicy;
private final @Nullable PortConfiguration<EnergyPortId, EnergyPortMode> portConfiguration;
private @Nullable Map<EnergyPortId, EnergyPortHandler> portHandlers;
private final PortEndpointRegistry<EnergyPortId, EnergyHandler> endpointRegistry;
private final PortExposureTracker<EnergyPortId> exposureTracker;
private boolean runtimePrepared = false;
```

Все зависимости и callbacks обязательны, кроме явно nullable состояния; capacity и правила проверяются по существующим контрактам. Предикаты/callbacks final. Конструктор не обращается к миру, не вызывает hooks, не открывает runtime. Перед созданием EnergyComponent с callback dirty и onEnergyChanged и единственной policy/configuration вызывает `PortRuntimeValidator.validate(portRules, portTopology, EnergyPortMode.DISABLED)` по [общему контракту](../../core/resource-port-system.md#portruntimevalidator). Одноразовый bind после создания специализированных контроллеров: null-карта — объявленные несвязанные порты, пустая — нет портов (bind запрещён), непустая — связаны; повторный bind ISE. validateRuntimeDependencies проверяет bind даже без серверного контекста. Реестр создаётся в конструкторе с ленивым поставщиком логических обработчиков и фабрикой EnergyEndpointHandler; отсутствие bind или ожидаемого логического обработчика даёт ISE при создании привязки.

```java
public @NonNull EnergyComponent getEnergyComponent();
public @NonNull PortRules<EnergyPortId, EnergyPortMode> getPortRules();
public @NonNull PortTopology<EnergyPortId> getPortTopology();
public @NonNull PortPolicy<EnergyPortId, EnergyPortMode> getPortPolicy();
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

Плюс три метода MachineRuntimeParticipant. getHandlerForSide использует context.origin; resolvePort — текущие origin/facing. Не раскрывать mutable configuration, карты и снимки. Prepared использует runtimePrepared && context.serverContext; ready дополнительно context.runtimeOpen. Физический допуск требует context.ownerPresent и endpointPresent наряду с идентичностью binding и актуальной топологией. portPhysicallyAvailable/structureReady — внутренняя доступность передачи, не физическая идентичность. Обычная публикация через context.resourceChangesPublisher, lifecycle через общий MachineResourceChanges. При изменении запаса context.markDirty предшествует onEnergyChanged. При фактической смене режима после записи конфигурации порядок: context.markDirty → synchronizeTransferPorts → согласование snapshot и публикация затронутых позиций → onConfigurationChanged(portId); synchronizeTransferPorts делегирует специализированному уровню, не требует OPEN при подготовке/закрытии, не выполняет передачу. save/load охватывают energy и energy_ports тихо. До R8 используется плоская карта режимов; согласован переход к [версионированной секции](../../core/resource-port-system.md#portconfigurationserializer) без изменения FE-содержимого. [FE-база и bind](energy-system.md#конструирование-и-bind).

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
- rotation: endpointRegistry.revokeMoved(this::resolvePort), sync transfer, sync snapshot с changes; prepared сохраняется. BlockState уже обновлён.
- private `synchronizeExposedEnergyPorts(Set<BlockPos> additionalCapabilityPositions, MachineResourceChanges changes)`: вычислить новый snapshot, собрать различия в обе категории (rules, старая затем новая точка), добавить дополнительные позиции только в capability changes, сохранить snapshot. Обычная перегрузка создаёт локальный накопитель и публикует через контекст, если он непустой. Согласование при open/close/rotation/фактической смене режима/доступности/endpoint replacement, не при чтении, NBT или одинаковом режиме.

Физические обработчики:

- `isEnergyPortExposed = policy.allowsInsert || policy.allowsExtract`, не только extract. `getEnergyHandlerAt` проверяет ready, side, топологию, exposed; возвращает только физический endpoint, не логический handler.
- Одинаковая физическая привязка — стабильный handler. INPUT↔OUTPUT не инвалидирует и не отзывает при неизменном предоставлении, но добавляет neighbor change. ENABLE↔DISABLED инвалидирует предоставление, но сохраняет привязку. Временная недоступность может восстановиться; перенос, replacement, закрытие отзывают навсегда.
- Endpoint через общий реестр проверяет ready, идентичность binding, затем через участника — context.ownerPresent (сервер, загруженный чанк и идентичность BE), равенство актуальной WorldPortPoint и endpointPresent(portId, worldPoint); живая policy при insert/extract. Физически действительный временно отключённый handler может читать amount/capacity, операции запрещены. Старый handler после закрытия или поворота назад не оживает. Никакого force-load.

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
| endpointRegistry | `PortEndpointRegistry<EnergyPortId, EnergyHandler>`: ленивые привязки одного энергетического контура |
| exposureTracker | `PortExposureTracker<EnergyPortId>`: последний согласованный неизменяемый снимок и накопление изменений предоставления |

Участник непосредственно использует [PortEndpointRegistry](../../core/resource-port-system.md#portendpointregistry). EnergyEndpointHandler остаётся самостоятельным FE-декоратором и использует validity конкретной привязки. Реестр проверяет runtime-допуск и идентичность записи, участник — ownerPresent, актуальную мировую пару и endpointPresent.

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

[PortExposureTracker](../../core/resource-port-system.md#portexposuretracker) хранит снимок отдельно от реестра созданных handler; снимок не является источником права передачи. Включение порта должно инвалидировать cached null даже если физический handler ещё не создавался. Участник вычисляет текущий полный снимок, tracker сравнивает WorldPortPoint и формирует обе категории по [MachineResourceChanges](../../core/machine-lifecycle.md#machineresourcechanges). Явная замена при неизменной экспозиции — только capability change; фактическая смена активного режима при неизменной экспозиции — только neighbor change. При обычном событии новый снимок сохранён до публикации; lifecycle передаёт накопитель координатору. Инвалидация не уничтожает удерживаемые ссылки: validity и живая policy блокируют их операции. Изменения запаса, бюджета и одинаковый режим не публикуются. Правила ошибок, порядка и закрытия — [общий lifecycle](../../core/machine-lifecycle.md#поворот-и-централизованная-инвалидация).

## Границы проверки физических подключений

В коде присутствуют EnergyPortHandlerTest (16 тестовых методов) и EnergyEndpointHandlerTest (21 тестовый метод); сверены перечни сценариев в исходниках. Для первого покрываются live mode/availability, общий буфер, идентичность ID, делегирование, запреты и отрицательные/нулевые запросы; для второго — валидация transaction до штатных отказов, живая validity при чтении и передаче, переключение validity, исключения и отсутствие делегирования при запрете. Количество методов не является новым результатом выполнения тестов.

По ранее подтверждённой [матрице](../../test-matrix.md) G10–G25 проверяют предоставление capabilities и cached handler/null, G68–G75 — ориентацию и избирательный отзыв, G76–G88 — моделируемую готовность структуры, временную недоступность и физическую замену. G57 проверяет отсутствие загруженного соседнего чанка до и после операций в моделируемой удалённой точке, но не исключает кратковременные запросы загрузки. Эти сценарии не являются полноценной проверкой физической выгрузки, живой принадлежности хэтча или произвольного reentry. Реальные мультиблоки должны самостоятельно обеспечить непрерывность endpoint, окончательный отзыв при новой сборке даже в прежних координатах, проверку принадлежности и доставку событий ([026](../../decisions/AS-MACHINE-026.md)). Сам hook не заменяет живую проверку; идентичность энергетической привязки не равна assemblyId. Не вводить отдельный универсальный реестр, UUID на порт или счётчики поколений без подтверждённой необходимости.

## Границы и проверки

Архитектурные принципы логических портов, топологии и физических привязок — [AS-MACHINE-024](../../decisions/AS-MACHINE-024.md). Текущая топология поддерживает только горизонтальные повороты и неизменяемые локальные точки. Свободное 3D-вращение, зеркальное отражение и пользовательское перемещение точек не утверждены. Реальные хэтчи и смешанные FIXED/CONFIGURABLE-порты не объявляются реализованными. Статус внедрения — [implementation-plan.md](../../implementation-plan.md), тесты — [test-matrix.md](../../test-matrix.md). Фактические результаты FE Integration и MR-G — [матрица](../../test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05).
