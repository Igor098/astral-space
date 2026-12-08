# Жидкостная подсистема

**Статус:** общие хранилища и портовая маршрутизация реализованы в Lava Generator; динамическая многобаковая загрузка, сети, производственные операции и физические хэтчи остаются целевыми задачами. Реализованные контракты ниже сверены с Java на `3aa7a090a6afbda2a69dbcb5fdf01a70a3985e5c`.

ADR: [003](../decisions/AS-MACHINE-003.md), [005](../decisions/AS-MACHINE-005.md), [013](../decisions/AS-MACHINE-013.md), [017](../decisions/AS-MACHINE-017.md), [018](../decisions/AS-MACHINE-018.md), [019](../decisions/AS-MACHINE-019.md), [020](../decisions/AS-MACHINE-020.md).

## Состояние реализации

После слияния PR #3 (`3216128`) в `main` реализованы `FluidTankId`, `FluidTankRole`, `FluidTankDefinition`, `MachineFluidStorage`, жидкостные политики и конфигурация, `FluidPortRoute`, `FluidPortRouting`, `FluidPortRoutingValidator` и `FluidPortHandler`. Lava Generator использует один входной резервуар на 8 000 mB, принимающий только лаву, и режимы INPUT/SERVICE/DISABLED через `Capabilities.Fluid.BLOCK`. Общий режим OUTPUT существует в инфраструктуре, но не разрешён для Lava. Собственные жидкостные сети, автоматическая выдача производственных результатов и интеграция рецептов/мультиблоков остаются целевыми задачами.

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

Пакет common/fluid содержит 14 Java-типов storage/port. Описывается существующая реализация, не новый универсальный ресурсный API и не утверждение о полном покрытии всех целевых правил.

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
public class MachineFluidStorage extends FluidStacksResourceHandler {
    public MachineFluidStorage(List<FluidTankDefinition> definitions, Runnable changeListener);
    public OptionalInt findTankIndex(@NonNull FluidTankId tankId);
}
```

FluidTankId и FluidPortId проверяют null (NPE), isBlank и равенство исходной строки её strip (IAE при нарушении); сохраняют точную строку без нормализации. ID уникален в пределах соответствующего механизма/набора, не является мировой координатой. FluidTankDefinition требует ненулевые id, role, acceptedFluid и положительную capacity. Предикат при создании не вызывается.

MachineFluidStorage проверяет ненулевой непустой список, копирует его через List.copyOf, отклоняет повтор ID (IAE) и null элементы (NPE); changeListener обязателен. Индексы соответствуют порядку определения. getCapacity(index, resource) возвращает ёмкость определения; isValid(index, resource) при индексе вне диапазона возвращает false, иначе вызывает acceptedFluid. findTankIndex отклоняет null, возвращает индекс или OptionalInt.empty(). onContentsChanged вызывает переданный Runnable. Хранилище использует стандартные механизмы FluidStacksResourceHandler для фактических ресурсов и транзакций; не дублирует содержимое на каждый порт. Роль бака проверяется маршрутизацией, не самим isValid; общий динамический выбор нескольких баков и резервирование рецептов ещё не реализованы этим классом. Владелец не выдаёт внутреннее хранилище напрямую как универсальный внешний интерфейс.

### Режимы и политики

FluidPortMode: INPUT разрешает только вставку, OUTPUT и SERVICE — только извлечение, DISABLED — ни то, ни другое. Политика разделяет getMode(id), isAvailable(id), canChangeMode(id, newMode); default allowsInsert/allowsExtract сначала проверяют доступность и только затем режим.

FixedFluidPortPolicy хранит неизменяемую копию карты режимов и живой Predicate<FluidPortId>; неизвестный ID даёт DISABLED/false без вызова предиката, смена режима всегда запрещена. ConfigurableFluidPortPolicy копирует карту допустимых режимов и вложенные множества, запрещает пустой набор режимов конкретного порта, допускает пустую карту. Неизвестный ID или null/недопустимый результат modeProvider даёт эффективный DISABLED. Для известного ID доступность читается из предиката независимо от режима; canChangeMode проверяет допустимый набор, не доступность. Обязательные аргументы не null. Конструкторы не выполняют suppliers/предикаты.

FluidPortConfiguration владеет изменяемой копией начальной карты, getMode возвращает DISABLED для отсутствующего ID, snapshot — неизменяемую копию. changeMode проверяет policy.canChangeMode, при запрете или равенстве не меняет состояние; иначе записывает режим, вызывает Runnable ровно один раз после записи, возвращает true. Исключение callback не откатывает записанное значение. restoreModes проверяет входную карту целиком через Map.copyOf, затем тихо применяет допустимые записи, сохраняя остальные. Это частичное восстановление, не сброс карты. Отличие от текущей FE-конфигурации: callback Fluid — Runnable, не Consumer<FluidPortId>. Отдельные FluidPortRule/Rules, фабрика политики и общая физическая топология Fluid в текущем коде отсутствуют.

### Маршрутизация

```java
public record FluidPortRoute(
    @NonNull List<FluidTankId> inputTanks,
    @NonNull List<FluidTankId> outputTanks,
    @NonNull List<FluidTankId> serviceTanks
) {}
public FluidPortRouting(
    @NonNull Map<FluidPortId, FluidPortRoute> routes,
    @NonNull List<FluidTankDefinition> tankDefinitions
);
public @NonNull Optional<FluidPortRoute> findRoute(@NonNull FluidPortId portId);
public boolean hasRoute(@NonNull FluidPortId portId);
```

Route делает защитные List.copyOf, сохраняет порядок и допускает пустые списки. Routing копирует карту, вызывает FluidPortRoutingValidator.validate и сохраняет неизменяемый снимок. Валидатор отклоняет повтор ID определения бака, неизвестный ID в маршруте и несовместимую роль (IAE).

| Маршрут | Допустимые роли FluidTankRole |
|---|---|
| inputTanks | INPUT, BIDIRECTIONAL |
| outputTanks | OUTPUT, BIDIRECTIONAL |
| serviceTanks | INPUT |

SERVICE не является разрешением читать BIDIRECTIONAL через сервисный маршрут в существующем валидаторе. Повторы ID в списке маршрута сейчас не отклоняются самим record/валидатором; одна и та же входная ёмкость может присутствовать в INPUT и SERVICE. Это наблюдение о текущем коде, не универсальное правило будущего Item API. Отсутствующий маршрут возвращает Optional.empty()/false; создание handler без маршрута запрещено.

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

### Интеграция Lava Generator Mk I

На проверенной ревизии:

- Один FluidTankDefinition с ID lava_input, INPUT, 8 000 mB; фильтр resource.equals(FluidResource.of(Fluids.LAVA)).
- BACK/LEFT/RIGHT/TOP/BOTTOM имеют отдельные FluidPortId lava_generator.<side>; FRONT отсутствует. Все пять используют один маршрут: inputTanks=[lava_input], outputTanks=[], serviceTanks=[lava_input]. Начальный RIGHT=INPUT, остальные DISABLED; допустимы только INPUT/SERVICE/DISABLED.
- Один MachineFluidStorage, один FluidPortConfiguration и ConfigurableFluidPortPolicy; предикат доступности в Lava пока portId -> true для известных портов. Кэшированные FluidPortHandler по MachineSide создаются в конструкторе. getFluidPortHandlerForWorldSide возвращает null для null стороны, иначе преобразует Direction через MachineSideDirections и возвращает handler известной стороны либо null. **DISABLED не скрывает сам Fluid-handler**, но живые проверки блокируют передачу. В отличие от новой FE-базы физический отзыв при повороте/закрытии runtime здесь не реализован. Не распространять это поведение на реализованный Item или общий lifecycle.
- changeFluidPortMode проверяет ненулевые side/mode и серверный Level, неизвестная сторона — false; делегирует конфигурации. saveFluidPorts сохраняет строковые имена в fluid_ports по логическим ID; loadFluidPorts читает известные ID, пропускает отсутствующее/неизвестное имя, restoreModes пропускает недопустимый режим. Сохраняется fluid_storage через serialize/deserialize. Это действующий старый формат восстановления, не новый строгий fail-closed контракт FE.
- Проверки Lava (37 GameTest, ранее подтверждённых разработчиком) включают Fluid INPUT/SERVICE, резервуар, топливный цикл, FE и NBT. В дереве имеются 13 классов Fluid unit-тестов. Новый прогон при переносе не выполнялся; общая матрица и происхождение результатов — [test-matrix.md](../test-matrix.md).

## Целевой Fluid-runtime при миграции Lava

Согласованное направление, не реализация и не расширение текущей миграции Coal. Существующие 14 типов и их реализованная семантика выше описывают текущий код. При миграции Lava привести Fluid ближе к Item, сохраняя собственную семантику, включая BIDIRECTIONAL, ёмкости mB, маршруты и топливные правила. Точные контракты новых/изменяемых классов и регрессии уточнить перед миграцией.

Семь дополнительных типов: FluidPortRule, FluidPortRules, FluidPortPolicyFactory, FluidPortPoint, FluidPortTopology, FluidEndpointHandler (common.fluid.port), FluidRuntimeParticipant (common.fluid.runtime). Итого 21 ресурсный тип; общие WorldPortPoint и MachineRuntimeContext отдельно. Не вводить generic runtime или топологию. FluidPortPoint/Topology используют общую мировую точку и те же геометрические принципы; FluidEndpointHandler — физическая обёртка ResourceHandler<FluidResource>.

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

Целевая форма API, подробные проверки и реализация относятся к миграции Lava. Участник владеет storage, rules/topology/routing/policy/configuration, постоянными логическими handlers, ленивыми bindings и snapshot, prepared; использует общий контекст, ресурсные предикаты, адресный callback. Без bindOperations. Lava владеет экземпляром и регистрирует после FE; не дублирует инфраструктуру и не меняет иерархию.

| Адаптация | Цель |
|---|---|
| FluidPortConfiguration | Consumer<FluidPortId> вместо Runnable, тихое restoreModes |
| FluidPortRule/Rules/PolicyFactory | Аналогичная Item сборка FIXED/CONFIGURABLE, DISABLED обязателен при сборке CONFIGURABLE |
| FluidPortRouting/Validator | Согласованность rules/routes/topology, разрешённых режимов и уникальность ID внутри списков, сохранить роли баков |
| FluidPortHandler | Существующая логическая семантика, стабильные индексы, живые policy и транзакции |
| MachineFluidStorage | Фиксированный размер при тихом восстановлении, без отдельного резервного NBT |
| FluidEndpointHandler/Topology | Физический допуск и идентичность, отдельные от передачи |

Целевой внешний доступ — по Item: DISABLED скрывает новую выдачу, но не отзывает физически действительную удерживаемую ссылку; живая policy блокирует передачу, чтения сохраняются при физическом допуске. Перенос, замена и закрытие окончательно отзывают binding; временная недоступность может восстановиться; INPUT↔SERVICE не инвалидирует при неизменном предоставлении. Это осознанное изменение текущего Lava и требует регрессии. Сохранять независимые FE/Fluid эффекты, общий collector и централизованную публикацию. Не добавлять Fluid-сети/автовыход заранее.

NBT: сохранить fluid_ports и fluid_storage.stacks; режимы привести к строгому FE/Item восстановлению (defaults, повреждение/запрет → DISABLED), фиксированное число баков, тихое применение корректного списка; несовместимые/недекодируемые данные не применять, предупреждение без резервирования. Выбор ключа хранилища остаётся за Lava; участник сериализует режимы. Точный контракт кодека и восстановления, GUI, визуализация, реальные хэтчи и регрессии — при миграции Lava.

## Жидкостное топливо Lava Generator

В текущем коде `MachineFluidStorage` принадлежит Lava Generator; в целевой архитектуре Lava владеет FluidRuntimeParticipant, который содержит хранилище. Правила расходования конкретной жидкости остаются за Lava. Общая энергетическая база не содержит ни резервуаров, ни Fluid-портов. При будущей миграции на реализованный общий `FuelCycleGenerationProcess` Lava предоставит реализацию `FuelConsumption.tryConsume(TransactionContext)`, которая в предоставленной NeoForge-транзакции извлекает **всю порцию топлива** и сообщает положительную длительность. Частичное извлечение либо ошибка должны откатываться вместе с попыткой запуска `FuelCycleComponent` при неподтверждённой корневой транзакции. Исходные Fluid-алгоритмы не переписываются ради общего процесса.

**Технический долг Lava Generator в `main`:** `EnergyPortConfiguration` и `FluidPortConfiguration` используют общий `onPortConfigurationChanged()`, который вызывает `syncAvailableEnergyPorts()`, `setChanged()`, инвалидацию capabilities, `sendBlockUpdated()` и `updateNeighborsAt()`. Поэтому изменение Fluid-конфигурации вызывает лишнее FE-согласование. При миграции разделить FE- и Fluid-реакции, сохранив нужные эффекты конкретной машины.

**Разделённые реакции:** изменение настройки жидкостного порта не означает изменение `EnergyPortConfiguration` и не запускает без необходимости `EnergyOutputController.refreshAvailablePorts()`; NeoForge-инвалидация capability по мировой позиции может затрагивать все типы на ней, поэтому **разделение FE/Fluid-колбэков означает отсутствие лишнего FE-пересчёта**, а не обещание выборочной инвалидации только Fluid; динамическая `ModelData`-визуализация и Fluid-синхронизация остаются задачами конкретной Lava BlockEntity. Во время паузы по FE-буферу/редстоуну лавовый топливный цикл сохраняет остаток, **новая порция не расходуется**. См. [generator-system.md](../generators/generator-system.md) и [energy-port-system.md](energy/energy-port-system.md).
