# Astral Space — согласованные решения этапа 10 (A.1–A.4)

**Дата фиксации решений:** 28.11.2026  
**Платформа:** Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21  
**Область:** 10.1.6.A — предметная подсистема и общая архитектура жизненного цикла машин для миграции Coal Generator Mk I.  
**Статус:** проектирование A.1–A.4 завершено; реализация впереди. Следующий подэтап — A.5.

## 0. Назначение и достоверность документа

Это сводка последних согласованных решений для проверки перед их переносом в реорганизованную документацию. Это **не новый ADR, не production-код, не результат нового запуска тестов**. Прежние черновые номера AS-MACHINE-029–031 из PR №8 приведены только как указатели на источники, а не как утверждённые номера окончательного реестра.

Основания:

- [PR №8 — сохранённые решения A.1–A.4](https://github.com/Igor098/astral-space/pull/8), коммит `9cd0bcfc6568d950b60d207339ebf0f98db9c665`.
- [Игровой контракт и аудит Coal (черновой 031)](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-031.md).
- [Предметная архитектура A.2/A.4 (черновой 030)](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-030.md).
- [Общий lifecycle A.3 (черновой 029)](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-029.md).
- [Матрица A.3/A.4](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md) и [план на этой ревизии](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/implementation-plan.md).
- Ранее переданные выдержки исходного обсуждения: аудит 10.1.1–10.1.4, эталон GUI Lava, 10.1.6, A.1–A.2 и A.3.2–A.3.6. Формулировки сверены в доступной части с этими выдержками. Полный исходный фрагмент 10.1.5, первоначальный полный список 11 задач этапа 10 и точный исторический список десяти подпунктов A не восстановлены. Детальные решения A.4 и часть A.3 опираются на сохранённые в PR №8 контракты; оригинальная переписка не доступна целиком.
- Реорганизованная документация до интеграции: [коммит 1ce130f](https://github.com/Igor098/astral-space/commit/1ce130ff920ef9bb4c2fb3949daa155ec0cd570c). Она пока описывает этап 9. При переносе новых решений потребуется заменить затронутые старые контракты, а не оставить две параллельные архитектуры.

**Пометки:** «согласовано» — решение, сохранённое в PR и/или подтверждённое выдержками; «предварительно» — согласованное направление, но не окончательный Java API; «открыто» — требует отдельного решения. В случае расхождения с исходной перепиской приоритет у последнего явного согласования пользователя.

## 1. Точка продолжения

| Область | Состояние проектирования |
|---|---|
| Этап 9 — общий генератор | 20/20, завершён |
| Этап 10 — миграция Coal | 0/11 завершённых этапов миграции |
| 10.1 — комплексный аудит | 6/10 по последнему восстановленному счётчику |
| 10.1.6.A — предметная подсистема | 4/10 |
| A.1 — игровой контракт | Согласовано |
| A.2 — общая Item-архитектура | Согласовано на уровне структуры |
| A.3 — lifecycle | 7/7; A.3.6 — 5/5 |
| A.4 — правила и политики Item | 7/7 |
| A.5 — хранилище и определения слотов | Следующий подэтап |

Счётчики относятся к разным уровням работы, не к доле готовности всего мода. Java-код и новые тесты A.1–A.4 ещё не реализованы.

---

# A.1. Игровые контракты Coal Generator Mk I

## A.1.1. Энергетический баланс

| Характеристика | Coal сейчас | Coal после миграции | Lava (согласованный баланс) |
|---|---:|---:|---:|
| Ёмкость буфера FE | 10 000 | **40 000** | 120 000 |
| Номинальное производство FE/t | 40 | **40** | 60 |
| Общий максимальный вывод FE/t | 80 | **80** | 120 |

Целевая спецификация Coal: `GeneratorEnergySpec(40_000L, 80, 40)`. Lava: 8 000 mB резервуар, 100 mB на 500 тиков, 30 000 FE при полном непрерывном цикле — существующие характеристики; не меняются данным решением.

- FULL-TICK-OR-PAUSE: при свободном месте меньше 40 FE Coal не производит и не расходует оплаченный топливный тик. Не накапливать компенсацию за незаписанные FE.
- Первый Push накопленной FE, затем производство, второй Push только после успешной полной порции; общий OUTPUT-бюджет для Push/Pull. Алгоритмы FE этапа 9 сохраняются.
- Редстоун ограничивает производство, не отдачу уже накопленной FE. Можно отключить все FE-выходы; буфер заполняется до границы полной порции.
- Нарушение инварианта полной записи после подготовки — fail-fast, а не штатная пауза и не гарантия отката всего серверного тика.

## A.1.2. Порты и ориентация

| MachineSide | Логический ID (Energy и Item — отдельные типы) | Локальная грань при NORTH | Energy default | Item default |
|---|---|---|---|---|
| FRONT | Нет | NORTH | Нет порта | Нет порта |
| BACK | `coal_generator.back` | SOUTH | OUTPUT | DISABLED |
| LEFT | `coal_generator.left` | EAST | DISABLED | DISABLED |
| RIGHT | `coal_generator.right` | WEST | DISABLED | DISABLED |
| TOP | `coal_generator.top` | UP | DISABLED | INPUT |
| BOTTOM | `coal_generator.bottom` | DOWN | DISABLED | DISABLED |

Порядок портов BACK, LEFT, RIGHT, TOP, BOTTOM. Для одноблочной машины все точки имеют `BlockPos.ZERO` offset. LEFT/EAST при NORTH — система координат при взгляде на лицевую панель. При повороте меняются мировые точки, не идентификаторы и не режимы.

- FE: CONFIGURABLE, допустимые режимы OUTPUT/DISABLED.
- Item: CONFIGURABLE, допустимые режимы INPUT/SERVICE/DISABLED. OUTPUT отсутствует в допустимом наборе Coal.
- Energy и Item независимы даже на одной грани. FRONT конструктивно не содержит портов; отсутствие порта не равно DISABLED.
- Прямое подтверждение пользователя по A.1: «SERVICE поддерживаем. Пять граней, кроме лицевой. По умолчанию TOP — INPUT, остальные DISABLED».
- Все пять предметных портов маршрутизируются к одному топливному слоту. SERVICE позволяет извлечь только неиспользованное топливо. Уже оплаченный топливный цикл не возвращается в инвентарь.
- Ручная загрузка/выгрузка через GUI не зависит от настроек внешних портов, но соблюдает фильтр топлива и правила слота.
- В рамках этапа 10 — пассивная стандартная NeoForge Item capability. Не добавлять собственные трубы, активный импорт/экспорт, Item Round Robin, сети или сложные рецепты.

## A.1.3. Топливо и миграция серверной логики (аудит 10.1.1–10.1.4)

- Один топливный слот, Minecraft `FuelValues`, положительная длительность горения, без crafting remainder. Ведро лавы не принимается. Отдельная система топливных рецептов не нужна.
- Предварительное ограничение ёмкости слота — 64 с учётом допустимого размера стака конкретного предмета; точный API и поведение хранения согласуются в A.5, не считать эту предварительную спецификацию готовым хранилищем.
- Удалить собственные счётчики `burnTime/burnDuration` Coal после переноса обязанностей в `FuelCycleComponent` и `FuelCycleGenerationProcess`.
- Не создавать отдельный `CoalFuelSource`. Конкретный источник топлива — приватный метод `OptionalInt tryConsumeFuel(TransactionContext transaction)`. Он проверяет контекст, наличие топлива, положительную длительность и отсутствие остатка, извлекает ровно 1 предмет в переданном контексте. При отказе — empty; при успешной полной порции — длительность. Не открывает root transaction, не делает commit, не запускает цикл/производство.
- Списание топлива и старт цикла атомарны по AS-MACHINE-025. При отказе подготовки не подтверждать расход. Тик расходуется после успешной полной FE-выработки. При редстоуне или полном буфере оплаченный цикл сохраняется. Следующее топливо — только на следующем допустимом тике после завершения.
- Сохранить `calculateTotalBurnTime()` для лицевой панели: `remainingTicks + количество топлива × длительность горения единицы` (long). Порог `LOW_FUEL_THRESHOLD = 8_000L` сохранён по реконструкции аудита в PR №8; точное соответствие расчёта/названий состояний исходному коду проверить при миграции. OFF при остановке, RUNNING_LOW_FUEL по запасу при производстве. `onProductionStateUpdated(producing)` сообщает штатный результат; обновление модели только при фактическом изменении.
- Изменения хранилища и цикла отмечают dirty по фактическим подтверждённым изменениям, уведомления модели отдельно. Commit/rollback callback `ItemStacksResourceHandler` проверяется в A.5.
- Удалить `BlockState.OUTPUT_*` после переноса их обязанностей; источник истины BE-owned конфигурация. Не переносить старые FE-поля Coal (tracker, extractionBudget, coordinator, distributionManager, energyComponent, policy, pushTransferOld, outputHandlers, productionRate, redstoneMode) в новую конкретную BE. Использовать унаследованный API после A.3. Убрать ежетиковый пересчёт портов; статический ticker делегирует `serverTick()`.
- Сохранить регистрацию Energy capability и BE type, если сигнатуры не меняются. Старые общие `EnergyTransferCoordinator`/`EnergyPushTransferOld` не удалять до переноса Lava и проверки всех зависимостей. Для одноблока подходят стандартные structureReady/physical availability.

## A.1.4. Сохранение, GUI, сеть и визуализация

Согласованный эталон: **новая общая архитектура — серверная логика; существующий Lava Generator — GUI, сеть, клиентская синхронизация и динамическая модель**. Не проектировать заново проверенный GUI/codec без причины.

- Старые миры на неопубликованном этапе не мигрируются. Полного исходного аудита 10.1.5 нет, поэтому не считать весь новый Coal NBT-контракт окончательно утверждённым.
- Предварительные секции Coal: `energy/stored_energy`, `energy_ports`, `redstone_control_mode`, `generation_process`, `item_ports`, `fuel_inventory`, `front_state`. Первые четыре следуют согласованным общим контрактам A.3/025/028; Item-секции детализируются в A.9, `front_state` требует проверки сохранения и клиентской проекции.
- Использовать `MachinePortDataCodec`, явные коды MachineSide FRONT/BACK/LEFT/RIGHT/TOP/BOTTOM = 0/1/2/3/4/5, Energy null = -1, DISABLED = 0, OUTPUT = 1, INPUT = 2. Расширение для Item позднее; числовые коды Item ещё не утверждены. Не ordinal как формат меню/NBT.
- Удалить старые `DATA_OUTPUT_MASK`, `CoalGeneratorEnergyOutputMapper` после переноса обязанностей. `GuiSideConfigTab` вместо Old, `GuiSideConfigData` для Energy + Item, независимые разъёмы. Сохранять общие GUI-компоненты по Lava.
- Серверный Set вместо Toggle. Предварительный `SetCoalGeneratorPortModePayload(MachineSide side, VisualPortType portType, String modeId)` по Lava, точное имя/codec/API ещё проверяются. Сервер проверяет ServerPlayer, открытый CoalGeneratorMenu, stillValid, тип/режим, актуальную BE, делегирует владельцу; не изменяет карту режимов напрямую.
- Сохранить общий `RedstoneConfigurableMenu`, `SetMachineRedstoneModePayload`/Handler; делегировать новому `changeRedstoneControlMode` вместо старого setter.
- `ContainerData` для GUI, отдельно BlockEntityDataPacket/ModelData/requestModelDataUpdate для наблюдающих блок клиентов. FE LOW/HIGH как Lava: 40 000 превышает signed short, две 16-битные части покрывают 32 бита; расширение на произвольный long отдельно. Предварительная раскладка 16 полей только Energy устарела после добавления Item. Точные индексы/диапазоны FuelValues int и общий числовой codec согласовать позже.
- `ResourceHandlerSlot`, стандартная синхронизация слота, Shift+ЛКМ, хотбар — сохраняются. Не дублировать содержимое в ContainerData.
- GUI-статусы RUNNING, LOW_FUEL, BUFFER_FULL, NO_FUEL, REDSTONE_DISABLED сохранить. BUFFER_FULL — свободно меньше 40 FE; наличие оплаченного цикла не доказывает производство. Точный приоритет статусов проверить.
- 3D-превью по Lava/MachinePreviewRenderState. Проверить ModelData: Lava createPreviewState передаёт null, поэтому отображение настроенных портов в preview не считать автоматически решённым. Модели, текстуры, визуальные области, обновления, удаление `GuiSideConfigTabOld`/`SideConfiguration`/`SidePortConfig`/`PortMode` — после проверки зависимостей и отдельного проектирования. Ресурсы пока не изменять.

---

# A.2. Общая архитектура предметной подсистемы

## A.2.1. Структура компонентов

Переиспользовать проверенные принципы Energy (логический порт, физический endpoint, правила/политика/конфигурация) и Fluid (маршрутизация к внутренним хранилищам). Не вводить универсальные generic ResourcePortId/Policy для всех ресурсов без подтверждённой потребности.

```text
common/item/
├── port/
│   ├── ItemPortId
│   ├── ItemPortMode
│   ├── ItemPortRule
│   ├── ItemPortRules
│   ├── ItemPortPolicy
│   ├── FixedItemPortPolicy
│   ├── ConfigurableItemPortPolicy
│   ├── ItemPortConfiguration
│   ├── ItemPortPolicyFactory
│   ├── ItemPortRoute
│   ├── ItemPortRouting
│   ├── ItemPortRoutingValidator
│   ├── ItemPortHandler
│   └── ItemEndpointHandler
└── storage/
    ├── ItemSlotId
    ├── ItemSlotRole
    ├── ItemSlotDefinition
    └── MachineItemStorage
```

18 компонентов первоначальной структуры. Девять первых точно спроектированы в A.4; остальные — предварительное направление, точные API ещё предстоит согласовать.

## A.2.2. Хранилище (направление для A.5)

- `MachineItemStorage extends ItemStacksResourceHandler` — предварительно.
- `ItemSlotId` — устойчивый логический ID слота внутри владельца.
- Предварительная форма `ItemSlotDefinition(ItemSlotId id, ItemSlotRole role, int capacity, Predicate<ItemResource> acceptedItem)`.
- Роли `INPUT`, `OUTPUT`; SERVICE — внешний маршрут к разрешённым входным слотам, а не роль слота. BOTH/BIDIRECTIONAL пока не требуется.
- Хранилище владеет ресурсами, не знает о внешних портах, мировых позициях и runtime. Фильтры и вместимость учитывают фактический ресурс; точная валидация, индексы, копирование и уведомления — A.5.

## A.2.3. Маршруты (направление для A.6)

Предварительно `ItemPortRoute(List<ItemSlotId> inputSlots, List<ItemSlotId> outputSlots, List<ItemSlotId> serviceSlots)`, `ItemPortRouting`, `ItemPortRoutingValidator`.

- INPUT ссылается на входные слоты; OUTPUT — только выходные; SERVICE — явно разрешённые входные. INPUT и SERVICE могут ссылаться на один слот.
- Валидатор проверяет неизвестные ID, дубликаты, совместимость ролей и согласованность маршрутов с допустимыми режимами; точная форма этих проверок — A.6.
- Coal: все пять портов имеют один и тот же маршрут input/service к слоту топлива, outputSlots пуст.

## A.2.4. Обработчики (направление для A.7–A.8)

- `ItemPortHandler implements ResourceHandler<ItemResource>`. Проверяет живую политику, маршрут, внутренние фильтры, делегирует той же транзакции. Не выдавать raw storage через capability.
- `ItemEndpointHandler` защищает физическую привязку и допуск владельца. Временное отключение/недоступность может восстановить действительную привязку; перенос, физическая замена и закрытие runtime отзывают её окончательно.
- Точные контракты чтений, стабильности внешних индексов, смены активного маршрута, инвалидации и Item-runtime — A.7–A.8. Не считать текущий FluidPortHandler автоматическим шаблоном всех правил Item.

## A.2.5. Сохранение (направление для A.9)

Логические ID отдельно от координат, `item_ports` — отдельная от Energy секция. Начальные значения при отсутствии данных, безопасный DISABLED при повреждении, тихое восстановление. Полноценный NBT API, формат хранилища и интеграция Coal ещё не утверждены. Подробное разделение lifecycle — A.3.

---

# A.3. Жизненный цикл машины и ресурсных контуров

## A.3.1. Новая иерархия и ответственность

Coal требует Energy + Item, Lava — Energy + Fluid. Координация нескольких контуров — реальная общая обязанность, поэтому вводится узкая общая база вместо дублирования hooks в генераторе, специализированного общего менеджера, DI/event bus или универсальных generic-ресурсных компонентов.

```text
BlockEntity
└── AbstractMachineBlockEntity
    ├── AbstractEnergyMachineBlockEntity
    │   ├── AbstractGeneratorBlockEntity
    │   │   ├── CoalGeneratorBlockEntity (Energy + Item)
    │   │   ├── LavaGeneratorBlockEntity (Energy + Fluid, позднее)
    │   │   └── будущая мультиблочная специализация Generator
    │   ├── будущий AbstractConsumerBlockEntity
    │   │   └── будущая мультиблочная специализация Consumer
    │   └── будущий AbstractStorageBlockEntity
    │       └── будущая мультиблочная специализация Storage
    └── будущие машины без FE
```

Функциональные и мультиблочные специализации из AS-MACHINE-023/026/027 сохраняются как направление, рабочие имена будущих классов не являются требованием создавать пустые классы сейчас.

**AbstractMachineBlockEntity** не знает о ресурсах, редстоуне, рецептах, GUI, тиках и моделях. Владеет общим lifecycle, регистрацией участников, ориентацией и координацией инвалидации. FE-база владеет общим FE-контуром; генератор — производством, исходящим контуром и редстоуном. Специфические ресурсы принадлежат конкретной машине/соответствующему уровню.

Это уточняет AS-MACHINE-023/024 в части владельца lifecycle, FE-портов и привязок; не отменяет производство, топливную Strategy, модель хэтчей или опциональный редстоун (025/026/028). При интеграции старую иерархию этапа 9 описывать как текущую реализацию до миграции, а не альтернативную целевую архитектуру.

## A.3.2. Контракт участника runtime

Пакет `common.machine.lifecycle`.

```java
public enum MachineRuntimeState {
    CLOSED, OPENING, OPEN, CLOSING
}

public interface MachineRuntimeParticipant {
    void open(@NonNull Consumer<BlockPos> capabilityChanges);
    void close(@NonNull Consumer<BlockPos> capabilityChanges);
    void onFacingChanged(
        @NonNull Direction previousFacing,
        @NonNull Direction currentFacing,
        @NonNull Consumer<BlockPos> capabilityChanges
    );
}
```

Участник получает сборщик затронутых позиций, не публикует lifecycle-инвалидацию самостоятельно. Порядок регистрации определяет порядок открытия, обратный — закрытие. Регистрация после инициализации зависимостей в конструкторах, без обращения к миру, открытия runtime и виртуальных hooks. Состав неизменен с первого onLoad, в том числе клиентского/неудачного. Дубликат — по идентичности объекта (`==`), не equals.

## A.3.3. Контракт AbstractMachineBlockEntity

Пакет `common.machine.blockentity`. Сигнатуры — спецификация, не компилируемая реализация.

```java
protected AbstractMachineBlockEntity(
    BlockEntityType<?> type, BlockPos pos, BlockState blockState
);
protected final void registerRuntimeParticipant(@NonNull MachineRuntimeParticipant participant);
protected final boolean hasServerContext();
protected final boolean isMachineRuntimeOpen();
protected final @NonNull MachineRuntimeState getMachineRuntimeState();
protected final @NonNull Direction getFacing();
protected void validateRuntimeDependencies();

public final void onLoad();
public final void setRemoved();
public final void onChunkUnloaded();
public final void setBlockState(@NonNull BlockState blockState);
```

Внутреннее состояние:

- `runtimeState = CLOSED`.
- `private final List<MachineRuntimeParticipant> runtimeParticipants` (`ArrayList`).
- `participantRegistrationClosed = false`.
- `lifecycleOperationInProgress`, `runtimeReopenBlocked`, `facingSynchronizationInProgress` — внутренние флаги, не дополнительные состояния enum.

Null участника — NPE, дубликат или поздняя регистрация — ISE. Нет setters состояния. `hasServerContext = level instanceof ServerLevel && !isRemoved()`. `isMachineRuntimeOpen` — OPEN + серверный контекст + отсутствие согласования ориентации. `getFacing()` читает HORIZONTAL_FACING, иначе NORTH; поддержку вертикальной ориентации не добавляем. `validateRuntimeDependencies()` по умолчанию пуст; наследники вызывают super, не меняют мир/ресурсы и не открывают контуры. Обязательные зависимости проверяются даже без серверного контекста (сохранить регрессию отсутствующего GenerationProcess).

## A.3.4. Открытие, закрытие, исключения

### Открытие

`onLoad()`:

1. `super.onLoad()`.
2. Закрыть дальнейшую регистрацию и проверить обязательные зависимости.
3. Проверить серверный контекст и состояние. Клиент/отсутствие серверного контекста runtime не открывают. Повторный onLoad открытой машины не пересоздаёт контуры. Пустой список допустим.
4. Установить OPENING, последовательно вызвать open у участников в порядке регистрации, собирая позиции.
5. После подготовки всех участников установить OPEN.
6. Только после этого опубликовать объединённые инвалидации.

До открытия всех участников внешний доступ запрещён. При ошибке open закрыть частично открытого участника и всех ранее открытых в обратном порядке; не трогать ещё не начатых. При ошибке публикации после открытия — аварийное закрытие всех.

### Закрытие

- CLOSING сразу закрывает внешний допуск. Участники закрываются в обратном порядке; cleanup продолжается при исключении любого участника.
- Сохранить первичное исключение, остальные добавить через `addSuppressed` (не добавлять исключение к самому себе). Объединить позиции открытия/закрытия и попытаться опубликовать отзыв. Итоговое состояние CLOSED даже при ошибке.
- `runtimeReopenBlocked` запрещает повторное открытие того же экземпляра после неуспешной очистки. Новый экземпляр независим. При успешной очистке разрешено штатное повторное открытие, но не автоматический retry.
- `lifecycleOperationInProgress` запрещает рекурсивный синхронный вход в open/close/rotation/регистрацию; снимается после операции.
- `setRemoved()`/`onChunkUnloaded()` закрывают контуры до соответствующего super callback. Super должен быть вызван даже при ошибке; дополнительные исключения не теряются.
- Повторное закрытие идемпотентно; не сбрасывать FE, предметы, жидкости, оплаченный цикл и настройки. Окончательно отозванная физическая привязка никогда не оживает.

## A.3.5. Поворот и централизованная инвалидация

- `setBlockState`: проверить аргумент и отсутствие reentry, запомнить FACING, вызвать super, прочитать новый FACING. При неизменном направлении или CLOSED не синхронизировать контуры; новая ориентация учитывается при следующем открытии.
- При OPEN временно установить `facingSynchronizationInProgress`. Состояние остаётся OPEN, но внешний допуск закрыт. В порядке регистрации вызвать onFacingChanged, собрать позиции, снять флаг до внешней публикации. Все контуры согласованы прежде инвалидации. Сторонние запросы/уведомления внутри согласования не поддерживаются.
- Не перезапускать runtime, не менять ID, режимы, ресурсы. Сравнивать WorldPortPoint по позиции и outwardFace. Неизменившиеся привязки (например, TOP/BOTTOM при горизонтальном повороте) сохранять; переместившиеся окончательно отзывать, даже если отключены.
- Снимок предоставляемых точек: появление/исчезновение — соответствующая позиция; перенос — старая и новая; смена грани на том же блоке — одна позиция; неизменная точка — нет инвалидации, кроме явной замены endpoint. У отключённого перемещённого порта без предоставления capability инвалидация не нужна.
- Централизованная инвалидация NeoForge по BlockPos, а не типу ресурса: LinkedHashSet, детерминированный порядок, `immutable()` при захвате; пустой набор/нет мира/клиент — no-op; не грузить чанки, пропускать незагруженные позиции. Доступна и в CLOSED. Попытаться обработать все позиции даже при ошибке, накопить suppressed.
- При ошибке согласования или публикации при повороте аварийно закрыть все контуры в обратном порядке, объединить позиции поворота/закрытия, попытаться инвалидировать, пробросить первичную ошибку, не откатывать BlockState и не открывать автоматически. При неуспешной очистке запретить reopen.
- Не инвалидировать только из-за изменения FE, количества топлива/предметов, burn time, визуального состояния, редстоуна, того же режима или неизменной физической доступности.
- Политика инвалидации Item INPUT↔SERVICE (видимость/индексы/чтения) открыта. Точное имя/видимость helper общей инвалидации для обычных ресурсных событий согласовать при реализации, алгоритм не дублировать. Реальные callbacks NeoForge проверить GameTest.

## A.3.6. Адаптация энергетической инфраструктуры

### A.3.6.1. Владение и перенос ответственности

Не переписывать алгоритмы EnergyComponent, OutputFactory, контроллеров, dispatcher, tracker, budget, distributor, Push, логического/физического handler, rules/policy/topology, FuelCycle и RedstoneController. Общая FE-база наследует AbstractMachineBlockEntity и владеет общими портами и приватным вложенным нестатическим `EnergyRuntimeParticipant`. Это не отдельный универсальный менеджер и не участник генератора. Регистрировать даже для машины без портов.

### A.3.6.2. Конструирование и bind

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

Capacity-only конструктор делегирует с FIXED пустыми rules и пустой topology. Поля: final energy, energyPortRules, energyPortTopology, energyPortPolicy; nullable final energyPortConfiguration; nullable Map<EnergyPortId, EnergyPortHandler> energyPortHandlers; final map energyEndpointBindings; map exposedEnergyPorts (изначально пустой); boolean energyRuntimePrepared = false.

- Множества ID rules/topology должны совпадать. CONFIGURABLE на уровне владельца обязан разрешать DISABLED каждому порту (не менять EnergyPortRules/PolicyFactory); FIXED допускает любой одиночный режим. Это необходимо для безопасного восстановления.
- Политика создаётся один раз; bind один раз после создания зависимых контроллеров, без мира, открытия или уведомлений.
- Карта логических обработчиков неизменяема, один policy и один operations для всех. null — порты объявлены, но не связаны; пустая карта — нет портов (bind запрещён); непустая — связаны. Null operations отклоняется, повторный bind — ISE.
- `validateRuntimeDependencies` проверяет bind. Генератор вызывает super и requireGenerationProcess; конкретная машина регистрирует Item после Energy.
- GeneratorConfiguration сохраняет запрет INPUT. Общую EnergyMachineConfiguration не вводим. Согласованность допустимых режимов и реально подключённых контроллеров — обязанность специализированной сборки; EnergyPortOperations не расширяем.

### A.3.6.3. API и распределение обязанностей

В FE-базу переносятся (с сохранением действующих публичных сигнатур и семантики):

- Public final: `getStoredEnergy`, `getEnergyCapacity`, `getEnergyPortMode`, `changeEnergyPortMode`, `getEnergyHandlerForSide`, `getEnergyHandlerAt`.
- Protected final: `getEnergyComponent`, `getEnergyPortPolicy`, `getEnergyPortRules`, `getEnergyPortTopology`, `isEnergyRuntimeReady`, `getCurrentGameTime`, `resolveEnergyPort`, `onEnergyPortAvailabilityChanged`, `onEnergyPortEndpointChanged`, `bindEnergyPortOperations`.
- Protected hooks: `onEnergyChanged()`, `isStructureReady()` (true), `isEnergyPortPhysicallyAvailable(EnergyPortPoint)` (ZERO offset), `onEnergyPortConfigurationChanged(EnergyPortId)`, `synchronizeEnergyTransferPorts()` (no-op), `validateRuntimeDependencies()`.
- Private: `EnergyEndpointBinding`, `EnergyRuntimeParticipant`, `createEnergyPortHandlers`, `isEnergyPortAvailable`, `isEnergyPortExposed`, `isEnergyEndpointValid`, `getOrCreateEnergyEndpointHandler`, `revokeMovedEnergyEndpointBindings`, `collectExposedEnergyPorts`, `collectChangedEnergyPortPositions`, `synchronizeExposedEnergyPorts`, `handleEnergyChanged`, `handleEnergyPortConfigurationChanged`, `saveEnergyPorts`, `loadEnergyPorts`. Точные сигнатуры сверять с исходником при переносе.

Nullable side/handler, unknown mode DISABLED, null pos запрещён. getCurrentGameTime и внешние изменения требуют готовности. Карты и mutable configuration не раскрывать.

В Generator остаются GeneratorConfiguration, distribution, outputBudget, transferTracker, outputController, pushTransfer, generationProcess, currentProductionRate, redstoneController. Его `synchronizeEnergyTransferPorts()` вызывает `outputController.refreshAvailablePorts()` без передачи и без требования OPEN. Генератор сохраняет serverTick, bindGenerationProcess, requireGenerationProcess, производство, поиск соседей/Push и редстоун API/hooks; общую FE-часть не дублирует. isStructureReady пока переносится в FE-базу, дальнейшее обобщение структуры — отдельно.

### A.3.6.4. Подготовка vs внешний допуск

`private isEnergyRuntimePrepared() = prepared + hasServerContext`; `protected final isEnergyRuntimeReady() = prepared + isMachineRuntimeOpen`.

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

- open: prepared=true, synchronizeEnergyTransferPorts(), synchronizeExposedEnergyPorts(emptySet, collector); без передачи и внешней публикации.
- close: prepared=false; сообщить старые exposed positions, очистить bindings и snapshot, sync transfer ports (пустой список). Продолжать очистку даже если один шаг бросает; передать первичное/suppressed координатору. Не пересоздавать FE, логические обработчики, контроллеры, процесс/бюджет; распределитель может удалить историю недоступных портов.
- rotation: revokeMovedEnergyEndpointBindings, sync transfer, sync snapshot с collector; prepared сохраняется. BlockState уже обновлён.
- private `synchronizeExposedEnergyPorts(Set<BlockPos> additionalPositions, Consumer<BlockPos> capabilityChanges)`: вычислить новый snapshot, собрать различия и дополнительные позиции, сообщить collector, сохранить snapshot. Обход по rules, старая затем новая точка. Обычные события используют локальный сборщик и общую инвалидацию, не lifecycle-публикацию. Согласование при open/close/rotation/фактической смене режима/доступности/endpoint replacement, не при чтении, NBT или одинаковом режиме.

Физические обработчики:

- `isEnergyPortExposed = policy.allowsInsert || policy.allowsExtract`, не только extract. `getEnergyHandlerAt` проверяет ready, side, топологию, exposed; возвращает только физический endpoint, не логический handler.
- Одинаковая физическая привязка — стабильный handler. INPUT↔OUTPUT не инвалидирует и не отзывает при неизменном предоставлении. ENABLE↔DISABLED инвалидирует предоставление, но сохраняет привязку. Временная недоступность может восстановиться; перенос, replacement, закрытие отзывают навсегда.
- Endpoint проверяет ready, идентичность binding в карте, сервер, загруженный чанк, идентичность BE и текущую WorldPortPoint; живая policy при insert/extract. Физически действительный временно отключённый handler может читать amount/capacity, операции запрещены. Старый handler после закрытия или поворота назад не оживает. Никакого force-load.

### A.3.6.5. Сериализация

AbstractMachineBlockEntity не сохраняет lifecycle. FE-база владеет:

```text
energy
└── stored_energy: long
energy_ports
└── <port_id>: string  (только CONFIGURABLE)
```

Generator сохраняет `redstone_control_mode` и `generation_process` для PersistentGenerationProcess; топливная Strategy сохраняет `fuel_cycle/remaining_ticks`, `fuel_cycle/total_ticks` внутри generation_process. Портовый формат переносится без изменений; прежний EnergyPortConfigurationSerializer с другим форматом `astralspace_energy_ports` не переиспользуем/не удаляем сейчас. Пустая CONFIGURABLE — без записей портов. FIXED не пишет и игнорирует секцию портов.

- FE: strict LongTag, default 0, clamp 0..capacity, silent.
- Порты: каждый restore начинает с полной новой карты defaultModes; отсутствующий ключ оставляет default; неверная строка/тип/запрещённый режим → DISABLED; неправильный тип секции → все DISABLED; неизвестный ID игнорируется. Case-sensitive, без trim/ordinal.
- Тихий restoreModes без dirty/callback/world/refresh/invalidation/open. `requireGenerationProcess` до super save/load (после проверки null), чтобы ошибка обязательной зависимости не меняла сохранение/восстановление частично.
- Не сериализовать runtime, bindings/snapshots, бюджеты, историю, статистику, rules/topology/capacity. NBT-восстановление предполагается CLOSED, горячее внешнее восстановление не поддерживается; не вводить жёсткий guard loadAdditional до проверки реальных Minecraft/update путей. Сохранение при OPEN допустимо вне незавершённых ресурсных транзакций; эти границы требуют интеграционной проверки.

## A.3.7. Матрица тестирования lifecycle

[Полный список сценариев A.3/A.4 в PR №8](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md). Новых тестов ещё нет. Идентификаторы проектных сценариев и точное деление на Unit/GameTest в восстановленной матрице допускают уточнение при написании; не выдавать число ID за число методов или успешных запусков.

| Группа | Число сценариев в сохранённой матрице |
|---|---:|
| M-U | 10 |
| M-L | 13 |
| M-E | 16 |
| M-R | 8 |
| M-C | 15 |
| M-F | 15 |
| E-U | 13 |
| E-B | 10 |
| E-L | 12 |
| E-P | 19 |
| E-H | 13 |
| E-N | 20 |
| MR-G | 20 |

Фикстуры TestMachine, RecordingRuntimeParticipant, FailingRuntimeParticipant, TestEnergyMachine, TestMultiResourceMachine (реальный Energy и минимальный тестовый Item participant, не будущая полноценная Item-подсистема). Проверить регистрацию, открытие/закрытие, исключения/suppressed, reentry, поворот, общую инвалидацию, подготовку против допуска, физические привязки, NBT и взаимодействие двух участников. Реальные super callbacks, удаление/замена/выгрузка/загрузка и клиент/no level — отдельные GameTest. Сохранить проверку отсутствующего GenerationProcess даже без мира. Не использовать reflection или production hooks исключительно ради тестов.

Обязательная целевая регрессия существующих тестов: 80 unit + 88 GameTest базового генератора + 34 unit энергетической базы = **202 исторических сценария**, затем полная регрессия проекта. Не удалять и не упрощать действующие проверки, при необходимости адаптировать fixtures. Это будущая проверка после рефакторинга, не новый подтверждённый результат.

---

# A.4. Идентификаторы, режимы, правила и политики Item-портов

Пакет `common.item.port`. Девять компонентов. API согласованы по сохранённому контракту PR №8; реализация впереди. Java-фрагменты ниже — сигнатуры, не готовые тела методов. `@NonNull`, `@Nullable`, `@Unmodifiable`, `@Contract` обозначают согласованные контракты. NPE = NullPointerException, IAE = IllegalArgumentException, ISE = IllegalStateException.

## A.4.1. ItemPortId и ItemPortMode

```java
public record ItemPortId(String value) {}

public enum ItemPortMode {
    INPUT, OUTPUT, DISABLED, SERVICE;
    public boolean allowsInsert();
    public boolean allowsExtract();
}
```

ID по аналогии с EnergyPortId/FluidPortId: null → NPE; isBlank или неравенство strip → IAE. Не нормализовать: регистр и внутренние пробелы сохраняются; равенство/hashCode по строке внутри собственного типа. Уникальность — ответственность rules/routing/topology; не мировая позиция, грань или режим. `machine_name.port_name` — соглашение, не валидация. Строки Energy и Item могут совпадать, типы и NBT-секции независимы.

| Режим | allowsInsert | allowsExtract | Маршрут |
|---|---|---|---|
| INPUT | true | false | Разрешённые входные слоты |
| OUTPUT | false | true | Выходные слоты |
| DISABLED | false | false | Нет |
| SERVICE | false | true | Явно разрешённые входные слоты |

Ровно один режим на порт. Нет BOTH/ABSENT; конструктивное отсутствие не DISABLED. SERVICE пассивный, не обычный OUTPUT и не извлечение уже оплаченного ресурса. Дополнительные enum-методы не нужны. NBT — точное name()/valueOf(), GUI — явный MachinePortDataCodec, ordinal не формат. Числовые Item-коды ещё не утверждены.

## A.4.2. ItemPortRule и ItemPortRules

```java
public record ItemPortRule(
    @NonNull ItemPortId portId,
    @NonNull ItemPortMode defaultMode,
    @NonNull Set<ItemPortMode> allowedModes
) {
    public boolean allowsMode(@NonNull ItemPortMode mode);
}

public record ItemPortRules(
    @NonNull ConfigurationType configurationType,
    @NonNull List<ItemPortRule> rules
) {
    public enum ConfigurationType { FIXED, CONFIGURABLE }
    public @NonNull @Unmodifiable List<ItemPortId> portIds();
    public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> defaultModes();
    public @NonNull @Unmodifiable Map<ItemPortId, Set<ItemPortMode>> allowedModes();
}
```

ItemPortRule: null аргументы/элементы → NPE; пустой allowedModes и default вне набора → IAE; Set.copyOf. allowsMode только membership, null NPE.

ItemPortRules: List.copyOf, уникальные ID по equals (дубликат IAE), порядок rules/portIds сохраняется, все включая DISABLED, карты без гарантии порядка. Результаты неизменяемые, вложенные sets тоже. Равенство record учитывает значения и порядок списка. FIXED ровно один режим у каждого порта; CONFIGURABLE минимум два. Пустые правила обоих типов допустимы. Смешанный тип на уровне одного контура пока не поддерживается. Не проверять физическую топологию, маршруты и хранилище.

**Важное уточнение:** DISABLED у каждого CONFIGURABLE-порта обязателен на уровне владельца при сборке предметного контура (A.8), НЕ ItemPortRule, ItemPortRules, политики или фабрики. Rules без DISABLED сами по себе допустимы, полноценная машина — нет. Симметрично FE.

## A.4.3. ItemPortPolicy

```java
public interface ItemPortPolicy {
    ItemPortMode getMode(@NonNull ItemPortId portId);
    boolean isAvailable(@NonNull ItemPortId portId);
    boolean canChangeMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode);
    default boolean allowsInsert(@NonNull ItemPortId portId);
    default boolean allowsExtract(@NonNull ItemPortId portId);
}
```

- getMode не зависит от доступности; неизвестный ID → DISABLED; isAvailable/canChangeMode → false. Null всех обязательных аргументов NPE.
- isAvailable независимо от режима (DISABLED может быть физически доступен). canChangeMode независимо от доступности: FIXED всегда false, CONFIGURABLE membership, включая текущий режим.
- Default-методы после проверки ID используют `isAvailable && getMode().allowsInsert/allowsExtract` с коротким замыканием. Политика не мутирует настройки, не передаёт ресурсы, не выбирает маршрут, не владеет миром/runtime/инвалидацией. Проверять динамически при каждой операции, не кешировать разрешения.
- Нет hasPort/allowsService/универсального ResourcePortPolicy. Предикат доступности использует подготовленность Item-runtime, не исключительно OPEN; внешний endpoint проверяет полный допуск по A.3. Точный предикат A.8.

## A.4.4. ItemPortConfiguration

```java
public final class ItemPortConfiguration {
    private final Map<ItemPortId, ItemPortMode> currentModes;
    private final Consumer<ItemPortId> onConfigurationChanged;

    public ItemPortConfiguration(
        @NonNull Map<ItemPortId, ItemPortMode> initialModes,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    );
    public @NonNull ItemPortMode getMode(@NonNull ItemPortId portId);
    @Contract(pure = true)
    public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> snapshot();
    public boolean changeMode(@NonNull ItemPortId portId,
        @NonNull ItemPortMode newMode, @NonNull ItemPortPolicy policy);
    public void restoreModes(@NonNull Map<ItemPortId, ItemPortMode> restoredModes,
        @NonNull ItemPortPolicy policy);
}
```

Конструктор: HashMap из защитной Map.copyOf; пустая карта допустима; null карты, ключа, значения, callback → NPE. Нет внешних эффектов конструктора/чтения. getMode отсутствующего ID → DISABLED без добавления. snapshot независимая неизменяемая копия, не live view. Политика передаётся при изменении, не в конструкторе (избегаем цикла зависимостей).

changeMode:

1. Проверить аргументы.
2. Проверить policy.canChangeMode.
3. Сравнить с текущим. Запрещённый/повторный → false без побочных эффектов.
4. Записать новый режим.
5. Синхронно вызвать адресный callback ровно один раз после записи, затем true.

При исключении callback проброс, режим остаётся записан, автоматический откат/повтор отсутствуют. Обработка несогласованности инфраструктуры — владелец, A.8. Недоступность не запрещает допустимое изменение на уровне конфигурации (владелец проверяет runtime). Известный политике, но отсутствующий в карте ID можно добавить; установка ему DISABLED — no-op. Неизвестный политике ID отклоняется.

restoreModes:

- Предварительная Map.copyOf всей карты (null отклоняется до изменений).
- Применить допустимые записи, игнорировать неизвестные/запрещённые, сохранить остальные (частичное обновление, пустая карта no-op); может явно добавить DISABLED.
- Без callback, NBT, dirty, мира, lifecycle; исключение политики пробрасывается, общая атомарность всех записей при таком исключении не обещается.
- Владелец NBT каждый раз формирует полную карту с defaults, повреждённые/запрещённые заменяет DISABLED.
- Не добавлять setMode/reset/clear/remove/serialize/deserialize и конкурентные коллекции; последовательный игровой поток, сетевой владелец обеспечивает контекст.

## A.4.5. FixedItemPortPolicy и ConfigurableItemPortPolicy

```java
public final class FixedItemPortPolicy implements ItemPortPolicy {
    private final Map<ItemPortId, ItemPortMode> modes;
    private final Predicate<ItemPortId> availability;
    public FixedItemPortPolicy(@NonNull Map<ItemPortId, ItemPortMode> modes,
        @NonNull Predicate<ItemPortId> availability);
    // overrides getMode, isAvailable, canChangeMode
}

public final class ConfigurableItemPortPolicy implements ItemPortPolicy {
    private final Map<ItemPortId, Set<ItemPortMode>> allowedModes;
    private final Function<ItemPortId, ItemPortMode> modeProvider;
    private final Predicate<ItemPortId> availability;
    public ConfigurableItemPortPolicy(
        @NonNull Map<ItemPortId, Set<ItemPortMode>> allowedModes,
        @NonNull Function<ItemPortId, ItemPortMode> modeProvider,
        @NonNull Predicate<ItemPortId> availability
    );
    // overrides getMode, isAvailable, canChangeMode
}
```

Обе final, без общей абстрактной базы; наследуют default-методы. Защитные неизменяемые карты, для configurable глубокая копия sets. Пустая карта допустима; null аргументы/ключи/значения/элементы NPE; пустой allowedModes set IAE, singleton и набор без DISABLED допустимы у низкоуровневой политики. Конструкторы не вызывают зависимости.

**Fixed:** getMode из modes или DISABLED, не вызывает availability; isAvailable сначала containsKey, затем predicate; canChangeMode после null-check всегда false. Все четыре одиночных режима допустимы.

**Configurable:** getMode сначала ищет allowedModes; неизвестный → DISABLED без вызова provider. Иначе provider динамически; null/недопустимый → эффективный DISABLED даже если сам DISABLED не входит в набор (не меняет конфигурацию и не разрешает change). isAvailable только known + predicate, не provider. canChangeMode только membership, без provider/availability. Неизвестные порты не вызывают внешних зависимостей. Исключения provider/predicate пробрасываются, не заменяются DISABLED/false. Function ограничивает зависимость чтением; не передавать полную mutable configuration.

## A.4.6. ItemPortPolicyFactory

```java
public final class ItemPortPolicyFactory {
    private ItemPortPolicyFactory();

    public record Result(
        @NonNull ItemPortPolicy policy,
        @Nullable ItemPortConfiguration configuration
    ) {}

    public static @NonNull Result create(
        @NonNull ItemPortRules rules,
        @NonNull Predicate<ItemPortId> availability,
        @NonNull Consumer<ItemPortId> onConfigurationChanged
    );
}
```

- Все аргументы обязательны, включая callback для FIXED (можно no-op). Result проверяет non-null policy, не instanceof/соответствие вручную собранной пары.
- FIXED: FixedItemPortPolicy(defaultModes, availability), configuration=null.
- CONFIGURABLE: новая ItemPortConfiguration(defaultModes, callback), ConfigurableItemPortPolicy(allowedModes, configuration::getMode, availability), вернуть именно связанную пару.
- Пустые правила поддерживаются обоих типов (для configurable — пустая конфигурация). Каждый вызов создаёт независимые экземпляры; shared immutable rules допустимы, кеш результата нет.
- Не вызывать callback/availability при создании. Не проверять DISABLED (владелец A.8), не создавать storage/handlers/топологию, не регистрировать участников, не открывать runtime, не читать NBT.

## A.4.7. Тесты

Девять независимых JUnit 5 классов в common/item/port. Матрица проверяет публичный контракт, исключения, иммутабельность, короткое замыкание, отсутствие лишних вызовов зависимостей, адресность/порядок callback, независимость созданных фабрикой экземпляров. Допустимы параметризованные тесты/assertAll; без reflection и искусственных production hooks.

| Компонент | Группа | Сценариев |
|---|---|---:|
| ItemPortId | ID | 12 |
| ItemPortMode | MODE | 7 |
| ItemPortRule | RULE | 17 |
| ItemPortRules | RULES | 30 |
| ItemPortPolicy | POLICY | 8 |
| ItemPortConfiguration | CONFIG | 42 |
| FixedItemPortPolicy | FIXED | 20 |
| ConfigurableItemPortPolicy | CPOL | 29 |
| ItemPortPolicyFactory | FACTORY | 31 |
| **Итого** | | **196** |

В прежнем обсуждении ошибочно указано 195; сумма сохранённых групп — 196. Сценарии не обязательно соответствуют одному методу каждый. Полный перечень: [матрица A.3/A.4](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md).

141 существующий тестовый метод энергетических аналогов — обязательная регрессия, затем полная проектная. GameTest физической интеграции и владельца — позднее. Новые Item-классы и тесты не созданы.

---

# 5. Что остаётся после A.4

Рабочая восстановленная последовательность продолжения (точный исторический полный список десяти подэтапов недоступен):

- [x] A.1 — игровой контракт.
- [x] A.2 — общая Item-архитектура.
- [x] A.3 — lifecycle и адаптация FE.
- [x] A.4 — идентификаторы, режимы, правила, политики, конфигурация и фабрика.
- [ ] **A.5 — предметное хранилище и определения слотов.**
- [ ] A.6 — маршрутизация и валидация.
- [ ] A.7 — ItemPortHandler и транзакции.
- [ ] A.8 — физические привязки, capability, Item-runtime, требования владельца (включая DISABLED).
- [ ] A.9 — NBT и интеграция Coal.
- [ ] A.10 — итоговая матрица тестирования.

Не начинать production-реализацию до согласования оставшихся контрактов. При последующей адаптации lifecycle рабочий порядок: enum/interface → coordinator → FE construction → ports → participant → NBT → generator → MR-G → полная регрессия; при необходимости объединять изменения для компиляции. Это последовательность из сохранённого плана, не новый согласованный детальный план реализации.

Остаются открытыми: точные API ItemSlotId/Role/Definition/MachineItemStorage, ресурсные фильтры и вместимость, семантика ItemStacksResourceHandler и root-commit уведомлений, маршрутизация и индексы handler, жизненный цикл Item, инвалидация при INPUT↔SERVICE, обычные ресурсные события и обработка ошибок владельца, Item NBT, числовой codec, новый GUI/сеть Coal, ModelData/preview и визуальная геометрия. Полная физическая выгрузка, перезапуск, сторонние capabilities, реальные мультиблоки и нагрузочные проверки остаются интеграционными задачами.

# 6. Как перенести в реорганизованную документацию

Предложенный порядок переноса (не новые архитектурные решения):

1. A.1 — целевой баланс и игровое поведение в Game Design, миграционные детали в тематических документах/плане; явно отличать 10 000 FE существующего кода от согласованных 40 000 FE.
2. A.2 — общая Item-архитектура в item-system.md, будущие API пометить как предварительные.
3. A.3 — существенное архитектурное решение об общем lifecycle, обновление 023/024/027 и канонической иерархии, технические API в тематической спецификации, NBT и матрица отдельно. Не оставлять старое владение FE-портами генератором как конкурирующую целевую модель.
4. A.4 — точные девять Item-контрактов в технической спецификации и сценарии в матрице. Утверждённое требование DISABLED на уровне владельца не путать с ограничением низкоуровневых правил.
5. Итоговый аудит сохранности договорённостей, статусов, ссылок, плана и регрессий.

**Текущая точка:** A.5 после интеграции A.1–A.4 и итогового аудита. PR №8 не сливать в исходном виде; решения переносить в соответствии с уже согласованными правилами документации. Настоящий файл не изменяет репозиторий.