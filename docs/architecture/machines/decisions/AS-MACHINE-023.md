# AS-MACHINE-023 — Общая энергетическая база и генераторный FE-контур

**Статус:** утверждено 2026-11-24; базовый генератор реализован, проверен и опубликован в рабочей ветке 2026-11-28; входящий контур и миграция конкретных машин впереди.  
**Область:** энергетические BlockEntity, генераторы, FE-порты и производственный тик.  
**Связанные решения:** [003](AS-MACHINE-003.md), [011](AS-MACHINE-011.md), [024](AS-MACHINE-024.md), [025](AS-MACHINE-025.md); [энергетическая подсистема](../energy-system.md).

> **Уточнение:** актуальные имена и интеграция редстоун-API определены в последнем разделе аудита редстоун-контроля и AS-MACHINE-028; предыдущие сигнатуры в этом документе исторические.

## Контекст

Работающие `CoalGeneratorBlockEntity` и `LavaGeneratorBlockEntity` самостоятельно координируют FE-буфер, выходные порты, Push/Pull и топливный тик. Потребителям и накопителям не нужны одинаковые наборы входящих и исходящих зависимостей. Архитектура должна переиспользовать уже существующие FE-компоненты, не превращая базовую BlockEntity в монолит.

## Решение: границы наследования и композиции

- Каждый энергетический механизм имеет **один EnergyComponent**. Общая FE-база владеет им, отвечает за сохранение, тихое восстановление и уведомление об изменении запаса. Сам буфер не создаёт право внешнего доступа и не определяет производственную роль.
- Наследование выражает функциональную роль (Generator, Consumer, Storage); физическая организация мультиблоков — специализация этой роли с переиспользованием инфраструктуры структуры через композицию. Целевое дерево зафиксировано в [machine-architecture.md](../machine-architecture.md#иерархия-после-аудита-917a-2026-11-27). Будущие классы не создаются заранее.
- Генераторная база координирует общий производственный тик и OUTPUT-контур. Потребитель использует INPUT и внутренний расход FE; накопитель — INPUT и OUTPUT над одним буфером. Роли и ограничения потребителей/накопителей регулирует [027](AS-MACHINE-027.md).
- Общая энергетическая база не навязывает топливо, рецепты, GUI, визуализацию, Fluid, контроллеры направлений, бюджеты, Push или редстоун. Генератор не хранит счётчики топлива; отдельная топливная база не нужна, используется Strategy ([025](AS-MACHINE-025.md)).
- Существующие энергетические компоненты переиспользуются; их алгоритмы не дублируются в BlockEntity. Дополнительные уровни наследования вводятся только при подтверждённой общей обязанности.

## Минимальный контракт общей FE-базы

Реализованный AbstractEnergyMachineBlockEntity предоставляет единый буфер, чтение состояния и защищённую точку реакции на подтверждённое изменение. Точные сигнатуры, условия сохранения и уведомлений находятся в [energy-system.md](../energy-system.md#реализованный-контракт-общей-fe-базы); общий NBT-контракт — в [persistence-and-networking.md](../persistence-and-networking.md).

## Независимые направления передачи

- `EnergyInputController` — отдельный контур приёма FE: `insert`, входной бюджет, транзакционная вставка в общий буфер. Не нуждается в выходном распределителе и Push.
- `EnergyOutputController` — отдельный контур выдачи FE: `extract` для Pull/Push, **один общий** исходящий бюджет на игровой тик, распределение спроса/квот и статистика. Не требует входного бюджета.
- `EnergyPortDispatcher` — тонкий мост, **реализующий существующий `EnergyPortOperations`** с четырьмя методами `getStoredEnergy()`, `getCapacity()`, `insert(portId, amount, tx)`, `extract(portId, amount, tx)`. Два запроса состояния читают **один общий `EnergyComponent`**, `insert` направляется в `EnergyInputController`, `extract` — в `EnergyOutputController.extract(...)` как **Pull**; физически отсутствующее направление безопасно возвращает `0`. Это не утверждение `@Nullable`-сигнатур конструкторов контроллеров. Не создавать дополнительных FE-буферов и не дублировать алгоритм распределения. **`EnergyPushTransfer` идёт напрямую в `EnergyOutputController.extract(..., PUSH)`, минуя внешний dispatcher**, но соблюдая ту же policy, бюджет и квоты. Существующая проверка политики в самом `EnergyPushTransfer` сохраняется: проверка в контроллере дополняет, а не заменяет её; алгоритм передачи при этом не дублируется.
- Генератор подключает выходной контур; типичный потребитель — входной; накопитель использует оба контура **над одним** `EnergyComponent`. Генератор и накопитель сами инициируют Push через разрешённые OUTPUT-порты, без отдельного пользовательского флага АвтоВыход; см. [AS-MACHINE-003](AS-MACHINE-003.md) и [AS-MACHINE-027](AS-MACHINE-027.md).

При миграции существующего `EnergyTransferCoordinator` его алгоритмы переносятся в независимые контроллеры. Старый координатор не становится обязательным дополнительным слоем над ними; мигрировавшая машина не использует старый и новый контуры одновременно для одной FE-операции. Удаление класса и порядок постепенной миграции остаются деталями реализации.

Контроллеры не реализуют по отдельности полный `EnergyPortOperations`: `EnergyOutputController` не предоставляет `insert()`, а полный интерфейс реализует `EnergyPortDispatcher`. Конкретные BlockEntity не дублируют реализацию этого интерфейса.

## Производственный тик генератора: FULL-TICK-OR-PAUSE

- Полная порция FE за рабочий тик — общий инвариант генератора, а не переопределяемая политика наследника. До подготовки процесса проверяются готовность структуры, место для полной порции и разрешение редстоуна. Штатный отказ не списывает новое топливо и не сокращает активный цикл.
- Первый Push накопленной FE предшествует попытке производства; второй допустим только после успешной полной порции при остатке того же общего исходящего бюджета. Push/Pull не ограничиваются редстоуном; недоступность структуры закрывает передачу через живую политику.
- Специфика подготовки и завершения производства принадлежит GenerationProcess ([025](AS-MACHINE-025.md)); редстоун — независимой композиции ([028](AS-MACHINE-028.md)). Визуализация принадлежит конкретной машине ([021](AS-MACHINE-021.md)).
- Неполная запись после подготовки — нарушение инварианта с fail-fast, без подтверждения успешного рабочего тика и без второго Push. Транзакция запуска топливного цикла не гарантирует откат всего производственного тика.
- Статистика выработки и подтверждённой выдачи отражает разные операции. Производственный hook сообщает штатный результат, не требует перерисовки и не объединяется с изменением FE или конфигурации порта.

Точный реализованный алгоритм, статистика, обход соседей и callbacks — [generator-system.md](../generator-system.md).

## Выходной контроллер и его ответственность

`EnergyOutputController` координирует исходящий FE-контур: единый лимит, живую политику, адаптивное распределение и транзакционный учёт. Не управляет входом, миром и производством. Согласование доступных выходов выполняется вне FE-транзакций. Подробные контракты контроллера, фабрики и Push — [energy-output-system.md](../energy-output-system.md).

## Lifecycle, capabilities и внешние эффекты

- Активный Push при поиске соседнего получателя не принуждает загрузку отсутствующего чанка; это относится к одноблочным и мультиблочным механизмам (см. [AS-MACHINE-026](AS-MACHINE-026.md)).
- `AbstractGeneratorBlockEntity` централизует проверку готовности сервера (концептуально `level instanceof ServerLevel && !isRemoved()`, без утверждения имени метода; готовность мира сама по себе не доказывает доступность физического порта) и кэширует по одному `EnergyPortHandler` на `EnergyPortId`. Handler не создаётся заново на каждый capability-запрос. Все обработчики одной машины используют **те же экземпляры** `EnergyPortDispatcher`, `EnergyPortPolicy` и (через диспетчер) `EnergyOutputController`; отдельных FE-буферов и бюджетов на порт нет.
- Через `RegisterCapabilitiesEvent` в общей точке регистрации подключаются конкретные типы generator BlockEntity. Целевой публичный API: `final @Nullable EnergyHandler getEnergyHandlerForSide(@Nullable Direction side)` делегирует `final @Nullable EnergyHandler getEnergyHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side)` с собственной позицией. Поиск через топологию, готовность и живая политика определяют предоставление физической обёртки. Для хэтчей проверять принадлежность владельцу; не загружать чанки принудительно.
- `onLoad()` на сервере инициирует идемпотентный пересчёт доступных выходов, без безусловного `setChanged()`, инвалидации capabilities и клиентских событий. Тихое восстановление NBT происходит раньше. Штатные загрузку и выгрузку BE обслуживает NeoForge; дополнительная ручная инвалидация требуется при действительном изменении доступности или идентичности предоставляемой capability, а не просто по факту вызова `onLoad()`.
- Runtime-изменение FE-порта: пересчёт, `setChanged()`, необходимая инвалидация capability и необязательное уведомление конкретному генератору через защищённый hook. Не вызывать hook из конструктора или `loadAdditional()`.
- Для Lava энергетический и жидкостный callbacks **разделены**: изменение Fluid-настроек само по себе не пересчитывает FE-распределитель. Динамический `ModelData`/`DynamicBlockStateModel` остаётся обязанностью Lava, а не общей FE-базы.


## Границы предоставления FE capability

**Разделять три разных понятия:** (1) стабильный логический `EnergyPortHandler`, (2) предоставляемый provider физический `EnergyEndpointHandler`, (3) живое право `insert/extract`. В целевом контракте генератора сохраняется существующая семантика Coal/Lava: `null` при `Direction == null`, неизвестной точке, неготовом runtime, физической недоступности или отсутствии разрешения OUTPUT; пустой буфер и исчерпание бюджета не влияют на наличие capability. Это не универсальное требование для всех будущих механизмов. Проверка политики при каждой операции обязательна.

Существующие `EnergyComponent.storeProducedEnergy()` и транзакционные `insertEnergy/extractEnergy/tryConsumeForWork` — **разные операции**, которые нельзя объединять путём смены семантики компонента. `storeProducedEnergy` вправе частично записать FE для иных сценариев; только генераторный алгоритм заранее запрещает **частичный производственный тик**. Существующий внешний `EnergyPortHandler.insert()` также сохраняет частичный приём в пределах свободного места и бюджета. Правило полной порции не превращает обычные внешние INPUT-операции в all-or-nothing.

## Контракт EnergyOutputController

Каноническое описание API, валидации, транзакций и согласования выходов — [energy-output-system.md](../energy-output-system.md#контракт-energyoutputcontroller).

## Порядок сборки FE-контура

Сначала родитель `AbstractEnergyMachineBlockEntity` создаёт `EnergyComponent`. Затем `AbstractGeneratorBlockEntity` создаёт зависимости **в таком порядке**:

1. `EnergyPortConfiguration` — **только** при `CONFIGURABLE`, без фиктивной изменяемой конфигурации при `FIXED`.
2. `EnergyPortPolicy` с доступом к уже созданной конфигурации, если она нужна.
3. `EnergyDistributionManager`.
4. Общий исходящий `EnergyTransferBudget`.
5. `EnergyTransferTracker`.
6. `EnergyOutputController` из семи готовых зависимостей.
7. `EnergyPushTransfer`, использующий тот же выходной контроллер и политику.
8. `EnergyPortDispatcher`, реализующий `EnergyPortOperations`.

Неизменяемая `GeneratorConfiguration` передаётся единым аргументом через `super(...)` (см. [AS-MACHINE-024](AS-MACHINE-024.md)); обязательные зависимости по возможности `final`. Осознанное исключение — однократно привязываемая ссылка на `GenerationProcess` (см. [AS-MACHINE-025](AS-MACHINE-025.md)).

Уточнение 2026-11-26: первые два шага сборки делегируются общей `EnergyPortPolicyFactory.create(rules, availability, onConfigurationChanged)` (см. [AS-MACHINE-024](AS-MACHINE-024.md)). Фабрика возвращает связанную пару policy/configuration; это не меняет порядок сборки, жизненный цикл компонентов или прямые зависимости выходного контроллера. Фабрика переиспользуема генераторами, потребителями и накопителями; она не собирает весь FE-контур.

### Общая фабрика выходного контура (уточнение 2026-11-26)

Сборку распределителя, бюджета, трекера, контроллера и Push выполняет `EnergyOutputFactory`. Точные сигнатуры и инварианты сборки — [energy-output-system.md](../energy-output-system.md#energyoutputfactory).

К завершению конструктора `AbstractGeneratorBlockEntity` весь обязательный стандартный выходной FE-контур готов: нельзя откладывать создание контроллера, бюджета или диспетчера до появления `Level`. Это не отменяет отдельную последующую привязку `GenerationProcess` в конструкторе конкретной машины.

После этого создаются и кэшируются обработчики `EnergyPortHandler`, когда их зависимости готовы. Общая база не создаёт `EnergyInputController` у генератора. Объекты создаются **без взаимодействия с миром**, виртуальных вызовов наследников и предварительного `refreshAvailablePorts()`; при `loadAdditional` восстанавливается состояние, а при `onLoad` согласуется его доступность.

Уточнение 2026-11-26 (9.10.A): прежнее решение о `Runnable onConfigurationChanged` заменено на `Consumer<EnergyPortId>`. `EnergyPortConfiguration` уже знает изменённый ID и передаёт его ровно один раз после записи нового режима; владелец не должен хранить снимок всех режимов только для определения изменившегося порта. Общая `EnergyPortPolicyFactory` принимает тот же callback. Отдельный event-объект со старым/новым режимом пока не нужен. Согласование списка участников распределения остаётся общим; инвалидация при изменении режима адресная. Информация о прежних физических привязках при повороте/разрушении — самостоятельная задача, не устраняемая этим изменением.


## Точки синхронизации доступности вне транзакции

`AbstractGeneratorBlockEntity` использует **одну** общую точку согласования runtime-портов для трёх источников событий: серверный `onLoad()`, **фактическое** пользовательское изменение `EnergyPortConfiguration` и изменение **физической доступности** (например, `FORMED → SUSPENDED`). **Перечень** кандидатов отбирает `EnergyOutputController` через `policy.allowsExtract()`, а не базовый генератор вручную; первоначальные и runtime-действия не дублируют алгоритм.

- **Сначала** новая живая `EnergyPortPolicy` немедленно запрещает недоступный порт. **Затем** в контролируемой безопасной точке, **вне открытой FE-транзакции**, вызывается `refreshAvailablePorts()`. Если изменение произошло вне FE-транзакции и зависимости готовы, пересчёт выполняется **сразу в обработчике события**. Если разрешённых выходов нет, менеджеру передаётся пустой список. Если изменение выявлено *во время* FE-транзакции, запрет действует немедленно, а пересчёт **откладывается до ближайшей явно контролируемой точки после завершения транзакции**; универсальную очередь либо автоматическую подписку на commit не вводим.
- `refreshAvailablePorts()` — чистое по отношению к владельцу BE согласование с распределителем: **не** вызывает `setChanged()`, `invalidateCapabilities()`, GUI/ModelData-синхронизацию и не валидирует всю структуру мультиблока. Это же ограничение относится к общей внутренней точке согласования портов в `AbstractGeneratorBlockEntity`: она не инициирует безусловные `setChanged()`, capability invalidation, визуальный hook или обновление GUI. Эти последствия вызывающий слой выполняет **по причине и факту** события. Одинаковый повторный список не трогает историю оставшихся портов, но исключённые порты сознательно теряют её.
- Публичный `final boolean changeEnergyPortMode(EnergyPortId portId, EnergyPortMode newMode)` сначала проверяет ненулевые аргументы, затем готовность runtime и наличие изменяемой конфигурации; при неготовности или FIXED возвращает false. Далее делегирует `EnergyPortConfiguration.changeMode(portId, newMode, policy)`: политика проверяется в самом компоненте, повторять проверку не нужно. Физическая недоступность сама по себе не запрещает настройку. При фактическом изменении после записи вызывается `Consumer<EnergyPortId>`: приватный `handleEnergyPortConfigurationChanged(EnergyPortId portId)` согласует порты, вызывает `setChanged()`, инвалидирует физическую capability-позицию изменённого порта, если предоставление capability изменилось, и затем вызывает защищённый `onEnergyPortConfigurationChanged(EnergyPortId portId)` с пустой реализацией. Для генератора с OUTPUT/DISABLED достаточно ID и текущей физической доступности; не пересоздавать логический или физический handler только из-за режима. При запрете/неизменности нет callback и побочных эффектов. Hook не вызывается из конструктора или тихого NBT-восстановления, не повторяет обязательные действия; вызов super для них не требуется. GUI, сетевой обработчик и BE используют один путь изменения вне FE-транзакций. Исключение callback распространяется вызывающему коду; сохранённый режим автоматически не откатывается. Точная последовательность низкоуровневых клиентских/соседских уведомлений остаётся задачей интеграции. `public final EnergyPortMode getEnergyPortMode(EnergyPortId portId)` делегирует политике, не требует runtime-готовности и не обеспечивает сам по себе синхронизацию клиента.
- При обычной повторной загрузке или `onLoad()` без действительного изменения доступности **не** выполнять безусловные побочные эффекты. Не требовать глобальный `initialized/firstTick` флаг; до готовности мира `EnergyPortPolicy` закрывает раннюю передачу. `Level`/соседи могут ещё быть не готовы, даже если `onLoad` был вызван.

## Граница решения и миграция

AbstractEnergyMachineBlockEntity, AbstractGeneratorBlockEntity, EnergyOutputController и EnergyPortDispatcher реализованы. EnergyInputController и миграция конкретных машин остаются отдельными задачами. Работающий `LavaGeneratorBlockEntity` в `main` — ориентир по BE-owned конфигурации портов и динамической модели; Coal пока использует более старую `BlockState.OUTPUT_*`-схему. Не переносить эту старую визуальную схему в новую базу.

Сопутствующие правила конфигурации и физической топологии — [AS-MACHINE-024](AS-MACHINE-024.md); топливный процесс — [AS-MACHINE-025](AS-MACHINE-025.md).

## Уточнения по итогам аудита (2026-11-24)

- Готовность серверного `Level` и отсутствие удаления BE — необходимые, но сами по себе недостаточные условия. Целевой контракт 9.7: transient `energyRuntimeReady` (изначально false), `hasServerContext()` проверяет `ServerLevel` и отсутствие удаления, `isEnergyRuntimeReady()` дополнительно проверяет флаг. `getCurrentGameTime()` возвращает реальное игровое время только в готовом runtime, иначе `IllegalStateException`; фиктивный 0 запрещён. `onLoad()` после обязательной проверки привязанного процесса и серверного контекста согласует выходы; при первоначальном согласовании флаг открывается непосредственно перед фильтрацией живой политики и закрывается при исключении. Это допустимо только при синхронном выполнении на серверном потоке без повторного входа во внешние FE-операции, уведомлений или вызовов соседних capabilities; подтвердить интеграционными тестами, при невозможности обеспечить предусловие пересмотреть разделение внутреннего согласования и внешнего допуска. При `setRemoved()`/`onChunkUnloaded()` закрыть готовность до штатного завершения lifecycle и отозвать физические привязки; не сбрасывать FE, топливо или компоненты. Точные хуки lifecycle проверить при интеграции. До готовности нет обращения к поставщику времени, изменения FE/бюджета/истории; общий lifecycle-менеджер не вводится.
- Стабильность логического `EnergyPortId` и кэширование handler не тождественны непрерывности физической привязки capability. Целевой контракт 9.9: один стабильный логический handler на ID и отдельная физическая обёртка `EnergyEndpointHandler` (см. [AS-MACHINE-024](AS-MACHINE-024.md)). Старая физическая ссылка не должна передавать FE через перемещённый порт или заменённого владельца. Структуры кэша и точки обнаружения/отзыва согласованы в 9.16 (AS-MACHINE-024); фактическая доставка и безопасный момент инвалидации требуют интеграционной проверки.
- Запрет новых операций при потере доступности применяется немедленно. Судьба уже начатой передачи до root commit при изменении доступности внутри транзакции требует отдельного решения; не обещать автоматического rollback только из-за смены режима. Пересчёт списка остаётся вне FE-транзакции.
- `EnergyPushTransfer` читает запас/вместимость из единственного `EnergyComponent` и использует общий выходной контроллер; реализованный контракт описан в [energy-output-system.md](../energy-output-system.md#energypushtransfer).

## Активный Push по физической топологии

Генератор координирует двухфазный обход соседей (Discovery/Transfer), не загружает отсутствующие чанки и использует общие EnergyPushTransfer и EnergyOutputController. Реализованный алгоритм — [generator-system.md](../generator-system.md#активный-push-по-физической-топологии). Новая инфраструктура обхода пока не вводится; переиспользование с накопителем рассматривается при его разработке.

## Итоговый контракт базового генератора (9.13–9.16, 2026-11-27)

**Проектирование завершено (16/20 подэтапов этапа 9); реализация начинается в 9.17.** Ниже целевой API, не описание уже существующего класса.

```java
public abstract class AbstractGeneratorBlockEntity extends AbstractEnergyMachineBlockEntity {
    protected AbstractGeneratorBlockEntity(
        @NonNull BlockEntityType<?> type, @NonNull BlockPos pos,
        @NonNull BlockState blockState, @NonNull GeneratorConfiguration configuration);

    // Public
    public final int getCurrentProductionRate();
    public final int getCurrentTransferRate();
    public final boolean isProducingEnergy();
    public final @NonNull EnergyPortMode getEnergyPortMode(@NonNull EnergyPortId portId);
    public final boolean changeEnergyPortMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode);
    public final @Nullable EnergyHandler getEnergyHandlerForSide(@Nullable Direction side);
    public final @Nullable EnergyHandler getEnergyHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side);
    public final @NonNull RedstoneControlMode getRedstoneControlMode();
    public final void setRedstoneControlMode(@NonNull RedstoneControlMode mode);
    public final boolean hasRedstoneSignal();
    public final boolean isRedstoneBlockingProduction();

    // Protected API
    protected final void bindGenerationProcess(@NonNull GenerationProcess generationProcess);
    protected final void serverTick();
    protected final @NonNull Direction getFacing();
    protected final void onEnergyPortAvailabilityChanged();
    protected final void onEnergyPortEndpointChanged(@NonNull EnergyPortId portId);

    // Extension points
    protected boolean isStructureReady();
    protected boolean isEnergyPortPhysicallyAvailable(@NonNull EnergyPortPoint point);
    protected boolean readRedstoneSignal();
    protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId);
    protected void onProductionStateUpdated(boolean producing);

    // Lifecycle
    @Override public final void onLoad();
    @Override public void setRemoved();
    @Override public void onChunkUnloaded();
    @Override public void setBlockState(@NonNull BlockState blockState);
    @Override protected void saveAdditional(@NonNull ValueOutput output);
    @Override protected void loadAdditional(@NonNull ValueInput input);
}
```

Сигнатуры выше — эскиз контракта, не компилируемый исходник. Унаследованы final getters запаса/ёмкости и защищённые getEnergyComponent()/onEnergyChanged(). Не открывать наследникам mutable-конфигурацию, редстоун-компонент, бюджет, распределитель и трекер; не предоставлять возможность вручную открывать runtime. Lifecycle-методы, допускающие переопределение, должны сохранять обязательные действия родительского класса. Полный порядок вызовов NeoForge ещё проверяется.

### Производство и статистика

Реализованные контракты serverTick(), tryProduceEnergy(), показателей и onProductionStateUpdated(boolean) перенесены в [generator-system.md](../generator-system.md).

### Внутренние точки координации и lifecycle

private hasServerContext(), isEnergyRuntimeReady(), getCurrentGameTime(), requireGenerationProcess(), isEnergyPortAvailable(portId), synchronizeAvailableEnergyPorts(), resolveEnergyPort(portId), методы активного Push и сохранения портов остаются внутренними. Готовность сервера — не физическая доступность. Согласование при открытии runtime должно учитывать зависимость живого предиката от готовности; временное открытие перед синхронным refresh допустимо лишь без повторного входа, с закрытием при исключении (проверить интеграцией).

Физические привязки и поворот уточнены в [AS-MACHINE-024](AS-MACHINE-024.md); сохранение — в [persistence-and-networking.md](../persistence-and-networking.md); редстоун — в [AS-MACHINE-028](AS-MACHINE-028.md). В 9.17 предстоит пошаговая реализация; затем ревью, тестирование, Javadoc и коммит. Не считать будущие регрессии выполненными.

## Уточнение после архитектурного аудита 9.17.A (2026-11-27)

Функциональная иерархия определена в [machine-architecture.md](../machine-architecture.md#иерархия-после-аудита-917a-2026-11-27). Генератор не знает о хэтчах, assemblyId или статусах сборки; не вводить instanceof/isMultiblock для выбора алгоритма.

- Добавить к защищённому API генератора `protected boolean isStructureReady()`: по умолчанию true; будущая мультиблочная специализация возвращает true для подтверждённой FORMED, false для UNFORMED/SUSPENDED. Чистое лёгкое чтение текущего состояния конструкции, без сканирования, force-load, мутаций, callbacks, проверки runtime, топлива, FE, редстоуна или режима порта.
- Готовность runtime и структуры независимы. Загруженный контроллер несобранной/приостановленной конструкции сохраняет готовую энергетическую инфраструктуру, ресурсы и настройки; изменение сборки не открывает/закрывает runtime. Управление runtime остаётся private. onLoad() остаётся final; новые lifecycle hooks не вводятся, setRemoved()/onChunkUnloaded() сохраняют контракт. Точный протокол загрузки структуры отложен.
- isEnergyPortAvailable(portId) проверяет null, runtime, готовность структуры, известность порта и физическую доступность отдельной точки. Режим проверяет политика. Push/Pull и предоставление capability закрываются через живую политику, а не через отдельный алгоритм мультиблока. При изменении готовности конструкции владелец сообщает об изменении доступности через существующий onEnergyPortAvailabilityChanged(); при утрате идентичности — onEnergyPortEndpointChanged(portId).
- Влияние структуры на производство, Push и статистику описано в [generator-system.md](../generator-system.md). Специфические последствия аварий будущих реакторов не определены.
- Настройки FE и редстоуна доступны независимо от готовности конструкции при готовом runtime. readRedstoneSignal() сохраняет точку расширения; isRedstoneBlockingProduction() не трактует неготовую структуру как запрет редстоуна. NBT-контракт не меняется.

Существующие поля, конструктор, фабрики и API (кроме указанного нового метода и двух проверок) сохраняются. Общие логические/физические привязки остаются у генератора; специализированную проверку хэтчей проектировать при первом мультиблоке, не ослабляя уже утверждённые гарантии [024](AS-MACHINE-024.md) и [026](AS-MACHINE-026.md).

## Уточнение API после аудита редстоун-контроля (2026-11-27)

[AS-MACHINE-028](AS-MACHINE-028.md) уточняет интеграцию 9.12.A.8–9.16: AbstractGeneratorBlockEntity implements RedstoneControllable, владеет private final RedstoneController redstoneController (вместо прямого компонента), создаёт его с this::isEnergyRuntimeReady, this::readRedstoneSignal, this::setChanged. Публичные final методы: getRedstoneControlMode(), boolean changeRedstoneControlMode(@NonNull RedstoneControlMode mode), hasRedstoneSignal(), isRedstoneBlockingOperation(). Старые setRedstoneControlMode и isRedstoneBlockingProduction заменены; getMode и hasSignal сохраняют семантику. protected readRedstoneSignal() остаётся точкой расширения; NBT делегируется RedstoneControlSerializer и controller.restoreMode в 9.17.12. Общая FE-база и GenerationProcess не получают редстоун-зависимости.

Редстоун-политика независима от готовности конструкции. Интеграция базового генератора реализована; порядок проверок и границы ограничения — [generator-system.md](../generator-system.md).

## Итог реализации 9.17–9.20 (2026-11-28)

Актуальный реализованный контракт — финальный `AbstractGeneratorBlockEntity` с Javadoc в рабочей ветке; предыдущие проектные сигнатуры и формулировки статуса являются историческими. Реализация сохраняет разделение FE-базы, процесса и исходящего контура, не включает INPUT и не требует новой универсальной базы.

- onLoad final: проверка обязательного процесса, ServerLevel и !isRemoved(), открытие runtime и согласование доступности/предоставления; при ошибке первоначального согласования закрытие и проброс. setRemoved/onChunkUnloaded закрывают runtime перед super; старые физические привязки отзываются. Временная структура не закрывает runtime.
- Производственный тик, статистика, Push и hook штатного результата реализованы по [generator-system.md](../generator-system.md).
- onEnergyPortConfigurationChanged(id) после записи режима, согласования, setChanged и инвалидации; не вызывается при тихом NBT restore.
- Снимок exposedEnergyPorts и избирательный отзыв — [024](AS-MACHINE-024.md); актуальный RedstoneControllable — [028](AS-MACHINE-028.md); NBT и границы восстановления — [сохранение](../persistence-and-networking.md). Горячая внешняя модификация NBT не поддерживается; независимый многопоточный доступ и разрушение генератора из энергетических операций в нарушение контракта не поддерживаются.

80/80 unit, 88/88 GameTest; полная регрессия 126/126 по подтверждению разработчика. JavaDoc и тесты опубликованы; точный объём и ограничения — [матрица](../test-matrix.md). Этот результат не означает реализацию миграции Coal/Lava, InputController, настоящих мультиблоков или клиентской интеграции.
