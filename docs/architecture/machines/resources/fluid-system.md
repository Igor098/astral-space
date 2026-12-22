# Жидкостная подсистема

**Статус:** хранилище, логические и физические порты, самостоятельный FluidRuntimeParticipant, lifecycle и NBT реализованы. Динамическая многобаковая загрузка, сети, производственные операции и физические хэтчи остаются целевыми.

ADR: [003](../decisions/AS-MACHINE-003.md), [005](../decisions/AS-MACHINE-005.md), [013](../decisions/AS-MACHINE-013.md), [017](../decisions/AS-MACHINE-017.md), [018](../decisions/AS-MACHINE-018.md), [019](../decisions/AS-MACHINE-019.md), [020](../decisions/AS-MACHINE-020.md).

## Состояние реализации

Реализованы FluidTankId, FluidTankRole, FluidTankDefinition, MachineFluidStorage, общие PortRule, PortRules, PortPolicy, FixedPortPolicy, ConfigurablePortPolicy, PortConfiguration, PortPolicyFactory, PortPoint, PortTopology, PortRuntimeValidator, ResourceEndpointHandler, PortEndpointRegistry и PortExposureTracker, FluidPortRoute, FluidPortRouting, FluidPortRoutingValidator, FluidPortHandler и FluidRuntimeParticipant. Собственные жидкостные сети, автоматическая выдача производственных результатов и интеграция рецептов/мультиблоков остаются целевыми задачами. Ниже описан действующий Fluid API; базовые контракты, декларативные правила, политики, конфигурация, фабрика, топология, runtime-валидация, внешний обработчик, реестр физических привязок и отслеживание предоставления [общих портов](../core/resource-port-system.md) используются непосредственно, общая сериализация режимов остаётся целевой; жидкостная семантика сохраняется.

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

Пакет common/fluid содержит 21 Java-тип storage/port/runtime (общие классы Machine Core отдельно). Описывается существующая реализация, не новый универсальный ресурсный API и не утверждение о полном покрытии всех целевых правил.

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

FluidPortId реализует `PortId<FluidPortMode>` и делегирует валидацию `PortIdValidator.validate`. FluidTankId остаётся самостоятельным ID резервуара. Оба ID проверяют null (NPE), isBlank и равенство исходной строки её strip (IAE при нарушении); сохраняют точную строку без нормализации. ID уникален в пределах соответствующего механизма/набора, не является мировой координатой. FluidTankDefinition требует ненулевые id, role, acceptedFluid и положительную capacity. Предикат при создании не вызывается.

MachineFluidStorage проверяет ненулевой непустой список, копирует его через List.copyOf, отклоняет повтор ID (IAE) и null элементы (NPE); changeListener обязателен. Индексы соответствуют порядку определений; их соответствие ID и количество баков неизменны. getCapacity(index, resource) возвращает ёмкость определения; isValid(index, resource) при индексе вне диапазона возвращает false без проверки ресурса, при корректном индексе отклоняет null (NPE) и возвращает false для пустого ресурса. Только для непустого ресурса с корректным индексом вызывается живой acceptedFluid. Общая ёмкость для FluidResource.EMPTY читается через унаследованный getCapacityAsLong без вызова предиката. findTankIndex отклоняет null, возвращает индекс или OptionalInt.empty(). onContentsChanged вызывает переданный Runnable. Хранилище использует стандартные механизмы FluidStacksResourceHandler для фактических ресурсов и транзакций; не дублирует содержимое на каждый порт. Роль бака проверяется маршрутизацией, не самим isValid; общий динамический выбор нескольких баков и резервирование рецептов ещё не реализованы этим классом. Владелец не выдаёт внутреннее хранилище напрямую как универсальный внешний интерфейс.

**Снимок содержимого.** copyToList возвращает независимый NonNullList фиксированного размера в порядке определений, с копиями непустых FluidStack, сохраняющими ресурс, количество и компоненты. Изменения снимка не влияют на storage, изменения storage — на полученный снимок. Снимок отражает текущее видимое состояние, включая предварительные изменения незавершённой транзакции. Без вызова предикатов, уведомлений и открытия транзакции.

**Сохранение и восстановление.** Унаследованная сериализация записывает текущее содержимое под ключом stacks; внешней секцией fluid_storage владеет FluidRuntimeParticipant; хранилище отвечает только за вложенный stacks. deserialize отклоняет null; декодирует во временный список через StrictCodecs.rejectPartial(codec). Отсутствие результата (в том числе частичный decode, отсутствующий ключ или неверный тип) либо количество элементов, отличное от числа определений, сохраняет текущее содержимое и вызывает предупреждение в лог. При успешном декодировании хранилище тихо заменяет содержимое копиями стаков через super.setStacks, сохраняя порядок и индексы. Фильтр допустимости и настроенная ёмкость при восстановлении не применяются: ранее сохранённая несовместимая или превышающая ёмкость жидкость остаётся для извлечения; обычные правила передачи сохранены. Метод не вызывает listener и не открывает транзакций; вызывается вне незавершённых транзакций, затрагивающих хранилище. Резервного NBT, автоматического обрезания и блокировки runtime из-за отказа восстановления нет.

### Режимы и политики

FluidPortMode реализует `PortMode`: INPUT разрешает только вставку, OUTPUT и SERVICE — только извлечение, DISABLED — ни то, ни другое. Политика разделяет getMode(id), isAvailable(id), canChangeMode(id, newMode); default allowsInsert/allowsExtract сначала проверяют доступность и только затем режим.

Применяются `PortPolicy<FluidPortId, FluidPortMode>`, `FixedPortPolicy<FluidPortId, FluidPortMode>` и `ConfigurablePortPolicy<FluidPortId, FluidPortMode>`. Режим отказа — `FluidPortMode.DISABLED`; [общий контракт политики](../core/resource-port-system.md#portpolicy) и [реализаций](../core/resource-port-system.md#fixedportpolicy-и-configurableportpolicy) определяет живые проверки, защитное копирование и допустимость настройки. Доступность не определяет маршрут SERVICE/OUTPUT.

`PortConfiguration<FluidPortId, FluidPortMode>` хранит изменяемые режимы при CONFIGURABLE; [общий контракт](../core/resource-port-system.md#portconfiguration) определяет снимок, адресный Consumer<FluidPortId> после записи, no-op и частичное тихое восстановление без callback.

### Правила и фабрика политик

Применяются общие `PortRule<FluidPortId, FluidPortMode>` и `PortRules<FluidPortId, FluidPortMode>` с вложенным `PortRules.ConfigurationType`. Инварианты, сигнатуры, неизменяемость и порядок — [канонический контракт правил](../core/resource-port-system.md#portrule-и-portrules).

`PortPolicyFactory.create(rules, FluidPortMode.DISABLED, availability, onConfigurationChanged)` возвращает `PortPolicyFactory.Result<FluidPortId, FluidPortMode>`. FIXED использует defaultModes, configuration == null; CONFIGURABLE создаёт связанную с политикой конфигурацию из defaultModes. [Общий контракт фабрики](../core/resource-port-system.md#portpolicyfactory). Обязательность DISABLED у конфигурируемых портов относится к сборке FluidRuntimeParticipant, не к декларативным правилам и фабрике. Физическую доступность и маршруты фабрика не определяет.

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
    @NonNull PortRules<FluidPortId, FluidPortMode> rules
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
        @NonNull PortPolicy<FluidPortId, FluidPortMode> policy,
        @NonNull FluidPortRouting routing,
        @NonNull MachineFluidStorage storage
    );
}
```

Конструктор проверяет четыре зависимости, наличие маршрута и соответствие всех указанных ID фактическому хранилищу. Неизвестный маршрут или бак — IAE. Формирует стабильный внешний список индексов: объединение inputTanks, outputTanks, serviceTanks в этом порядке через LinkedHashSet, первое появление каждого ID сохраняется. Один бак виден по одному внешнему индексу независимо от режима; size не меняется при смене режима. Неверный внешний индекс — IndexOutOfBoundsException.

getResource, getAmountAsLong, getCapacityAsLong и isValid делегируют соответствующему индексу хранилища без проверки режима. isValid не равно разрешению внешней вставки. insert/extract проверяют неотрицательность amount, ненулевые resource и transaction, затем индекс; нулевой запрос возвращает 0 без проверки политики. Вставка требует policy.allowsInsert и принадлежность inputTanks. Извлечение требует policy.allowsExtract и затем текущий OUTPUT с outputTanks либо SERVICE с serviceTanks. Запрет возвращает 0 без изменения запаса; разрешённая операция делегируется хранилищу в том же TransactionContext, включая частичную передачу. Handler не создаёт корневую транзакцию, не подтверждает её и не имеет собственного запаса. Проверка физической идентичности/владельца, отдельный бюджет Fluid/t и планировщик автоматизации этим классом не реализованы.

### Физические точки и топология

Fluid непосредственно использует `PortPoint<FluidPortId>` и `PortTopology<FluidPortId>` из `common.machine.port`. Полный контракт локальных точек, уникальности внутри контура, неизменяемости, поворотов и поиска — [общая топология](../core/resource-port-system.md#portpoint-и-porttopology). Мировой результат — общий [WorldPortPoint](../core/machine-lifecycle.md#worldportpoint) из common.machine. Геометрия не проверяет правила, маршруты, резервуары или runtime-доступность; согласование ID выполняется при сборке участника.

<a id="fluidendpointhandler"></a>

### Физический обработчик

Fluid использует непосредственно `ResourceEndpointHandler<FluidResource>` из `common.machine.port`. Участник передаёт логический FluidPortHandler, живой BooleanSupplier физической действительности и FluidResource.EMPTY. Конструктор, нейтральные результаты, последовательность проверок, индексные и унаследованные агрегатные операции определены в [общем контракте](../core/resource-port-system.md#resourceendpointhandler). Физически действительная ссылка сохраняет чтения при DISABLED; запрет передачи обеспечивает логическая policy. Необратимый отзыв конкретной привязки обеспечивает участник, а не декоратор.

<a id="интеграция-lava-generator-mk-i"></a>

<a id="целевой-fluid-runtime-при-миграции-lava"></a>

<a id="целевой-fluid-runtime"></a>

## FluidRuntimeParticipant

Самостоятельный final-класс в common.fluid.runtime, реализующий MachineRuntimeParticipant. Владелец механизма создаёт и регистрирует участника в общем координаторе, задаёт определения, правила, маршруты, геометрию, предикаты доступности и адресный callback. Участник владеет хранилищем, политикой и конфигурацией, постоянными логическими обработчиками, общим `PortEndpointRegistry<FluidPortId, ResourceHandler<FluidResource>>` для ленивых физических привязок и собственным [PortExposureTracker<FluidPortId>](../core/resource-port-system.md#portexposuretracker) со снимком предоставляемых портов. Не создаёт отдельную модель производства, собственный координатор или универсальный ресурсный runtime.

```java
public final class FluidRuntimeParticipant implements MachineRuntimeParticipant {
    public FluidRuntimeParticipant(
        @NonNull MachineRuntimeContext context,
        @NonNull List<FluidTankDefinition> tankDefinitions,
        @NonNull PortRules<FluidPortId, FluidPortMode> portRules,
        @NonNull PortTopology<FluidPortId> portTopology,
        @NonNull Map<FluidPortId, FluidPortRoute> routes,
        @NonNull BooleanSupplier structureReady,
        @NonNull Predicate<PortPoint<FluidPortId>> portPhysicallyAvailable,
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
    public void save(@NonNull ValueOutput output);
    public void load(@NonNull ValueInput input);
    public void open(@NonNull MachineResourceChanges changes);
    public void close(@NonNull MachineResourceChanges changes);
    public void onFacingChanged(@NonNull Direction previousFacing, @NonNull Direction currentFacing,
                                @NonNull MachineResourceChanges changes);
}
```


### Сборка и готовность

Все аргументы обязательны. До создания хранилища, маршрутизации и политик участник вызывает `PortRuntimeValidator.validate(portRules, portTopology, FluidPortMode.DISABLED)` по [общему контракту](../core/resource-port-system.md#portruntimevalidator). Специализированная маршрутизация отдельно проверяет соответствие ID правил и маршрутов, роли, уникальность и полноту маршрутов. Определения и маршруты защищены от внешней модификации; хранилище требует минимум один бак, пустой набор портов допускается. Логический FluidPortHandler создаётся один раз для каждого ID, в том числе отключённого порта. При сборке не вызываются контекстные suppliers, предикаты или callback.

Подготовленность = флаг runtimePrepared и серверный контекст. Готовность = подготовленность и runtimeOpen всего механизма. Доступность порта = подготовленность, structureReady, наличие локальной точки в топологии и portPhysicallyAvailable для этой точки. Доступность не зависит от режима и endpointPresent; политика вычисляет разрешение вставки/извлечения из живой доступности и режима. Предоставляемый порт — allowsInsert либо allowsExtract. Снимок предоставления не является реестром физических привязок.

### Выдача и отзыв внешнего обработчика

getHandlerForSide использует origin; getHandlerAt требует ненулевую мировую позицию, готовность runtime, ненулевую сторону, точное совпадение топологии и текущее предоставление. Если условия не выполнены, возвращается null. Для одного ID и той же мировой точки (позиция и грань) возвращается тот же `ResourceEndpointHandler<FluidResource>`. При другой точке создаётся новая привязка. Логический handler остаётся прежним.

Участник непосредственно использует [PortEndpointRegistry](../core/resource-port-system.md#portendpointregistry) с логическим поставщиком и фабрикой типизированной внешней обёртки. Удерживаемый handler через реестр проверяет готовность и идентичность зарегистрированного binding, затем через участника — ownerPresent, равенство актуальной мировой точки и endpointPresent. При физической недействительности действуют нейтральные результаты общего обработчика; временная недоступность может восстановиться без замены привязки. Отключение режима и portPhysicallyAvailable скрывают выдачу и блокируют передачу через живую policy, но не удаляют физически действительный binding: чтения и стабильные индексы сохраняются. Явная замена endpoint, перемещение или изменение внешней грани при повороте и закрытие окончательно удаляют binding; старая ссылка не оживает при возврате в прежнюю точку. Неизменившаяся мировая точка сохраняет привязку.

### Lifecycle и публикация изменений

open устанавливает prepared и согласует снимок предоставления с общим накопителем MachineResourceChanges, ещё до внешнего допуска всей машины. onFacingChanged вызывает revokeMoved реестра (включая отключённые порты) и согласует снимок. close сначала снимает prepared, вызывает exposureTracker.close(changes), в finally вызывает endpointRegistry.clear(). Tracker добавляет прежние предоставленные позиции в обе категории изменений, собирает ошибки, очищает снимок и пробрасывает первичное исключение. Публикация общего открытия/поворота/закрытия и порядок уведомлений принадлежат [Machine Core](../core/machine-lifecycle.md#machineresourcechanges).

Участник вычисляет полный актуальный снимок ID → WorldPortPoint и передаёт его tracker. Tracker сравнивает предыдущие и текущие точки, включая изменение только грани, и накапливает обе категории в порядке правил по общему контракту. Новый снимок принят до публикации. onPortAvailabilityChanged при готовом runtime пересчитывает предоставление; onPortEndpointChanged для известного ID при готовом runtime вызывает revoke реестра, в том числе для отключённого порта, и дополнительно помещает прежнюю предоставленную позицию в capability changes, даже если геометрия не изменилась. Неизвестный ID или неготовый runtime — no-op. Пустые изменения не публикуются.

changePortMode возвращает false при неготовом runtime, FIXED, запрещённом режиме, неизвестном ID или no-op. Разрешённый режим можно изменить у временно недоступного порта. После записи режима: markDirty, согласование предоставления, neighbor change текущей предоставленной точки (если есть), публикация непустого пакета, затем адресный callback владельца. Смена активного режима без изменения предоставления (в частности INPUT ↔ SERVICE) не инвалидирует capability; переключение на DISABLED или обратно меняет предоставление. Ошибки callback не откатывают записанный режим; до успешного расчёта снимок остаётся прежним, после принятия нового снимка ошибки публикации/владельца не откатывают его. Автоматического повтора нет.

Изменение содержимого хранилища вызывает только markDirty: при прямом изменении сразу, при транзакционном — на root commit, не при rollback. Listener может срабатывать отдельно для нескольких изменившихся баков; изменение количества не является изменением предоставления. Участник не создаёт корневые транзакции, бюджет Fluid/t, автоматический вывод или сети.

### Сохранение и восстановление

Участник владеет обеими внешними секциями: fluid_storage (вложенный stacks с FluidStack.OPTIONAL_CODEC) и fluid_ports (плоская карта строковых имён режимов по стабильным ID до R8). Согласованный целевой формат fluid_ports — [версионированная секция](../core/resource-port-system.md#portconfigurationserializer); fluid_storage не меняется. Владелец делегирует save(output)/load(input) целиком; аргументы обязательны. Сначала сохраняется/восстанавливается хранилище. Отсутствие секции fluid_storage оставляет содержимое без изменений; неверный тип секции вызывает предупреждение и сохраняет содержимое. Для CompoundTag действуют строгая десериализация и фиксированный размер хранилища, описанные выше.

FIXED не сохраняет fluid_ports и игнорирует эту секцию при чтении. CONFIGURABLE при каждом load начинает с карты defaults: отсутствующая секция или ключ оставляет default; присутствующая секция неправильного типа отключает все порты; известный ключ с неверным типом, неизвестным точным именем enum или недопустимым режимом получает DISABLED. Неизвестные ID игнорируются. Полная карта применяется одним тихим restoreModes без markDirty, callback или публикации. Обычная ошибка формата одной секции не мешает восстановлению другой.

Сохранение допускается при открытом runtime; восстановление предназначено для загрузки перед открытием и вне незавершённых транзакций, затрагивающих хранилище. Горячая подмена состояния не является контрактом. Подготовленность, обработчики, привязки, снимок и предикаты не сериализуются.

### Границы проверки

Компонентные тесты и серверная композиция ресурсных контуров проверены; [матрица покрытия](../test-matrix.md#фактическое-покрытие-fluid-системы). Реальные мультиблочные хэтчи, дисковый restart и конкретные производственные интеграции не подтверждены этим покрытием.

<a id="жидкостное-топливо-lava-generator"></a>
