# Генераторная подсистема

**Статус:** базовый генератор реализован и проверен на серверном уровне; интеграция конкретных Coal/Lava впереди. Порядок проверки NBT исправлен в da368b7, повторная регрессия после исправления подтверждена владельцем (2026-12-05).  
**Область:** AbstractGeneratorBlockEntity, производственный тик, статистика, активный Push и производственные callbacks.  
**Связанные решения:** [023](../decisions/AS-MACHINE-023.md), [024](../decisions/AS-MACHINE-024.md), [025](../decisions/AS-MACHINE-025.md), [028](../decisions/AS-MACHINE-028.md), [029](../decisions/AS-MACHINE-029.md).  
**Источник:** `common/energy/blockentities/AbstractGeneratorBlockEntity.java` на `da368b72b2b30b0e12a14cdb32e17b3d17fc4edd`, [AS-MACHINE-023](../decisions/AS-MACHINE-023.md), [AS-MACHINE-029](../decisions/AS-MACHINE-029.md).

## Ответственность

Генераторная база координирует производство и исходящий FE-контур над единственным EnergyComponent. Производственный процесс — Strategy, топливный цикл и конкретные ресурсы не принадлежат базе. Выходной контроллер, фабрика, бюджеты и транзакционные контракты — [energy-output-system.md](../resources/energy/energy-output-system.md). Общая FE-база — [energy-system.md](../resources/energy/energy-system.md). Генератор не создаёт INPUT-контур.

<a id="целевая-адаптация-генератора-a36"></a>

<a id="целевая-адаптация-генератора"></a>

## Архитектура генератора

AbstractGeneratorBlockEntity наследует AbstractEnergyMachineBlockEntity и реализует RedstoneControllable. Общий lifecycle, ориентация, FE-порты и физические привязки принадлежат родительским уровням. Генератор владеет GeneratorConfiguration, distribution, outputBudget, transferTracker, outputController, pushTransfer, generationProcess, currentProductionRate и redstoneController. Алгоритмы FE-компонентов не дублирует. [API FE-базы](../resources/energy/energy-system.md#целевой-контракт-общей-fe-базы), [Machine Core](../core/machine-lifecycle.md).

## Конструирование и привязка процесса

```java
protected AbstractGeneratorBlockEntity(
    @NonNull BlockEntityType<?> type,
    @NonNull BlockPos pos,
    @NonNull BlockState blockState,
    @NonNull GeneratorConfiguration configuration
);
protected final void bindGenerationProcess(@NonNull GenerationProcess generationProcess);
```

1. Проверяет configuration на null при передаче ёмкости, rules и topology в super. GeneratorConfiguration запрещает INPUT; FE-база создаёт и регистрирует EnergyRuntimeParticipant даже без портов.
2. Сохраняет configuration. EnergyOutputFactory.create с общим EnergyComponent, portIds, policy, maxOutputPerTick и this::getCurrentGameTime создаёт распределитель, бюджет, tracker, выходной контроллер и Push.
3. При наличии портов связывает EnergyPortDispatcher(energy, null, outputController) через bindEnergyPortOperations. INPUT отсутствует; пустой набор портов не требует bind.
4. Создаёт RedstoneController(this::isEnergyRuntimeReady, this::readRedstoneSignal, this::setChanged).

Сборка не обращается к миру, времени или живой политике, не открывает runtime, не запускает initial refresh и передачу. Конкретный наследник после создания необходимых зависимостей однократно привязывает процесс до завершения конструктора. Null процесса — NPE, повторный bind — ISE, requireGenerationProcess() при отсутствии — ISE. Привязка не запускает производство. Будущий Coal регистрирует Item после Energy; конкретные Coal/Lava ещё не мигрированы.

## Серверный runtime и lifecycle

Общие final callbacks onLoad, setRemoved, onChunkUnloaded и setBlockState выполняет [AbstractMachineBlockEntity](../core/machine-lifecycle.md). Генератор переопределяет validateRuntimeDependencies(): super, затем requireGenerationProcess(), в том числе без серверного контекста. synchronizeEnergyTransferPorts() делегирует outputController.refreshAvailablePorts() без требования OPEN, чтения времени или передачи энергии.

Внутреннее согласование использует prepared, внешний доступ, serverTick, статистика, соседи и редстоун — ready. getCurrentGameTime() унаследован от FE-базы: только реальное игровое время готового runtime, иначе ISE. Готовность структуры независима от ready. При закрытии и повороте не сбрасываются запас FE, режимы, оплаченный процесс, бюджет и статистика; исключённые порты теряют историю распределения. Повторное открытие и смена ориентации согласуются координатором, без безусловных dirty/визуальных событий. Незавершённые транзакции, произвольный повторный вход и многопоточный доступ не являются поддерживаемыми сценариями lifecycle. Соседи могут быть недоступны после onLoad; реальная структура и хэтчи требуют специализированного владельца.

## API портов и точки расширения

FE API, resolveEnergyPort, isStructureReady, isEnergyPortPhysicallyAvailable, isEnergyEndpointPresent, onEnergyPortAvailabilityChanged, onEnergyPortEndpointChanged и onEnergyPortConfigurationChanged унаследованы от [FE-базы](../resources/energy/energy-system.md#целевой-контракт-общей-fe-базы). getFacing и lifecycle принадлежат общему координатору. Генератор не раскрывает mutable конфигурацию, карту привязок, редстоун-контроллер, бюджет, распределитель или трекер.

Специализированный редстоун API:

```java
public final @NonNull RedstoneControlMode getRedstoneControlMode();
public final boolean changeRedstoneControlMode(@NonNull RedstoneControlMode mode);
public final boolean hasRedstoneSignal();
public final boolean isRedstoneBlockingOperation();
protected boolean readRedstoneSignal();
```

readRedstoneSignal по умолчанию возвращает serverLevel.hasNeighborSignal(getBlockPos()) при ServerLevel, иначе false. Режим и согласование принадлежат RedstoneController; [контракт редстоуна](../core/redstone-system.md). Настройки FE и редстоуна доступны независимо от готовности конструкции при открытом runtime; состояние структуры не трактуется как запрет редстоуна. Производственный API описан ниже.

## Согласование портов и внешние эффекты

События режима, доступности и физической замены принадлежат [EnergyRuntimeParticipant](../resources/energy/energy-port-system.md#целевой-runtime-и-физические-привязки). Генератор через synchronizeEnergyTransferPorts обновляет доступные выходы по каноническому списку и живой allowsExtract; при отсутствии выходов — пустой список. Повторный список сохраняет историю оставшихся, исключённые её теряют. Сам refresh не выполняет dirty, capability invalidation, GUI/ModelData, сканирование структуры или передачу. Порядок фактической смены режима: dirty → transfer sync → согласование snapshot/публикация → адресный hook владельца. Hook не вызывается при отказе, неизменности, конструировании или тихом восстановлении, не повторяет обязательные действия и не требует super ради них. Ошибка callback не откатывает записанный режим автоматически.

GUI, сетевой handler и BE используют один путь изменения вне FE-транзакций. Если доступность изменилась внутри транзакции, живой запрет новых операций действует немедленно; согласование вызывается владельцем в контролируемой точке после её завершения. Не вводить универсальный детектор/очередь транзакций. Судьба уже начатой передачи при смене доступности до root commit отдельно не согласована. При миграции Lava разделить FE/Fluid callbacks, не пересчитывать FE из-за изменения Fluid; модель и клиентские уведомления принадлежат конкретной машине.

## Сохранение и восстановление

saveAdditional/loadAdditional сначала проверяют аргумент и обязательный GenerationProcess, затем вызывают super для FE-состояния. Генератор сохраняет redstone_control_mode всегда, а generation_process — только для PersistentGenerationProcess; последний получает childOrEmpty при восстановлении. Методы не final; каждый наследник вызывает super и обрабатывает собственное состояние. Runtime, handlers, бюджеты и статистика не сериализуются. Полный [NBT-контракт](../core/persistence-and-networking.md#целевой-контракт-сериализации-общей-машины). Горячее восстановление работающего сервера не поддерживается.

## Производственная Strategy и топливный цикл

Источник: согласованные контракты AS-MACHINE-025 и Java-классы common/energy/generation на `c0b7595d2734c1caa27232add71c13b73490610f`. Все пять приведённых типов существуют в исходниках. Описывается общий реализованный процесс, не будущая интеграция конкретного Item/Fluid-источника.

### GenerationProcess, PersistentGenerationProcess и FuelConsumption

```java
public interface GenerationProcess {
    boolean prepareProductionTick();
    void onProductionTickCompleted();
}

public interface PersistentGenerationProcess extends GenerationProcess {
    void saveState(@NonNull ValueOutput output);
    void restoreState(@NonNull ValueInput input);
}

@FunctionalInterface
public interface FuelConsumption {
    OptionalInt tryConsume(TransactionContext transaction);
}
```

- prepareProductionTick() вызывается после проверок runtime, структуры, свободного места для полной порции FE и редстоуна. true разрешает производство, false означает штатную паузу. Не записывает FE, не выполняет Push/Pull. Для топлива разрешает продолжение уже оплаченного цикла либо пытается запустить новый.
- onProductionTickCompleted() вызывается только после точной полной записи FE, один раз за успешный рабочий тик. Топливная Strategy уменьшает остаток на один, не списывает следующую порцию. Не управляет FE-бюджетами.
- PersistentGenerationProcess — необязательное расширение для процесса с сохраняемым состоянием; stateless процесс его не реализует. При save/load базовый генератор требует привязанный процесс, проверяет этот интерфейс и только тогда делегирует в generation_process. Порядок конструирования и однократной привязки описан выше, NBT — [persistence-and-networking.md](../core/persistence-and-networking.md#утверждённый-формат-топливного-цикла).
- FuelConsumption — узкое смысловое действие вместо универсального Function. Источник определяет пригодность топлива, размер требуемой порции, длительность. Возвращает OptionalInt.of(строго положительная длительность) только при полном извлечении в предоставленном TransactionContext; OptionalInt.empty() при неуспехе, включая частичное извлечение. Ненулевой OptionalInt обязателен. Положительное значение не означает root commit.
- Источник не открывает/подтверждает собственную корневую транзакцию, не управляет FuelCycleComponent, FE-буфером или Push/Pull. Общий процесс не знает размера конкретной порции: положительный результат при неполном извлечении нарушает контракт источника, не обнаруживается автоматически. Проверки полного расходования — ответственность тестов конкретного источника.

### FuelCycleComponent

```java
public final class FuelCycleComponent {
    public FuelCycleComponent(Runnable onCycleChanged);
    public boolean isActive();
    public int getRemainingTicks();
    public int getTotalTicks();
    public void start(int durationTicks, TransactionContext transaction);
    public void completeProductionTick();
    public void serialize(@NonNull ValueOutput output);
    public void deserialize(@NonNull ValueInput input);
}
```

- Начальное состояние remainingTicks=0, totalTicks=0. Конструктор принимает только обязательный Runnable (null — NPE), сохраняет его, не вызывает callback. Не принимает Level, BlockEntity, EnergyComponent, топливное хранилище, начальную или максимальную длительность. Final-класс, расширение через композицию и Strategy.
- isActive() эквивалентен remainingTicks > 0. Все чтения не меняют состояние и не вызывают callback. Корректны пустое 0/0, активное 0 < remaining <= total и завершённое 0/total при total > 0. Не вводить верхний предел сверх положительного int (Integer.MAX_VALUE допустим).
- start(durationTicks, transaction): сначала Objects.requireNonNull(transaction), затем durationTicks > 0 (IAE иначе), затем отсутствие активного цикла (ISE иначе). Запуск поверх активного, включая предварительно запущенный в незавершённой транзакции, запрещён. После проверок cycleJournal.updateSnapshots(transaction), totalTicks=durationTicks, remainingTicks=durationTicks. Метод void; ошибка программного контракта не превращается в false.
- Private record FuelCycleSnapshot(int remainingTicks, int totalTicks) хранит целую пару. SnapshotJournal.createSnapshot() читает оба поля, revertToSnapshot() восстанавливает оба; onRootCommit(originalState) сравнивает оба с исходной парой и вызывает onCycleChanged.run() только при различии. Вложенное подтверждение не публикует старт до корневого подтверждения; root rollback восстанавливает обе величины, в том числе предыдущую длительность завершённого цикла. При rollback callback отсутствует. Чтения в открытой транзакции могут видеть предварительное состояние.
- completeProductionTick() при remainingTicks=0 выбрасывает ISE без изменения; иначе уменьшает remainingTicks ровно на один и сразу вызывает onCycleChanged.run(). totalTicks остаётся неизменным, в том числе после последнего тика для GUI. Метод не открывает транзакцию; нельзя использовать его как транзакционную операцию запуска цикла.
- Component не вызывает setChanged() самостоятельно. Обязательные последствия изменения выполняет callback владельца. При исключении callback уже изменённое состояние не откатывается этим компонентом. При конструировании, чтении, сериализации и тихом восстановлении уведомлений нет. Точный состав действий callback конкретной машины определяется при её интеграции.
- serialize/deserialize работают с готовой секцией, проверяют ненулевые аргументы; сохраняют только два int, не используют журнал при восстановлении. Детали строгого чтения, сброса всей пары и разделения ключей — [persistence-and-networking.md](../core/persistence-and-networking.md#утверждённый-формат-топливного-цикла).

### FuelCycleGenerationProcess

```java
public final class FuelCycleGenerationProcess implements PersistentGenerationProcess {
    public FuelCycleGenerationProcess(
        FuelCycleComponent fuelCycle,
        FuelConsumption fuelConsumption
    );
    public boolean prepareProductionTick();
    public void onProductionTickCompleted();
    public void saveState(@NonNull ValueOutput output);
    public void restoreState(@NonNull ValueInput input);
}
```

Конструктор сохраняет два обязательных final-компонента (null — NPE), не обращается к источнику или callback. Процесс владеет циклом в смысле координации; конкретная машина создаёт компонент с собственным callback и может читать его для GUI. Не создавать второй набор счётчиков или общий ресурсный FuelSource.

Реализованная подготовка:

1. Если fuelCycle.isActive(), вернуть true без открытия транзакции и обращения к источнику.
2. Иначе открыть одну Transaction.openRoot() в try-with-resources.
3. Вызвать fuelConsumption.tryConsume(transaction). Если OptionalInt.empty(), вернуть false; закрытие без commit откатывает транзакционное извлечение.
4. Вызвать fuelCycle.start(duration.getAsInt(), transaction). Неположительная длительность приводит к IAE, null результат источника — NPE при обращении к OptionalInt. Исключения до commit не маскируются, обе части откатываются при штатной транзакционной очистке.
5. transaction.commit(); закрыть транзакцию и вернуть true. Изменения источника и счётчиков подтверждаются вместе при корректном соблюдении транзакционного контракта источником.

Неудачная попытка старта сохраняет прежний цикл, включая 0/total. Нельзя публиковать setChanged, сетевые уведомления или инвалидацию, основанные на неподтверждённом извлечении предмета/жидкости. У самого FuelCycleComponent callback уже реализован через onRootCommit; конкретные Item/Fluid-источники должны отдельно выполнить тот же контракт (их миграция и проверки впереди). Исключение после корневого подтверждения не означает автоматического отката уже подтверждённых изменений.

onProductionTickCompleted() непосредственно вызывает fuelCycle.completeProductionTick(). Новый цикл не запускается из Completion, только из следующего prepare. saveState() и restoreState() отклоняют null, делегируют соответственно fuelCycle.serialize(output.child("fuel_cycle")) и fuelCycle.deserialize(input.childOrEmpty("fuel_cycle")). Отсутствующая секция не передаётся как null. Полная схема — [сохранение](../core/persistence-and-networking.md).

### Интеграция и границы

Конкретный генератор после super создаёт свои хранилища, FuelCycleComponent, FuelCycleGenerationProcess и однократно вызывает bindGenerationProcess(process). Источник может быть ссылкой this::tryConsumeFuel или лямбдой с готовым хранилищем. Отдельные обязательные CoalFuelSource/LavaFuelSource, фабрики и GenerationContext не нужны. Не выполнять привязку в onLoad. Проверка обязательного процесса и фактические сигнатуры bind/require — в разделе конструирования.

Оплаченный цикл при редстоун-паузе, неготовности структуры или недостатке места под FE не сокращается и не возвращается во входное хранилище. После снятия ограничения продолжается тот же цикл без повторного расхода топлива. Накопленная FE может передаваться при разрешении портов. При исключительном нарушении полной записи после успешной подготовки нет Completion; транзакция старта не гарантирует откат всего тика. Правила возврата топлива при разрушении машины не определены.

В существующих конкретных Coal/Lava сохраняются старые отдельные burnTime/burnDuration и схемы оплаты: Coal подтверждает извлечение предмета отдельно от присваивания времени цикла, Lava присваивает счётчики обычным способом при транзакционном извлечении жидкости (состояние интеграции из AS-MACHINE-025). Их замена — задача миграции, не результат реорганизации. Общие тесты процесса не доказывают корректность конкретных топливных источников.

### Проверки

В исходниках присутствуют FuelCycleComponentTest (43 тестовых метода), FuelCycleGenerationProcessTest (22 метода), StrictNbtReaderTest (25 методов). Проверки включают root/nested commit и rollback, оба счётчика, границы int, отсутствие callbacks при восстановлении, строгие теги, полный/частичный расход, отсутствие топлива, недопустимую длительность, null/исключение источника, завершение и round-trip. Ранее разработчик подтвердил 43/43 FuelCycleComponentTest; остальные числа здесь — количество существующих методов, не новый запуск. Интеграция с тестовым процессом в базовом генераторе подтверждена U10–U16, U43–U80, G26–G41, G60–G67, G76–G88 согласно [матрице](../test-matrix.md). Реальная миграция Coal/Lava требует своих регрессий.

## Серверный тик: FULL-TICK-OR-PAUSE

Проверка готовности FE использует унаследованный isEnergyRuntimeReady().

```java
protected final void serverTick();
public final int getCurrentProductionRate();
public final int getCurrentTransferRate();
public final boolean isProducingEnergy();
protected void onProductionStateUpdated(boolean producing);
```

Конкретная машина вызывает serverTick() из серверного ticker один раз за игровой тик. Порядок реализован следующим образом:

1. При закрытом runtime немедленно выйти без изменения состояния и без обращения к процессу. При готовом runtime requireGenerationProcess() проверяет обязательную привязку процесса; затем currentProductionRate сбрасывается в 0.
2. Выполнить первый pushEnergyToNeighbors() для накопленной FE. Выдача может освободить место для производства в том же тике.
3. Выполнить private tryProduceEnergy().
4. Вызвать onProductionStateUpdated(producing) один раз после штатного результата (успех или пауза).
5. Только если producing=true, проверить остаток общего OUTPUT-бюджета по текущему игровому времени; при положительном остатке выполнить второй Push.

### Попытка производства

Последовательность private tryProduceEnergy():

1. isStructureReady(): false означает штатный отказ.
2. Прочитать generationPerTick из GeneratorEnergySpec, вычислить long freeSpace = capacity - storedEnergy. При недостатке места вернуть false. Спецификация гарантирует положительную порцию, не превышающую ёмкость ([024](../decisions/AS-MACHINE-024.md)).
3. isRedstoneBlockingOperation(): true означает штатный отказ.
4. Получить обязательный GenerationProcess, вызвать prepareProductionTick(); false означает штатный отказ.
5. Вызвать EnergyComponent.storeProducedEnergy(generationPerTick).
6. Если результат не равен generationPerTick, выбросить IllegalStateException. Иначе записать фактическое количество в currentProductionRate, вызвать onProductionTickCompleted() ровно один раз и вернуть true.

Штатная пауза до подготовки не списывает новое топливо и не уменьшает активный цикл. Накопленная FE сохраняется, может передаваться при разрешении портов. При свободных 30 FE и номинальной порции 40 FE производство ждёт освобождения полного объёма; это не потерянная энергия, частичной генерации или компенсации нет. Выходной бюджет не ограничивает внутреннее производство.

Не вводить переопределяемый canProduce(int amount), Strategy заполнения FE-буфера или топливные hooks в генераторную базу. Общий storeProducedEnergy() сохраняет разрешённую частичную вставку в иных сценариях; внешняя INPUT также может быть частичной. Только общий алгоритм генерации требует полной порции.

### Исключительная неполная запись

Fail-fast: при неполной записи после подготовки нет Completion, ненулевой статистики успеха, штатного production hook и второго Push. Исключения не маскируются. Успешная запись предшествует вызову Completion: если сам Completion или последующий callback выбрасывает исключение, автоматического отката уже записанной FE/подготовки нет. Общей транзакции всего серверного тика нет. Транзакционный старт топливного цикла ([025](../decisions/AS-MACHINE-025.md)) не делает атомарной нетранзакционную запись произведённой FE.

### Структура и редстоун

Готовность структуры, серверный runtime и доступность отдельного порта — независимые условия. isStructureReady() по умолчанию true; будущий мультиблок возвращает true для подтверждённой FORMED и false для UNFORMED/SUSPENDED. Это лёгкое чтение состояния без сканирования, force-load, мутаций, callbacks и проверок топлива/FE/редстоуна/режима порта. Генератор не знает о хэтчах, assemblyId и статусах сборки.

При неготовой структуре runtime не закрывается: первый Push фильтрует доступность и обновляет снимок распределителя (включая пустой); производство не подготавливается, hook получает false, второго Push нет. FE, настройки и оплаченный цикл сохраняются. Специфические аварийные последствия будущих реакторов не определены.

RedstoneController ограничивает только производство через isRedstoneBlockingOperation(). Редстоун не закрывает Push/Pull, не определяет готовность структуры и не передаётся в EnergyComponent, FE-политику или GenerationProcess. Точный публичный контракт — [redstone-system.md](../core/redstone-system.md).

<a id="поясняющий-сценарий-из-подробного-a3"></a>

### Поясняющий сценарий

#### 4. Работа уже открытой машины

У общей базы нет собственного производственного тика. Генератор сохраняет свой serverTick и прежний согласованный алгоритм:

```text
проверка готовности FE runtime
  → первый Push накопленной FE
  → проверка готовности структуры, места и редстоуна
  → подготовка GenerationProcess при допустимом производстве
  → полная порция FE и Completion при успехе
  → штатное уведомление производственного состояния
  → второй Push при успешной генерации
```

Это обзор действующего производственного тика. Первый и второй Push делят бюджет с Pull. Если производство приостановлено, оплаченный цикл не уменьшается; это не закрывает runtime. Неполная запись после подготовки остаётся исключительным нарушением инварианта, а не обычной паузой.

Сценарий иллюстрирует неизменный алгоритм, не вводит новые методы или порядок внешних эффектов сверх согласованного контракта.

## Статистика и уведомления

- getCurrentProductionRate() возвращает фактически сохранённую полную порцию последнего обработанного серверного тика или 0 при штатной паузе/закрытом runtime. isProducingEnergy() вычисляется из положительной выработки без отдельного boolean. Между изменением структуры или редстоун-режима и следующим тиком предыдущее значение может сохраняться. Статистика не пересчитывается задним числом при смене структуры.
- getCurrentTransferRate() читает EnergyTransferTracker за предыдущий завершённый игровой тик. Только подтверждённые Push/Pull; не пробы, откаты или текущий тик. При закрытом runtime возвращает 0 без чтения времени.
- Статистика временная, не сохраняется в NBT.
- onProductionStateUpdated(boolean) — protected hook с пустой реализацией; Updated, не Changed. Вызывается после каждого штатного результата вне открытых энергетических транзакций до второго Push. Даже при неизменном producing изменение топлива может требовать нового визуального варианта. Hook сообщает результат, не принуждает к перерисовке; наследник сравнивает состояние и синхронизирует только фактическое изменение.
- onEnergyChanged(), onEnergyPortConfigurationChanged(id) и onProductionStateUpdated(producing) имеют разные причины. Не объединять их и не выполнять рекурсивную генерацию, внешнюю передачу или изменение FE из визуальных hooks. Не вводить обязательные dirty-флаги, отдельный визуальный контроллер или enum причин остановки.
- ModelData, ModelProperty, VisualPort, FRONT_STATE, визуальные enum и renderer остаются у конкретной машины. При миграции Coal ориентироваться на Lava ([visual-system.md](../core/visual-system.md)), не старые BlockState-флаги.

## Активный Push по физической топологии

Генератор координирует обход и корневые транзакции; EnergyPushTransfer выполняет передачу, EnergyOutputController применяет квоты, общий бюджет и учёт. Отдельный компонент обхода не вводится заранее; его переиспользование с накопителем рассматривается при реализации накопителя.

### Порядок и поиск получателя

- private pushEnergyToNeighbors() проверяет runtime, читает текущий игровой тик и получает локальный список через getRotatedOutputPorts(long currentTick). Фильтрация канонического порядка EnergyPortRules.portIds() по живой policy.allowsExtract(); при непустом списке Collections.rotate(ports, -Math.floorMod(currentTick, ports.size())). Канонический порядок распределителя не изменяется. Разные логические порты с одинаковым Direction сохраняются.
- private getNeighborEnergyHandler(EnergyPortId) проверяет ненулевой ID, runtime, живую политику, ServerLevel и разрешение точки через топологию. Соседняя позиция = worldPos.relative(outwardFace), сторона запроса = outwardFace.getOpposite(). Если чанк отсутствует, вернуть null без force-load. Запрос Capabilities.Energy.BLOCK выполняется заново, без кеширования получателей. Ориентация — getFacing(), NORTH при отсутствии HORIZONTAL_FACING ([024](../decisions/AS-MACHINE-024.md)).

### Discovery

Для каждого доступного порта найти соседний handler и вызвать private probeEnergyAcceptance(target): открыть отдельную корневую транзакцию, пробно вызвать target.insert(maxOutputPerTick, transaction), закрыть без commit. Это наблюдение потенциального приёма, не расход источника или бюджета; корректный получатель откатывает пробу. Discovery выполняется и при пустом буфере. В карту включаются только положительные результаты. После закрытия всех проб передаётся полный снимок, включая пустой, в distribution.updatePushAvailability(map, currentTick) вне транзакции.

### Transfer

Повторно обойти тот же список. Перед каждым портом проверять runtime; остановиться при пустом буфере или исчерпанном бюджете. Повторно проверить policy и получить соседний handler. Открыть отдельную корневую транзакцию на получателя, вызвать pushTransfer.push(portId, handler, maxOutputPerTick, transaction); commit только при положительном результате. Не считать пробу гарантией успешной передачи. Контроллер ограничивает извлечение и учитывает подтверждённое количество; Push не создаёт Pull-спрос.

Первый и второй Push, а также внешний Pull используют общий OUTPUT-бюджет одного игрового тика. Повторный Discovery в том же тике заменяет текущие наблюдения без повторного сдвига предыдущего тика. Редстоун не блокирует выдачу накопленной FE. Операции выполняются последовательно в серверном контексте; независимый многопоточный доступ и разрушение генератора из энергетической операции в нарушение контракта не поддерживаются.

## Границы проверки и дальнейшая интеграция

Серверное покрытие генератора и FE-базы — [test-matrix.md](../test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05). Миграция Coal/Lava, реальные мультиблочные хэтчи, клиентская визуальная интеграция и профилирование больших массивов машин остаются отдельными задачами. Текущая Coal-реализация подлежит переходу от частичной порции с расходом топливного тика к общему FULL-TICK-OR-PAUSE. Архитектурные решения — [023](../decisions/AS-MACHINE-023.md); детальная физическая топология и привязки — [energy-port-system.md](../resources/energy/energy-port-system.md); NBT — [persistence-and-networking.md](../core/persistence-and-networking.md).
