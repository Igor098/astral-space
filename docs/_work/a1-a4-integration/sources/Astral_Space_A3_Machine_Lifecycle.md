# Astral Space — A.3. Подробный жизненный цикл машины

**Статус:** согласованный целевой контракт A.3.1–A.3.7; реализация и новые тесты впереди.  
**Платформа:** Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21.  
**Назначение:** самостоятельная спецификация для ревью перед интеграцией A.3 в документацию и последующей реализацией.

## Как читать документ

Первая часть полностью сохраняет раздел A.3 из `Astral_Space_Stage10_A1-A4.md`, без изменения формулировок. Вторая часть — поясняющие пошаговые сценарии, выведенные из того же контракта, а не новые согласованные API или production-код. Item-участник в примерах обозначает будущую интеграцию A.8; его точное устройство пока не утверждено. 

Основание: [сохранённый контракт A.3 в PR №8](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-029.md), [проектная матрица](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/coal-stage10-test-matrix.md) и сводка A.1–A.4. Часть исходной переписки недоступна целиком; при расхождении приоритет у последнего явного согласования. Номер 029 пока только ссылка на черновой источник, не окончательный номер ADR. Текущая Java-реализация этапа 9 ещё не соответствует новой иерархии.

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

# Практическое чтение контракта: пошаговые сценарии

Все схемы ниже иллюстрируют изложенные выше решения. Названия `Energy.open`, `Item.open`, `publish` в схемах — сокращения для вызовов участников и централизованной публикации, а не дополнительные методы публичного API.

## 1. Что означает открытая машина

```text
          успешное открытие всех участников
CLOSED ──→ OPENING ───────────────────────────→ OPEN
  ↑           │                                  │
  │           └── ошибка → аварийное закрытие    │
  │                                              │
  └──────────────── CLOSING ←───────────────────┘
                    закрытие / ошибка
```

Состояние OPEN само по себе недостаточно: нужен действительный серверный контекст, не должно идти согласование поворота. Для FE дополнительно необходим собственный подготовленный контур, действительная физическая привязка, разрешённая операция живой политики и соответствующие ресурсные ограничения.

Пауза производства, полный буфер и редстоун-запрет не являются переходом в CLOSED. Даже остановившийся генератор может отдавать накопленную FE. Готовность мультиблочной структуры — ещё одно отдельное условие; она не заменяет runtime.

## 2. Создание экземпляра и загрузка сохранения

Рассмотрим целевой Coal с двумя участниками. Он ещё не реализован в этом виде.

| Шаг | Владелец | Что происходит | Внешний доступ |
|---|---|---|---|
| 1 | AbstractMachineBlockEntity | Создаёт список участников, CLOSED | Закрыт |
| 2 | AbstractEnergyMachineBlockEntity | Создаёт постоянные FE-компоненты и регистрирует Energy-участника | Закрыт |
| 3 | AbstractGeneratorBlockEntity | Создаёт выходной контур и связывает EnergyPortOperations | Закрыт |
| 4 | CoalGeneratorBlockEntity | Создаёт конкретный процесс и предметную подсистему, регистрирует Item после Energy | Закрыт |
| 5 | save/load владельцев | При восстановлении читает сохранённые FE, настройки и топливный цикл; предметное сохранение детализируется в A.9 | Закрыт |
| 6 | Minecraft/NeoForge | Вызывает onLoad | Закрыт до завершения подготовки |

Конструктор не ищет соседей, не передаёт ресурсы и не открывает runtime. При создании нового блока NBT-восстановление не является обязательным этапом. При загрузке существующего экземпляра предполагается тихое восстановление в закрытом состоянии, а не попытка открыть контуры из loadAdditional.

## 3. Штатный onLoad: Energy + Item

```text
Minecraft / NeoForge
  → AbstractMachineBlockEntity.onLoad()
      → super.onLoad()
      → закрыть регистрацию участников
      → validateRuntimeDependencies()
      → проверить серверный контекст и состояние
      → OPENING
      → Energy.open(collector)
          → energyRuntimePrepared = true
          → synchronizeEnergyTransferPorts()
          → synchronizeExposedEnergyPorts(..., collector)
      → Item.open(collector)    [будущий участник]
      → OPEN
      → публикация объединённых позиций
```

Валидация обязательных зависимостей выполняется даже на клиенте: отсутствие GenerationProcess остаётся ошибкой сборки машины. Клиентский onLoad не открывает ресурсный runtime. Повторный штатный onLoad уже открытого экземпляра не создаёт новые постоянные компоненты и не выполняет передачу.

Зачем Energy может быть prepared раньше OPEN? Выходному контроллеру уже нужно получить список разрешённых выходов и подготовить распределитель. Если политика будет требовать только OPEN, на стадии OPENING она получит пустой список и не сможет подготовить правильный снимок. Поэтому внутреннее согласование опирается на prepared, а внешний endpoint — на ready.

| Момент | MachineRuntimeState | Energy prepared | Energy ready |
|---|---|---:|---:|
| До открытия | CLOSED | false | false |
| После Energy.open, до Item.open | OPENING | true | false |
| После всех участников | OPEN | true | true |

Здесь предполагается действующий серверный контекст. Не предоставлять внешнюю capability только потому, что один контур уже подготовлен. Инвалидация публикуется после подготовки всех контуров, чтобы повторный запрос не увидел наполовину открытый механизм.

## 4. Работа уже открытой машины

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

Это обзор этапа 9, сохраняемого при переносе ответственности, а не новый алгоритм производства. Первый и второй Push делят бюджет с Pull. Если производство приостановлено, оплаченный цикл не уменьшается; это не закрывает runtime. Неполная запись после подготовки остаётся исключительным нарушением инварианта, а не обычной паузой.

## 5. Как работает запрос внешнего FE-handler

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

Это FE-контракт. Для будущего Item INPUT↔SERVICE правила индексов, чтения и инвалидации ещё предстоит согласовать. Coal не поддерживает INPUT для FE.

## 6. Поворот открытого Coal: NORTH → EAST

```text
setBlockState(newState)
  → проверить аргумент и reentry
  → запомнить старый facing
  → super.setBlockState(newState)
  → сравнить facing
  → facingSynchronizationInProgress = true
  → Energy.onFacingChanged(old, new, collector)
      → отозвать перемещённые привязки
      → согласовать доступные выходы и снимок
  → Item.onFacingChanged(old, new, collector)  [будущий участник]
  → facingSynchronizationInProgress = false
  → публикация объединённых позиций
```

Состояние остаётся OPEN, но в середине согласования `isMachineRuntimeOpen()` возвращает false. Оба контура видят новый BlockState и готовятся до внешней публикации. Режимы не перемещаются между логическими ID: BACK остаётся BACK, TOP остаётся TOP.

Для всех точек Coal с ZERO offset мировая позиция самого блока не меняется. Меняется внешняя грань горизонтальных портов: BACK из SOUTH становится WEST; TOP остаётся UP. Поэтому старый BACK-handler отзывается, а действительная неизменившаяся TOP-привязка может быть сохранена. Изменение outwardFace на той же позиции считается изменением точки, но NeoForge-инвалидация для позиции нужна один раз. При последующем обратном повороте старая отозванная ссылка не оживает.

Если меняется лишь несвязанное свойство BlockState или машина CLOSED, синхронизация ориентации не выполняется; при следующем открытии будет использован актуальный facing.

## 7. Централизованная инвалидация

Участники не вызывают NeoForge-инвалидацию каждый самостоятельно при общем событии. Они сообщают позиции через `Consumer<BlockPos>`. Общая база собирает неизменяемые копии позиций в LinkedHashSet, сохраняет порядок и устраняет повторы.

Пример: при повороте Energy сообщил позицию P и Item сообщил ту же P. После подготовки обоих участников P публикуется один раз. Если хэтч переместился с P на Q, сообщаются обе затронутые позиции при изменившемся предоставлении. Незагруженные позиции пропускаются без принудительной загрузки. Ошибка при публикации одной позиции не должна остановить попытки по остальным.

Нельзя использовать инвалидацию как замену проверке физической ссылки. Она обновляет кеш поиска, но не уничтожает автоматически объект, уже сохранённый соседним модом.

## 8. Штатная выгрузка и последующая загрузка

```text
onChunkUnloaded() / setRemoved()
  → CLOSING: внешний доступ немедленно закрыт
  → Item.close(collector)    [будущий участник]
  → Energy.close(collector)
      → prepared = false
      → сообщить прежние предоставляемые позиции
      → очистить физические bindings и exposed snapshot
      → согласовать пустой набор доступных выходов
  → CLOSED; публикация отзыва
  → соответствующий super callback
```

Схема показывает штатную последовательность; super должен выполниться и при ошибке очистки. Повторное закрытие не должно повторно уничтожать данные. Не сбрасываются FE, предметы, жидкости, настройки или оплаченные тики топлива. При повторном штатном открытии того же экземпляра постоянные компоненты переиспользуются; отозванные физические привязки не переиспользуются. При загрузке нового экземпляра постоянное состояние восстанавливается из NBT, а runtime и bindings создаются заново. История распределителя может быть удалена при исключении доступных портов; не обещать сохранение истории через выгрузку.

## 9. Ошибка открытия второго участника

```text
OPENING
  → Energy.open: успешно
  → Item.open: исключение E1
  → CLOSING
  → Item.close: попытка очистить даже частично открытый Item
  → Energy.close: попытка очистить уже открытый Energy
  → попытка публикации объединённых позиций
  → CLOSED
  → пробросить E1 (дополнительные ошибки — suppressed)
```

Нельзя оставлять Energy открытым только потому, что он подготовился успешно. Не начавшиеся участники не закрываются. Если очистка завершилась успешно, следующее штатное открытие возможно; автоматический retry не производится. Если очистка неуспешна, runtimeReopenBlocked блокирует повторное открытие этого экземпляра. Новая BE не наследует данный временный флаг. Первичная ошибка сохраняется, дополнительные ошибки не заменяют её; self-suppression не допускается.

Если ошибка возникла уже при публикации после полного открытия, закрываются все участники. При ошибке поворота применяется аварийное закрытие всех контуров; старый BlockState не восстанавливается автоматически. Эти правила описывают безопасное прекращение доступа, не откат произвольных изменений ресурсов.

## 10. Что именно остаётся проверить

- Реальный порядок callbacks NeoForge, выгрузка и загрузка чанков, перезапуск, повторный вход через синхронные уведомления.
- Точное устройство Item-участника, допуск внешних операций, индексы, режимы, физические привязки и инвалидация при смене маршрута — A.5–A.9.
- Имя и видимость общего helper инвалидации обычных ресурсных событий. Не придумывать новый обязательный API ради этой поясняющей схемы.
- Границы NBT и клиентских update-путей; горячее внешнее восстановление работающего сервера не поддерживается.
- Ошибки обычного ресурсного изменения, уже начатая транзакция при изменении доступности и фактические границы внешних эффектов требуют отдельного согласования, где это ещё открыто.
- Повторить 202 исторических сценария общей FE-базы и генератора, затем полную регрессию. Новые проверки A.3 — по сохранённой матрице; они пока не реализованы.

Эти пояснения не являются новым этапом согласования и не меняют исходный A.3. Репозиторий не изменён.