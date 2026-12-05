# Энергетическая подсистема (FE)

**Статус:** общая FE-база, самостоятельный EnergyRuntimeParticipant и адаптация генераторной базы реализованы; серверная регрессия подтверждена. Consumer/Storage и миграция конкретных машин впереди.  
**Актуализировано:** 2026-12-05.  
**Связано:** [ADR-ENERGY-001/002 и TECH-DEBT-ENERGY-001](../../../energy/AstralSpace_Energy_Architecture_Decisions.md), [003](../../decisions/AS-MACHINE-003.md), [011](../../decisions/AS-MACHINE-011.md), [023](../../decisions/AS-MACHINE-023.md), [027](../../decisions/AS-MACHINE-027.md), [029](../../decisions/AS-MACHINE-029.md).

Различать существование Java-компонента, интеграцию в конкретную машину, подтверждённое исполнение тестов и целевое архитектурное решение. Целевой контракт Coal — [игровой дизайн](../../../../design/astral_space_game_design_v0_2.md) и [спецификация Coal](../../generators/coal-generator-mk1.md); общий lifecycle — [machine-lifecycle.md](../../core/machine-lifecycle.md), целевой контракт FE-базы — ниже. Сериализация — [persistence-and-networking.md](../../core/persistence-and-networking.md#целевой-контракт-сериализации-общей-машины).

## Существующее состояние

Сверено по исходникам на `56846d11b69b22bf7db7a93f76e2ecb7c7e1319f`: CoalGeneratorBlockEntity и LavaGeneratorBlockEntity наследуются непосредственно от BlockEntity, используют EnergyComponent, EnergyTransferCoordinator и EnergyPushTransferOld. Общие AbstractEnergyMachineBlockEntity и AbstractGeneratorBlockEntity, независимые Input/Output-контроллеры, диспетчер, выходная фабрика, топливная Strategy и редстоун-подсистема уже реализованы. На ревизии реализации `f1dda9f74ef677748d608e4bec534246818d39e1` общая FE-база наследует Machine Core и владеет самостоятельным EnergyRuntimeParticipant; генератор адаптирован. Конкретные Coal/Lava сохраняют прежнюю инфраструктуру. Consumer/Storage-базы и реальные мультиблоки не реализованы.

| Ответственность | Каноническое описание |
|---|---|
| Общая FE-база, внутреннее хранилище, INPUT и диспетчер | Этот документ |
| Правила портов, конфигурация, политики, топология, логические и физические handlers | [energy-port-system.md](energy-port-system.md) |
| Выходной контроллер, распределение, бюджеты, статистика передачи, фабрика, Push | [energy-output-system.md](energy-output-system.md) |
| Производственный тик, топливная Strategy, сборка и lifecycle генератора | [generator-system.md](../../generators/generator-system.md) |
| Функциональная иерархия | [machine-architecture.md](../../core/machine-architecture.md#целевая-иерархия) |
| Редстоун | [redstone-system.md](../../core/redstone-system.md) |
| Сохранение и сеть | [persistence-and-networking.md](../../core/persistence-and-networking.md) |
| Реальные хэтчи и идентичность сборки (целевая спецификация) | [multiblock-system.md](../../core/multiblock-system.md) |

## Инварианты энергетических портов

Один EnergyComponent на машину. INPUT принимает FE, OUTPUT отдаёт, DISABLED запрещает обе операции; BOTH и SERVICE отсутствуют. ID порта не равен Direction. Режим, доступность, физическая идентичность и фактический запас/бюджет независимы. Живая политика действует и для ранее выданных обработчиков. OUTPUT разрешает извлечение, но сам не инициирует Push. Активный Push и внешний Pull используют общий выходной бюджет, транзакционные откаты не подтверждают передачу. Подробности — [energy-port-system.md](energy-port-system.md), [energy-output-system.md](energy-output-system.md).

## Coal Generator Mk I — существующее поведение

| Характеристика существующего кода | Coal Mk I | Lava Mk I |
|---|---:|---:|
| Буфер FE | 10 000 | 120 000 |
| Номинальная генерация FE/t | 40 | 60 |
| Общий лимит выдачи FE/t (Push/Pull) | 80 | 120 |

Это параметры существующих конкретных генераторов. Целевой баланс после миграции согласован в [игровом дизайне](../../../../design/astral_space_game_design_v0_2.md), техническая спецификация — [coal-generator-mk1.md](../../generators/coal-generator-mk1.md). Историческая интеграция Coal: `3c1ddff` (2026-11-05); Lava и оптимизация снимков распределителя: PR #3, `3216128`.

Coal использует пять логических ID (например, coal_generator.back, coal_generator.left, coal_generator.right), BACK включён по умолчанию, LEFT/RIGHT/TOP/BOTTOM выключены, FRONT не предоставляет FE. Источником текущих режимов и изображения разъёмов остаются BlockState.OUTPUT_*. Lava использует BE-owned EnergyPortConfiguration и динамическую модель. В конкретных генераторах остаётся прежний координирующий контур. При миграции Coal руководствоваться [целевой спецификацией](../../generators/coal-generator-mk1.md) с устранением согласованного технического долга: Coal допускает частичную запись порции с расходом топливного тика; Lava проверяет место под полную порцию. Целевой FULL-TICK-OR-PAUSE устраняет это различие. Свободный зазор меньше полной порции не является потерей энергии и не требует компенсации.

Два прохода Push Coal — до генерации и после успешной генерации — разделяют один OUTPUT-бюджет с Pull. Новый базовый генератор уже реализует общий алгоритм; его контракт — [generator-system.md](../../generators/generator-system.md).

Миграция конкретного Coal (перенос конфигурации, NBT, GUI, визуальной проекции и отказ от дублирующих FE-компонентов) описана в [coal-generator-mk1.md](../../generators/coal-generator-mk1.md). Общий визуальный принцип — [visual-system.md](../../core/visual-system.md).

## Внутри многокамерной машины

Согласно [011](../../decisions/AS-MACHINE-011.md), общий FE-буфер обслуживает рабочие такты камер по Round Robin. Каждый шаг полностью оплачивается либо не выполняется; камера в WAITING_FOR_OUTPUT не расходует FE. Это будущая внутренняя интеграция, не функция EnergyDistributionManager для внешних портов. См. [recipes-and-processing.md](../../processing/recipes-and-processing.md), [automation-and-scheduling.md](../../processing/automation-and-scheduling.md).

## Реализованные контракты INPUT и диспетчера

Источник: `common/energy/EnergyInputController.java`, `EnergyPortDispatcher.java` и `port/EnergyPortOperations.java`, сверено на `8bbc42b9d5e3f1aa35967f65a4e131ddca86035b`. Наличие компонентов не означает готовность Consumer/Storage.

### EnergyInputController

```java
public EnergyInputController(
    @NonNull EnergyComponent energy,
    @NonNull List<EnergyPortId> ports,
    @NonNull EnergyPortPolicy policy,
    @NonNull EnergyTransferBudget inputBudget,
    @NonNull LongSupplier currentTickSupplier
);
public int insert(EnergyPortId portId, int amount, TransactionContext transaction);
```

- Все зависимости обязательны. Из списка создаётся неизменяемое множество ID; пустой список допустим, null ссылки/элемента — NPE, повтор ID — IAE. Порядок не влияет на приём, поскольку квотирования между входами нет. Конструктор не вызывает policy или поставщик времени, не изменяет FE/бюджет.
- insert сначала валидирует portId, transaction и неотрицательность amount. Нулевой запрос, неизвестный порт или запрет allowsInsert возвращают 0 без чтения времени и изменения состояния.
- Допустимая операция считывает игровой тик один раз, вычисляет allowed через inputBudget.getAllowedAmount(amount, tick). При allowed=0 не обращается к хранилищу. Иначе вызывает energy.insertEnergy(allowed, transaction) и учитывает в бюджете только положительное фактически принятое количество. Инвариант 0 <= inserted <= allowed <= amount; частичный приём допустим.
- Буфер и общий входной бюджет поддерживают транзакционный откат; уведомление об изменении запаса принадлежит EnergyComponent после root commit. Контроллер не открывает, не подтверждает и не закрывает переданную транзакцию. Возвращаемое количество не означает окончательного подтверждения.
- Не управляет выдачей, внутренним расходом FE, производством, статистикой, lifecycle или распределением входного бюджета. Не потокобезопасен; используется последовательно владельцем.

### EnergyPortDispatcher

```java
public EnergyPortDispatcher(
    @NonNull EnergyComponent energy,
    @Nullable EnergyInputController inputController,
    @Nullable EnergyOutputController outputController
);
public long getStoredEnergy();
public long getCapacity();
public int insert(@NonNull EnergyPortId portId, int amount, @NonNull TransactionContext transaction);
public int extract(@NonNull EnergyPortId portId, int amount, @NonNull TransactionContext transaction);
```

Реализует EnergyPortOperations. Буфер обязателен, каждое направление опционально (в том числе оба отсутствуют). Владелец передаёт контроллеры, согласованные с одним и тем же буфером; диспетчер не создаёт их и не проверяет идентичность их зависимостей. Запас/ёмкость читаются непосредственно из EnergyComponent как long без кэша. insert/extract проверяют обязательные аргументы и неотрицательность amount до проверки наличия контроллера. Если соответствующее направление отсутствует, корректный запрос возвращает 0. Иначе аргументы без изменения передаются контроллеру; extract — Pull. Диспетчер не рассчитывает квоты/бюджеты, не управляет транзакциями и не заменяет живую проверку политики. Активный Push обращается к выходному контроллеру напрямую ([energy-output-system.md](energy-output-system.md)).

В дереве исходников присутствуют EnergyInputControllerTest и EnergyPortDispatcherTest; новый прогон и отдельная проверка результатов при реорганизации не выполнялись. Конструкторы функциональных баз Consumer/Storage и их сборка INPUT остаются открытыми.

<a id="целевой-контракт-общей-fe-базы-a36"></a>

## Целевой контракт общей FE-базы

Источник: [сохранённый ADR 029, PR #8, 9cd0bcf](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-029.md) и сохранённые технические спецификации. Точные контракты приведены ниже. Общая BE координирует участников по [machine-lifecycle.md](../../core/machine-lifecycle.md), а правила prepared/ready, физические привязки и событийное согласование FE — в [energy-port-system.md](energy-port-system.md#целевой-runtime-и-физические-привязки). Существующие алгоритмы и подтверждённые результаты этапа 9 сохраняются; этот раздел описывает реализованный контракт на 2026-12-05. Пакеты: `common.energy.blockentities` и `common.energy.runtime`. Название раздела и anchor сохранены для ссылок.

<a id="a361-владение-и-перенос-ответственности"></a>

### Владение и перенос ответственности

Не переписывать алгоритмы EnergyComponent, OutputFactory, контроллеров, dispatcher, tracker, budget, distributor, Push, логического/физического handler, rules/policy/topology, FuelCycle и RedstoneController. Общая FE-база наследует AbstractMachineBlockEntity и приватно владеет самостоятельным `EnergyRuntimeParticipant`, который содержит общую FE-инфраструктуру. Это не универсальный менеджер и не участник генератора. API FE-базы сохраняется через делегирование. Регистрировать даже для машины без портов.

<a id="a362-конструирование-и-bind"></a>

### Конструирование и bind

```java
protected AbstractEnergyMachineBlockEntity(
    BlockEntityType<?> type, BlockPos pos, BlockState state, long capacity
);
protected AbstractEnergyMachineBlockEntity(
    BlockEntityType<?> type, BlockPos pos, BlockState state, long capacity,
    EnergyPortRules rules, EnergyPortTopology topology
);
protected final void bindEnergyPortOperations(@NonNull EnergyPortOperations operations);
```

Capacity-only конструктор делегирует с FIXED пустыми rules и пустой topology. Собственное поле FE-базы: private final EnergyRuntimeParticipant energyParticipant. База создаёт его с getRuntimeContext() и ссылками на hooks, регистрирует после создания. Поля и API — [целевой FE-runtime](energy-port-system.md#energyruntimeparticipant).

- Множества ID rules/topology должны совпадать. CONFIGURABLE на уровне владельца обязан разрешать DISABLED каждому порту (не менять EnergyPortRules/PolicyFactory); FIXED допускает любой одиночный режим. Это необходимо для безопасного восстановления.
- Политика создаётся один раз; bind один раз после создания зависимых контроллеров, без мира, открытия или уведомлений.
- Карта логических обработчиков неизменяема, один policy и один operations для всех. null — порты объявлены, но не связаны; пустая карта — нет портов (bind запрещён); непустая — связаны. Null operations отклоняется, повторный bind — ISE.
- `validateRuntimeDependencies` проверяет bind. Генератор вызывает super и requireGenerationProcess; конкретная машина регистрирует Item после Energy.
- GeneratorConfiguration сохраняет запрет INPUT. Общую EnergyMachineConfiguration не вводим. Согласованность допустимых режимов и реально подключённых контроллеров — обязанность специализированной сборки; EnergyPortOperations не расширяем.

<a id="a363-api-и-распределение-обязанностей"></a>

### API и распределение обязанностей

В FE-базу переносятся (с сохранением действующих публичных сигнатур и семантики):

- Public final: `getStoredEnergy`, `getEnergyCapacity`, `getEnergyPortMode`, `changeEnergyPortMode`, `getEnergyHandlerForSide`, `getEnergyHandlerAt`.
- Protected final: `getEnergyComponent`, `getEnergyPortPolicy`, `getEnergyPortRules`, `getEnergyPortTopology`, `isEnergyRuntimeReady`, `getCurrentGameTime`, `resolveEnergyPort`, `onEnergyPortAvailabilityChanged`, `onEnergyPortEndpointChanged`, `bindEnergyPortOperations`.
- Protected hooks: `onEnergyChanged()`, `isStructureReady()` (true), `isEnergyPortPhysicallyAvailable(EnergyPortPoint)` (ZERO offset), `isEnergyEndpointPresent(EnergyPortId, WorldPortPoint)` (совпадение мировой позиции с позицией владельца), `onEnergyPortConfigurationChanged(EnergyPortId)`, `synchronizeEnergyTransferPorts()` (no-op), `validateRuntimeDependencies()`.
- FE-база делегирует participant, включая bind, validateRuntimeDependencies (super сохраняется), save/load. getCurrentGameTime остаётся на BE; hooks сохраняются и передаются как callbacks. Приватная инфраструктура портов, EnergyEndpointBinding, prepared/ready, события, dirty и сериализация находятся в самостоятельном участнике. Точные сигнатуры переносимых private-методов сверять с исходником.

`protected boolean isEnergyEndpointPresent(@NonNull EnergyPortId portId, @NonNull WorldPortPoint worldPoint)` проверяет физическое присутствие endpoint независимо от его режима, готовности структуры и доступности передачи. Оба аргумента обязательны; базовая реализация сравнивает worldPoint.worldPos() с getBlockPos(). Для удалённой точки специализированный владелец проверяет присутствие и принадлежность конструкции без побочных эффектов и force-load; ownerPresent, актуальная геометрия и identity binding дополнительно проверяются участником. При физической замене вызвать onEnergyPortEndpointChanged(id).

Nullable side/handler, unknown mode DISABLED, null pos запрещён. getCurrentGameTime и внешние изменения требуют готовности. Карты и mutable configuration не раскрывать.

В Generator остаются GeneratorConfiguration, distribution, outputBudget, transferTracker, outputController, pushTransfer, generationProcess, currentProductionRate, redstoneController. Его `synchronizeEnergyTransferPorts()` вызывает `outputController.refreshAvailablePorts()` без передачи и без требования OPEN. Генератор сохраняет serverTick, bindGenerationProcess, requireGenerationProcess, производство, поиск соседей/Push и редстоун API/hooks; общую FE-часть не дублирует. isStructureReady пока переносится в FE-базу, дальнейшее обобщение структуры — отдельно.

Сигнатуры и распределение ответственности реализованы в ceff14c/84713ac и b88866c/3074d68. Обязательное уведомление об изменении запаса выполняет участник: context.markDirty(), затем onEnergyChanged(); дополнительного handleEnergyChanged в FE-базе нет. Нормативный NBT-контракт — [persistence-and-networking.md](../../core/persistence-and-networking.md#целевой-контракт-сериализации-общей-машины).

## Реализованный контракт общей FE-базы

Источник: `common/energy/blockentity/AbstractEnergyMachineBlockEntity.java`, сверено на `1a355e949e6b0cd5e113d3982e48d64df516ae4f`. **Историческое описание этапа 9 (весь раздел)**; актуальное владение и API описаны выше. Ссылка на старый путь привязана к указанной исторической ревизии.

```java
protected AbstractEnergyMachineBlockEntity(
    @NonNull BlockEntityType<?> type,
    @NonNull BlockPos pos,
    @NonNull BlockState blockState,
    long energyCapacity
);
public final long getStoredEnergy();
public final long getEnergyCapacity();
protected final @NonNull EnergyComponent getEnergyComponent();
protected void onEnergyChanged();
@Override protected void saveAdditional(@NonNull ValueOutput output);
@Override protected void loadAdditional(@NonNull ValueInput input);
```

- Владеет единственным private final EnergyComponent, изначально пустым; ёмкость строго положительна, неизменна в течение жизни экземпляра. Конструктор не обращается к миру, не вызывает callback и не создаёт capability. Наследники получают тот же компонент, не копию.
- При фактическом изменении запаса обязательный private handleEnergyChanged() сначала вызывает setChanged(), затем onEnergyChanged(). При нетранзакционной генерации уведомление синхронное после записи; при транзакционном изменении — после корневого подтверждения, если итоговый запас отличается от исходного. При откате, конструировании и тихом восстановлении уведомления нет.
- Hook по умолчанию пуст. Наследник не обязан вызывать super для dirty-маркировки, проверяет готовность собственного контекста и не изменяет FE рекурсивно из hook. getStoredEnergy() может читать предварительный запас в незавершённой транзакции. Для постоянного сохранения использовать подтверждённое состояние.
- saveAdditional/loadAdditional проверяют ненулевые аргументы и вызывают super. Сохраняется long в energy/stored_energy, не ёмкость. StrictNbtReader.readStrictLong принимает только LongTag; отсутствующие/неправильные данные дают 0, корректное значение ограничивается диапазоном 0..capacity через restoreStoredEnergy. Восстановление вне незавершённых транзакций, без callback, dirty и визуальной синхронизации. Полный NBT-контракт — [persistence-and-networking.md](../../core/persistence-and-networking.md).
- FE-база на этом этапе не управляет портами и контроллерами направлений, не реализует производственный или топливный тик. Внешняя передача через соответствующие контроллеры и политику, а не прямое изменение буфера.

## Интеграция общей FE-базы

Реализованные FE-политики, привязки, внутреннее согласование и внешний допуск — [energy-port-system.md](energy-port-system.md#целевой-runtime-и-физические-привязки); общий lifecycle — [machine-lifecycle.md](../../core/machine-lifecycle.md); специализированная сборка OUTPUT, FULL-TICK-OR-PAUSE, производственная статистика — [generator-system.md](../../generators/generator-system.md). FE/Fluid-согласование при миграции Lava остаётся раздельным, визуальная проекция принадлежит конкретной машине. Общая FE-база теперь владеет портовой инфраструктурой через участника, но не навязывает контроллеры направлений.

## FE-потребители и энергохранилища

**Статус:** утверждены роли и целевые функциональные уровни Consumer/Storage ([027](../../decisions/AS-MACHINE-027.md)); общие FE-компоненты реализованы, конкретные базы и машины — нет. Каноническая иерархия — [machine-architecture.md](../../core/machine-architecture.md#целевая-иерархия). Согласованные схемы ниже не являются Java API будущих классов.

| Тип механизма | Внешний FE-ввод | Внешний FE-вывод | Собственная генерация | Активный Push | Расход FE на работу |
|---|---|---|---|---|---|
| Coal/Lava Generator | Нет | Да | Да | Да | Не входит в общую модель генератора |
| Consumer (компрессор, дробилка, электропечь) | Да | Нет | Нет | Нет | Да |
| Energy Storage (аккумулятор) | Да | Да | Нет | Да | Нет по умолчанию |

Один буфер на машину, не на порт, хэтч, контроллер направления или рецептурную камеру. Гибридные генераторы-потребители пока не требуются. Целевая FE-база владеет общей портовой инфраструктурой, но не требует наличия внешних портов, бюджетов, Push, редстоуна, рецептов, Fluid или визуализации.

### Энергопотребитель (Consumer)

Рабочее имя AbstractConsumerBlockEntity. Типовые примеры ElectricCompressorBlockEntity, ElectricCrusherBlockEntity, ElectricFurnaceBlockEntity — иллюстрации ролей, не утверждённые имена существующих классов.

Целевая сборка:

- AbstractEnergyMachineBlockEntity: единственный EnergyComponent, общие порты, политика и физические привязки по целевому контракту FE-базы.
- Consumer-уровень: EnergyInputController, общий INPUT EnergyTransferBudget за игровой тик, EnergyPortDispatcher(energy, inputController, null) и однократная привязка операций к общей FE-базе.
- Конкретная машина/камера: внутренняя обработка, рецепты и прогресс, полный транзакционный расход FE на рабочий такт. Не выдаёт FE через внешний OUTPUT.

Входящие режимы INPUT/DISABLED; OUTPUT не должен восстанавливаться из недопустимой конфигурации, NBT или GUI-запроса. Живая политика проверяется при передаче, включая удерживаемый обработчик. Нет выходной фабрики, выходного контроллера, распределителя, tracker, исходящего бюджета или Push. Диспетчер возвращает 0 для корректного extract. Общий протокол проверки физической идентичности и lifecycle задан [контрактом общего lifecycle](../../core/machine-lifecycle.md); конкретные точки расширения Consumer и сборка INPUT проектируются при реализации. Переиспользовать [FE-порты](energy-port-system.md#целевой-runtime-и-физические-привязки).

При недостатке полной цены N FE рабочий такт не расходует часть цены и не увеличивает прогресс; пауза сохраняет запас, не требует отключения входных capabilities. Наличие FE не означает обязательное выполнение работы. Точный алгоритм рецептурной камеры и атомарная граница прогресса/расхода не утверждены.

### Реализованный внутренний расход FE

Источник: common/energy/component/EnergyComponent.java на `d478963ff6fce7e3be197f9d7f00d0764d5d8507`. Этот контракт относится к существующему компоненту, а не готовой Consumer BE.

```java
public boolean tryConsumeForWork(int amount, TransactionContext transaction);
```

Метод проверяет неотрицательность amount (IAE при отрицательном), для 0 возвращает true без мутации, для amount > storedEnergy — false без частичного списания и регистрации снимка. Иначе вызывает energyJournal.updateSnapshots(transaction), уменьшает storedEnergy на полную цену и возвращает true. Это предварительный успех внутри предоставленного контекста, а не root commit. Откат восстанавливает прежний long-запас; callback изменения энергии выполняется после root commit при отличии итогового запаса от исходного. Метод не открывает/не подтверждает транзакцию, не проверяет порт, не расходует INPUT/OUTPUT-бюджет, не создаёт статистику передачи и не изменяет прогресс рецепта. Вызывающая логика обязана передать корректный контекст; сам метод не выполняет отдельную проверку null до ветвей нулевой цены или недостаточного запаса. Для атомарной оплаты работы владелец должен согласовать изменение прогресса с транзакцией; конкретный механизм остаётся открытым.

Внешние insertEnergy/extractEnergy допускают частичное изменение, в отличие от tryConsumeForWork. storeProducedEnergy — отдельная нетранзакционная операция. Подробные правила генерации — [generator-system.md](../../generators/generator-system.md).

### Накопитель FE (Energy Storage)

Рабочее имя AbstractStorageBlockEntity. Накопитель не наследуется от генератора ради Push. Целевая композиция:

```text
AbstractEnergyMachineBlockEntity
  EnergyComponent (единственный FE-буфер)
  Общие FE-порты, policy, handlers, runtime по целевому контракту FE-базы

Функциональный Storage-уровень:
  EnergyInputController   ── INPUT budget
  EnergyOutputController  ── OUTPUT budget + distribution + tracker
  EnergyPortDispatcher    ── оба направления и чтение общего буфера
  EnergyPushTransfer      ── активная отправка через OUTPUT-контур
```

Оба контроллера используют тот же EnergyComponent и независимые экземпляры EnergyTransferBudget. Для OUTPUT переиспользуется реализованная EnergyOutputFactory.create(energy, ports, policy, maxOutputPerTick, currentTickSupplier), которая собирает пять согласованных компонентов. INPUT и диспетчер собираются отдельно. Фабрика не открывает capability, не создаёт второй буфер и не выполняет initial refresh; точный контракт — [energy-output-system.md](energy-output-system.md). Способ выделения общего обхода соседей из генератора уточняется при реализации накопителя.

Например, при inputLimit=100 FE/t и outputLimit=80 FE/t в одном тике возможны вставка до 100 FE и выдача до 80 FE при достаточном свободном месте/запасе, разрешениях и успешных транзакциях. Это иллюстративные числа, не характеристики конкретного аккумулятора. Ввод не расходует лимит выдачи и наоборот. Push/Pull используют один OUTPUT-бюджет, Push не создаёт Pull-спрос. Накопитель сам инициирует Push, не требует отдельного флага АвтоВыхода. Не вводить собственную генерацию или фиктивный топливный процесс.

Наличие INPUT/OUTPUT capability не гарантирует ненулевую передачу: заполненный буфер или исчерпанный INPUT-бюджет блокируют приём, пустой запас или исчерпанный OUTPUT-бюджет — выдачу. При свободных 30 FE запрос 40 FE может принять 30 FE, если политика и бюджет разрешают.

### Общие компоненты, сохранение и границы

EnergyPortDispatcher делегирует insert/extract подключённым контроллерам и читает long запас/ёмкость напрямую. Отсутствующее направление возвращает 0 после валидации. Политика применяется в EnergyPortHandler и соответствующем контроллере; физическая обёртка защищает идентичность подключения. Точные реализованные API INPUT/диспетчера описаны выше; логические и физические handlers — [energy-port-system.md](energy-port-system.md).

При rollback или simulate не подтверждаются запас, бюджет и статистика передачи. Состояние запаса сохраняет общая FE-база в уже реализованной секции energy/stored_energy (long), без второго счётчика в контроллерах и камерах. Настраиваемые режимы сохраняются отдельно, тихо восстанавливаются; по целевому контракту FE-базы их владельцем становится общая FE-база. Детальный [NBT-контракт](../../core/persistence-and-networking.md#целевой-контракт-сериализации-общей-машины) согласован; собственное состояние будущих Consumer/Storage остаётся открытым. Рецепты и прогресс принадлежат конкретному процессору. См. [persistence-and-networking.md](../../core/persistence-and-networking.md).

Редстоун опционален: поддерживающий механизм подключает независимый RedstoneController/RedstoneControlComponent и сам определяет ограничиваемые операции ([028](../../decisions/AS-MACHINE-028.md)). Управление выдачей аккумулятора редстоуном не согласовано.

Точные конструкторы Consumer/Storage, сборка INPUT без обращения к миру и необходимость отдельной INPUT-фабрики, параметры аккумулятора, приоритеты, баланс, порядок тика, GUI/сеть и конкретные рецепты остаются открытыми. Не реализовывать пустые классы заранее. Общие FE-компоненты и генераторная база существуют; миграция Coal/Lava, Consumer/Storage и реальные мультиблоки не завершены.

## Подтверждённые результаты и оставшиеся работы

Исторические свидетельства: 125 проходящих тестов базовой FE-модели; 66/66 локальных регрессий распределения/lifecycle после оптимизаций; успешный CI PR #3 и подтверждённые владельцем 37 GameTest Lava. Они относятся к соответствующим ревизиям, не к новому прогону. Для общей генераторной архитектуры разработчик подтвердил 80/80 JUnit, 88/88 новых GameTest и 126/126 общего игрового набора. Канонический перечень сценариев, происхождение результатов и ограничения — [test-matrix.md](../../test-matrix.md).

Остаются миграция Coal/Lava (включая конфигурацию, NBT, GUI/сеть, визуализацию, Item/Fluid, старые capability и Pull/Push), интеграция Consumer/Storage и реальных хэтчей, физическая выгрузка/загрузка и перезапуск, интеграционные проверки force-load и повторного входа. Специальные машины с активным FE-Pull, правила энергетических апгрейдов и измерения TPS/MSPT при большом числе машин не утверждены или отложены. См. [implementation-plan.md](../../implementation-plan.md), [open-questions.md](../../open-questions.md).
