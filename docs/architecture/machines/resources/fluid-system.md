# Жидкостная подсистема

**Статус:** общие хранилища и портовая маршрутизация реализованы; самостоятельный Fluid-runtime, динамическая многобаковая загрузка, сети, производственные операции и физические хэтчи остаются целевыми. Реализованные контракты хранения и портов ниже.

ADR: [003](../decisions/AS-MACHINE-003.md), [005](../decisions/AS-MACHINE-005.md), [013](../decisions/AS-MACHINE-013.md), [017](../decisions/AS-MACHINE-017.md), [018](../decisions/AS-MACHINE-018.md), [019](../decisions/AS-MACHINE-019.md), [020](../decisions/AS-MACHINE-020.md).

## Состояние реализации

Реализованы FluidTankId, FluidTankRole, FluidTankDefinition, MachineFluidStorage, жидкостные политики и конфигурация, FluidPortRule, FluidPortRules, FluidPortPolicyFactory, FluidPortRoute, FluidPortRouting, FluidPortRoutingValidator и FluidPortHandler. Собственные жидкостные сети, автоматическая выдача производственных результатов и интеграция рецептов/мультиблоков остаются целевыми задачами.

## Целевые правила хранилищ

- Один резервуар содержит **один тип жидкости** одновременно; самопроизвольное смешивание не допускается.
- Машина выбирает **фиксированное назначение типа жидкости** или **динамическое назначение** на основе первого допустимого поступления. Это отдельное измерение от производственной роли INPUT/OUTPUT/BIDIRECTIONAL.
- В динамической группе один тип жидкости не растекается по всем свободным бакам, если только конструкция или рецепт не требуют обратного. Выбранный рецепт защищает места для других необходимых жидкостей.
- После опустошения динамический бак может принять другой **допустимый** тип без ручного сброса, но рецепт, фильтры и конструкция продолжают действовать; фиксированный бак не меняет назначение.
- Несколько входных граней могут наполнять один бак; множество активных выходов используют Round Robin.

## Роли баков

- `INPUT` — ингредиенты производства; обычный OUTPUT не извлекает его содержимое.
- `OUTPUT` — результаты; обычная внешняя закачка запрещена.
- `BIDIRECTIONAL` — допустим только там, где это осознанно поддерживает машина.

Роль резервуара не равна конфигурации грани. Для `FLUID` на каждой грани выбирается **один** режим: `INPUT`, `OUTPUT`, `DISABLED` или взаимоисключающий `SERVICE`. Наличие разных баков не разрешает одновременные `FLUID INPUT + OUTPUT` на одной грани.

## Рецепты

Вода/другие жидкости могут потребляться вместе с предметами и газами; единая транзакция запуска. Жидкостные результаты входят в **неделимый набор** всей продукции и должны помещаться атомарно вместе с предметами и газами.

## Смена рецепта и обслуживание

Несовместимая жидкость сохраняется до ручного извлечения или специального внутреннего возврата мультиблоком без ручного доступа. При частичном возврате проверяются следующие подходящие разрешённые выходы, остаток хранится. Если предусмотрен SERVICE, внешнее устройство может выкачать нужное количество из разрешённого входного бака; это не обычный OUTPUT и не АвтоВыход. В некоторых механизмах игрок может выполнить полный принудительный сброс разрешённого хранилища, с серверной проверкой и защитой резервов/активной операции; частичного удаления через GUI нет. См. [019](../decisions/AS-MACHINE-019.md), [020](../decisions/AS-MACHINE-020.md).

## Интеграция

Ориентир NeoForge 1.21.11 — `Capabilities.Fluid.BLOCK` с `ResourceHandler<FluidResource>`; правила внешнего доступа принадлежат нашей машине, а не самой capability.

Источник: https://docs.neoforged.net/docs/1.21.11/inventories/capabilities/

## Жидкостные сети и подключения (целевая модель)

- **Одна логически связанная сеть — один тип жидкости одновременно**. Независимые сети могут переносить разные жидкости.
- Пока есть содержимое хотя бы в одном сегменте, резервирование или незавершённая передача, другой тип жидкости не допускается.
- После полного освобождения **всей** сети и завершения операций тип **автоматически сбрасывается**, без ручной привязки.
- При попытке соединения двух заполненных несовместимых сетей содержимое не смешивается и не исчезает; конкурирующие первые заполнения пустой сети выбирают один тип атомарно.
- На стыке собственной трубы с машиной есть «Подача в блок», «Забор из блока», «Оба направления» (**по умолчанию**) и необязательный фильтр. Это настройки трубы, не машины.
- Освобождение типа пустой сети не отменяет рецептурные и ресурсные ограничения баков.

## Реализованные контракты хранения и портов

Пакет common/fluid содержит 17 Java-типов storage/port. Описывается существующая реализация, не новый универсальный ресурсный API и не утверждение о полном покрытии всех целевых правил.

### Определения и хранилище

```java
public record FluidTankId(String value) {}
public enum FluidTankRole { INPUT, OUTPUT, BIDIRECTIONAL }
public record FluidTankDefinition(
    @NonNull FluidTankId id,
    @NonNull FluidTankRole role,
    int capacity,
    @NonNull Predicate<FluidResource> acceptedFluid
) {}
public final class MachineFluidStorage extends FluidStacksResourceHandler {
    public MachineFluidStorage(List<FluidTankDefinition> definitions, Runnable changeListener);
    public OptionalInt findTankIndex(@NonNull FluidTankId tankId);
    public @NonNull NonNullList<FluidStack> copyToList();
    public void deserialize(@NonNull ValueInput input);
}
```

FluidTankId и FluidPortId проверяют null (NPE), isBlank и равенство исходной строки её strip (IAE при нарушении); сохраняют точную строку без нормализации. ID уникален в пределах соответствующего механизма/набора, не является мировой координатой. FluidTankDefinition требует ненулевые id, role, acceptedFluid и положительную capacity. Предикат при создании не вызывается.

MachineFluidStorage проверяет ненулевой непустой список, копирует его через List.copyOf, отклоняет повтор ID (IAE) и null элементы (NPE); changeListener обязателен. Индексы соответствуют порядку определений; их соответствие ID и количество баков неизменны. getCapacity(index, resource) возвращает ёмкость определения; isValid(index, resource) при индексе вне диапазона возвращает false без проверки ресурса, при корректном индексе отклоняет null (NPE) и возвращает false для пустого ресурса. Только для непустого ресурса с корректным индексом вызывается живой acceptedFluid. Общая ёмкость для FluidResource.EMPTY читается через унаследованный getCapacityAsLong без вызова предиката. findTankIndex отклоняет null, возвращает индекс или OptionalInt.empty(). onContentsChanged вызывает переданный Runnable. Хранилище использует стандартные механизмы FluidStacksResourceHandler для фактических ресурсов и транзакций; не дублирует содержимое на каждый порт. Роль бака проверяется маршрутизацией, не самим isValid; общий динамический выбор нескольких баков и резервирование рецептов ещё не реализованы этим классом. Владелец не выдаёт внутреннее хранилище напрямую как универсальный внешний интерфейс.

**Снимок содержимого.** copyToList возвращает независимый NonNullList фиксированного размера в порядке определений, с копиями непустых FluidStack, сохраняющими ресурс, количество и компоненты. Изменения снимка не влияют на storage, изменения storage — на полученный снимок. Снимок отражает текущее видимое состояние, включая предварительные изменения незавершённой транзакции. Без вызова предикатов, уведомлений и открытия транзакции.

**Сохранение и восстановление.** Унаследованная сериализация записывает текущее содержимое под ключом stacks; расположение внешней секции (fluid_storage) определяет владелец. deserialize отклоняет null; декодирует во временный список через StrictCodecs.rejectPartial(codec). Отсутствие результата (в том числе частичный decode, отсутствующий ключ или неверный тип) либо количество элементов, отличное от числа определений, сохраняет текущее содержимое и вызывает предупреждение в лог. При успешном декодировании хранилище тихо заменяет содержимое копиями стаков через super.setStacks, сохраняя порядок и индексы. Фильтр допустимости и настроенная ёмкость при восстановлении не применяются: ранее сохранённая несовместимая или превышающая ёмкость жидкость остаётся для извлечения; обычные правила передачи сохранены. Метод не вызывает listener и не открывает транзакций; вызывается вне незавершённых транзакций, затрагивающих хранилище. Резервного NBT, автоматического обрезания и блокировки runtime из-за отказа восстановления нет.

### Режимы и политики

FluidPortMode: INPUT разрешает только вставку, OUTPUT и SERVICE — только извлечение, DISABLED — ни то, ни другое. Политика разделяет getMode(id), isAvailable(id), canChangeMode(id, newMode); default allowsInsert/allowsExtract сначала проверяют доступность и только затем режим.

FixedFluidPortPolicy хранит неизменяемую копию карты режимов и живой Predicate<FluidPortId>; неизвестный ID даёт DISABLED/false без вызова предиката, смена режима всегда запрещена. ConfigurableFluidPortPolicy копирует карту допустимых режимов и вложенные множества, запрещает пустой набор режимов конкретного порта, допускает пустую карту. Неизвестный ID или null/недопустимый результат modeProvider даёт эффективный DISABLED. Для известного ID доступность читается из предиката независимо от режима; canChangeMode проверяет допустимый набор, не доступность. Обязательные аргументы не null. Конструкторы не выполняют suppliers/предикаты.

FluidPortConfiguration владеет изменяемой копией начальной карты, getMode возвращает DISABLED для отсутствующего ID, snapshot — неизменяемую копию. changeMode проверяет policy.canChangeMode, при запрете или равенстве не меняет состояние; иначе записывает режим, однократно вызывает Consumer<FluidPortId> с идентификатором изменённого порта после записи, возвращает true. Исключение callback не откатывает записанное значение. restoreModes проверяет входную карту целиком через Map.copyOf, затем тихо применяет допустимые записи, сохраняя остальные. Это частичное восстановление, не сброс карты.

### Правила и фабрика политик

FluidPortRule — неизменяемое описание portId, defaultMode и allowedModes; все аргументы обязательны, множество защитно копируется, непустое и содержит режим по умолчанию. allowsMode проверяет принадлежность множеству, не физический допуск и не текущий режим.

FluidPortRules хранит общий ConfigurationType (FIXED/CONFIGURABLE) и упорядоченный неизменяемый список правил. Пустой список допустим, повтор ID запрещён. FIXED требует ровно один разрешённый режим каждого порта, CONFIGURABLE — минимум два. portIds сохраняет порядок объявления; defaultModes и allowedModes возвращают неизменяемые карты без гарантии порядка обхода, вложенные множества неизменяемы.

FluidPortPolicyFactory.create(rules, availability, onConfigurationChanged) создаёт независимый набор компонентов. FIXED — FixedFluidPortPolicy с режимами по умолчанию и Result.configuration == null; CONFIGURABLE — FluidPortConfiguration с начальными режимами и ConfigurableFluidPortPolicy с живым configuration::getMode. Все аргументы обязательны, включая callback для FIXED; при сборке предикат и callback не вызываются. Result требует ненулевую policy. Обязательность DISABLED у конфигурируемых портов относится к целевой сборке runtime, не к этим декларативным правилам и фабрике. Физическую доступность и маршруты фабрика не определяет.

### Маршрутизация

```java
public record FluidPortRoute(
    @NonNull List<FluidTankId> inputTanks,
    @NonNull List<FluidTankId> outputTanks,
    @NonNull List<FluidTankId> serviceTanks
) {}
public FluidPortRouting(
    @NonNull Map<FluidPortId, FluidPortRoute> routes,
    @NonNull List<FluidTankDefinition> tankDefinitions,
    @NonNull FluidPortRules rules
);
public @NonNull Optional<FluidPortRoute> findRoute(@NonNull FluidPortId portId);
public boolean hasRoute(@NonNull FluidPortId portId);
```

Route делает защитные List.copyOf, сохраняет порядок и допускает пустые списки. Routing копирует карту, вызывает FluidPortRoutingValidator.validate(routes, tankDefinitions, rules) и сохраняет только неизменяемый снимок маршрутов. Валидатор отклоняет повтор ID определения бака, неизвестный ID в маршруте, несовместимую роль и повтор ID внутри отдельного списка (IAE). Наборы ID правил и маршрутов должны совпадать. Для каждого разрешённого активного режима INPUT/OUTPUT/SERVICE соответствующий список непустой, для запрещённого — пустой. DISABLED собственного списка не имеет; текущий режим и физическая доступность не учитываются. Пустая карта допустима при пустых правилах и корректных определениях резервуаров. Null обязательного аргумента, ключа/значения маршрута или определения резервуара отклоняется (NPE).

| Маршрут | Допустимые роли FluidTankRole |
|---|---|
| inputTanks | INPUT, BIDIRECTIONAL |
| outputTanks | OUTPUT, BIDIRECTIONAL |
| serviceTanks | INPUT |

SERVICE не разрешает доступ к BIDIRECTIONAL через сервисный маршрут. Повторы ID внутри одного списка отклоняются валидатором, но не самим record. Один резервуар может присутствовать в разных списках при совместимых ролях: INPUT в inputTanks/serviceTanks, BIDIRECTIONAL в inputTanks/outputTanks. Отсутствующий маршрут возвращает Optional.empty()/false; создание handler без маршрута запрещено.

### FluidPortHandler

```java
public final class FluidPortHandler implements ResourceHandler<FluidResource> {
    public FluidPortHandler(
        @NonNull FluidPortId portId,
        @NonNull FluidPortPolicy policy,
        @NonNull FluidPortRouting routing,
        @NonNull MachineFluidStorage storage
    );
}
```

Конструктор проверяет четыре зависимости, наличие маршрута и соответствие всех указанных ID фактическому хранилищу. Неизвестный маршрут или бак — IAE. Формирует стабильный внешний список индексов: объединение inputTanks, outputTanks, serviceTanks в этом порядке через LinkedHashSet, первое появление каждого ID сохраняется. Один бак виден по одному внешнему индексу независимо от режима; size не меняется при смене режима. Неверный внешний индекс — IndexOutOfBoundsException.

getResource, getAmountAsLong, getCapacityAsLong и isValid делегируют соответствующему индексу хранилища без проверки режима. isValid не равно разрешению внешней вставки. insert/extract проверяют неотрицательность amount, ненулевые resource и transaction, затем индекс; нулевой запрос возвращает 0 без проверки политики. Вставка требует policy.allowsInsert и принадлежность inputTanks. Извлечение требует policy.allowsExtract и затем текущий OUTPUT с outputTanks либо SERVICE с serviceTanks. Запрет возвращает 0 без изменения запаса; разрешённая операция делегируется хранилищу в том же TransactionContext, включая частичную передачу. Handler не создаёт корневую транзакцию, не подтверждает её и не имеет собственного запаса. Проверка физической идентичности/владельца, отдельный бюджет Fluid/t и планировщик автоматизации этим классом не реализованы.

<a id="интеграция-lava-generator-mk-i"></a>

<a id="целевой-fluid-runtime-при-миграции-lava"></a>

## Целевой Fluid-runtime

Согласованное направление, не реализованный API. Существующие 17 типов и их реализованная семантика выше описывают текущий код. Целевой Fluid-runtime следует принципам Item, сохраняя собственную семантику, включая BIDIRECTIONAL, ёмкости mB и маршруты. Точные контракты новых/изменяемых классов и регрессии уточняются перед реализацией.

Четыре оставшихся типа: FluidPortPoint, FluidPortTopology, FluidEndpointHandler (common.fluid.port), FluidRuntimeParticipant (common.fluid.runtime). Итого 21 ресурсный тип; общие WorldPortPoint и MachineRuntimeContext отдельно. Не вводить generic runtime или топологию. FluidPortPoint/Topology используют общую мировую точку и те же геометрические принципы; FluidEndpointHandler — физическая обёртка ResourceHandler<FluidResource>.

```java
public final class FluidRuntimeParticipant implements MachineRuntimeParticipant {
    public FluidRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        @NonNull List<FluidTankDefinition> tankDefinitions,
        @NonNull FluidPortRules portRules,
        @NonNull FluidPortTopology portTopology,
        @NonNull Map<FluidPortId, FluidPortRoute> routes,
        @NonNull BooleanSupplier structureReady,
        @NonNull Predicate<FluidPortPoint> portPhysicallyAvailable,
        @NonNull BiPredicate<FluidPortId, WorldPortPoint> endpointPresent,
        @NonNull Consumer<FluidPortId> onConfigurationChanged
    );
    public @NonNull MachineFluidStorage getStorage();
    public @NonNull FluidPortMode getPortMode(@NonNull FluidPortId portId);
    public boolean changePortMode(@NonNull FluidPortId portId, @NonNull FluidPortMode newMode);
    public @Nullable ResourceHandler<FluidResource> getHandlerForSide(@Nullable Direction side);
    public @Nullable ResourceHandler<FluidResource> getHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side);
    public void onPortAvailabilityChanged();
    public void onPortEndpointChanged(@NonNull FluidPortId portId);
    public void savePorts(@NonNull ValueOutput output);
    public void loadPorts(@NonNull ValueInput input);
    // open, close, onFacingChanged — MachineRuntimeParticipant
}
```

Целевая форма API; подробные проверки и реализация требуют отдельного согласования. Участник владеет storage, rules/topology/routing/policy/configuration, постоянными логическими handlers, ленивыми bindings и snapshot, prepared; использует общий контекст, ресурсные предикаты, адресный callback. Без bindOperations. Владелец жидкостного контура создаёт и регистрирует участника после создания зависимостей; не дублирует инфраструктуру и не меняет иерархию.

| Адаптация | Цель |
|---|---|
| Сборка runtime | Проверить обязательность DISABLED при CONFIGURABLE; использовать реализованные правила, конфигурацию и фабрику |
| Согласование топологии | В runtime проверить соответствие ID топологии уже проверенным правилам и маршрутам; согласованность rules/routes, режимов, ролей и уникальность внутри списков реализованы |
| FluidPortHandler | Существующая логическая семантика, стабильные индексы, живые policy и транзакции |
| MachineFluidStorage | Реализованы фиксированный размер, защитные снимки и строгое тихое восстановление; внешняя NBT-секция остаётся у владельца |
| FluidEndpointHandler/Topology | Физический допуск и идентичность, отдельные от передачи |

Целевой внешний доступ — по Item: DISABLED скрывает новую выдачу, но не отзывает физически действительную удерживаемую ссылку; живая policy блокирует передачу, чтения сохраняются при физическом допуске. Перенос, замена и закрытие окончательно отзывают binding; временная недоступность может восстановиться; INPUT↔SERVICE не инвалидирует при неизменном предоставлении. Это целевое изменение существующего способа предоставления и требует регрессии. Публикация через общий MachineResourceChanges: изменение предоставления — обе категории; смена активного режима при неизменной экспозиции — только neighbor change. Точный контракт — [Machine Core](../core/machine-lifecycle.md#machineresourcechanges). Сохранять независимость FE/Fluid. Не добавлять Fluid-сети/автовыход заранее.

NBT: сохранить fluid_ports и fluid_storage.stacks; режимы привести к строгому восстановлению (defaults, повреждение/запрет → DISABLED). Контракт содержимого stacks реализован выше; участник сериализует режимы, а выбор ключа и обработка внешней секции хранилища остаются за владельцем. Точный контракт сохранения режимов, интеграции и регрессий согласуется отдельно.

<a id="жидкостное-топливо-lava-generator"></a>
