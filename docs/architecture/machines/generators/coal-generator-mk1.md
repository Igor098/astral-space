# Coal Generator Mk I — техническая спецификация миграции

**Статус:** целевой игровой и технический контракт Coal согласован; интеграционные проверки, конкретные визуальные ресурсы и реализация впереди. Полный исторический фрагмент аудита сохранения недоступен.
**Область:** Coal Generator Mk I; Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21.  
**Источник:** [сохранённый контракт и аудит Coal в PR #8, 9cd0bcf](https://github.com/Igor098/astral-space/blob/9cd0bcfc6568d950b60d207339ebf0f98db9c665/docs/architecture/machines/decisions/AS-MACHINE-031.md) и сохранённые технические спецификации. Номер 031 в источнике — черновой, не новый действующий ADR.  
**Связано:** [игровой дизайн](../../../design/astral_space_game_design_v0_2.md), [023](../decisions/AS-MACHINE-023.md), [024](../decisions/AS-MACHINE-024.md), [025](../decisions/AS-MACHINE-025.md), [020](../decisions/AS-MACHINE-020.md), [028](../decisions/AS-MACHINE-028.md), [генераторная подсистема](generator-system.md).

## Состояние до миграции

Coal использует прежний конкретный BlockEntity, один топливный слот, собственные счётчики горения, прежний FE-контур и BlockState.OUTPUT_*. Фактические характеристики и поведение — [FE-система](../resources/energy/energy-system.md#coal-generator-mk-i--существующее-поведение), [предметное топливо](../resources/item/item-system.md#предметное-топливо-coal-generator), [существующие форматы и сеть](../core/persistence-and-networking.md). Настоящий документ описывает цель, а не утверждает её наличие в Java. Этап 9 завершён; конкретный Coal ещё не перенесён на общую базу. [Общий lifecycle](../core/machine-lifecycle.md), [FE-база](../resources/energy/energy-system.md#целевой-контракт-общей-fe-базы) и самостоятельный Item-контур реализованы отдельно от конкретного Coal.

## Энергетическая конфигурация и производство

Игровой баланс задаёт [главный дизайн-документ](../../../design/astral_space_game_design_v0_2.md). Целевая техническая конфигурация:

```java
new GeneratorEnergySpec(40_000L, 80, 40)
```

Порядок аргументов: ёмкость FE, максимальный вывод FE/t, номинальное производство FE/t. Изменение буфера с 10 000 на 40 000 FE не меняет лимит выдачи или номинальную генерацию. Lava не меняется данным решением.

Использовать общий FULL-TICK-OR-PAUSE и алгоритмы [генератора](generator-system.md#серверный-тик-full-tick-or-pause) и [выходного контура](../resources/energy/energy-output-system.md). При свободном месте меньше 40 FE не записывать частичную порцию, не расходовать оплаченный тик и не накапливать компенсацию за незаписанные FE. Первый Push накопленной FE предшествует попытке производства; второй Push выполняется только после успешной полной порции при наличии бюджета. Push и Pull делят общий OUTPUT-бюджет. Редстоун ограничивает производство, не отдачу уже накопленной FE. Можно отключить все FE-выходы; буфер заполняется до границы полной порции. Неполная запись после подготовки — нарушение инварианта с fail-fast, не штатная пауза и не гарантия отката всего серверного тика.

## Логические порты и топология

| MachineSide | Логический ID | Грань при facing NORTH | Energy default | Item default |
|---|---|---|---|---|
| FRONT | Нет | NORTH | Нет порта | Нет порта |
| BACK | `coal_generator.back` | SOUTH | OUTPUT | DISABLED |
| LEFT | `coal_generator.left` | EAST | DISABLED | DISABLED |
| RIGHT | `coal_generator.right` | WEST | DISABLED | DISABLED |
| TOP | `coal_generator.top` | UP | DISABLED | INPUT |
| BOTTOM | `coal_generator.bottom` | DOWN | DISABLED | DISABLED |

Порядок портов BACK, LEFT, RIGHT, TOP, BOTTOM. Для одноблочной машины все точки имеют offset `BlockPos.ZERO`. LEFT/EAST при NORTH — система координат при взгляде на лицевую панель. При повороте меняются мировые точки, не идентификаторы и не режимы. Energy и Item имеют отдельные типы логических ID даже при одинаковой строке; их правила и конфигурации независимы на одной грани. FRONT конструктивно не содержит портов: отсутствие порта не равно DISABLED.

- FE: CONFIGURABLE, для каждого из пяти портов допустимы только OUTPUT/DISABLED.
- Item: CONFIGURABLE, для каждого из пяти портов допустимы только INPUT/SERVICE/DISABLED; OUTPUT отсутствует в допустимом наборе Coal.
- Все пять предметных портов маршрутизируются к одному топливному слоту: inputSlots и serviceSlots содержат его ID, outputSlots пуст. INPUT — вставка, SERVICE — извлечение только неиспользованного топлива. Маршруты сохраняются и у портов с начальным режимом DISABLED; внешний size() = 1. Уже оплаченный цикл не возвращается в инвентарь.
- Ручная загрузка/выгрузка в GUI независима от настроек внешних портов, но соблюдает фильтр топлива и правила слота.

Предметная интеграция этапа 10 — только пассивная стандартная NeoForge Item capability. Собственные трубы, активный импорт/экспорт, Item Round Robin, сети и сложные рецепты не добавляются. Общая предметная архитектура — [item-system.md](../resources/item/item-system.md#целевая-архитектура-предметной-подсистемы). [Хранилище](../resources/item/item-storage-system.md), [маршрутизация](../resources/item/item-port-system.md#itemportroute), [логический обработчик](../resources/item/item-port-system.md#itemporthandler) (для Coal один стабильный внешний слот на порт), [физический обработчик](../resources/item/item-port-system.md#itemendpointhandler), [топология](../resources/item/item-port-system.md#itemportpoint-и-itemporttopology) и [Item-runtime](../resources/item/item-port-system.md#сборка-владельца-и-item-runtime) реализованы. CoalGeneratorBlockEntity владеет самостоятельным ItemRuntimeParticipant, который собирает хранилище, правила, маршруты и физические привязки; общий WorldPortPoint и MachineRuntimeContext, независимые ресурсные топологии и настройки. Пять Item-портов CONFIGURABLE поддерживают DISABLED, логические обработчики постоянны, физические привязки ленивы. ItemRuntimeParticipant регистрируется после сборки зависимостей и не публикует инвалидацию самостоятельно. Общий Item NBT реализован; конкретная топливная, NBT и клиентская интеграция Coal остаются целевыми.

Регистрация Item capability для конкретного типа BE:

```java
event.registerBlockEntity(
    Capabilities.Item.BLOCK,
    EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
    CoalGeneratorBlockEntity::getItemHandlerForSide
);
```

Методы чтения и изменения режима и выдачи Item-handler делегируют ItemRuntimeParticipant.

## Топливный слот и источник процесса

Один топливный слот принадлежит Coal, не общей энергетической или генераторной базе. Использовать Minecraft `FuelValues`: допускается положительная длительность горения и отсутствие crafting remainder; ведро лавы не принимается. Не вводить отдельную систему топливных рецептов. ID слота `fuel`, роль INPUT, вместимость 64 с учётом максимального размера стака конкретного предмета. Общий API и вместимость — [спецификация хранилища](../resources/item/item-storage-system.md).

Coal после super создаёт и регистрирует itemParticipant, создаёт FuelCycleComponent с dirty callback и FuelCycleGenerationProcess (ссылка this::tryConsumeFuel), однократно вызывает bindGenerationProcess(process). Хранит private final itemParticipant и fuelCycle; экземпляр процесса передаётся базовому владельцу, не создавать второй процесс/счётчики. Конкретный механизм связывает `FuelCycleGenerationProcess` с `FuelCycleComponent` и узким действием `FuelConsumption` по [AS-MACHINE-025](../decisions/AS-MACHINE-025.md). После переноса обязанностей удалить собственные `burnTime/burnDuration`. Не создавать отдельный `CoalFuelSource`; согласованная сигнатура конкретного источника:

```java
private OptionalInt tryConsumeFuel(TransactionContext transaction);
```

Один private int getFuelBurnTime(@NonNull ItemResource resource) возвращает 0 для пустого ресурса, отсутствующего level, crafting remainder или неположительного stack.getBurnTime(null, level.fuelValues()), иначе положительный int. Используется фильтром, фактическим потреблением и расчётом запаса. Фильтр не требует OPEN (клиентское меню имеет отдельное хранилище); источник потребления требует серверный контекст. Не кешировать FuelValues, не ограничивать длительность short. Контракт: проверить серверный контекст, наличие топлива, положительную длительность горения и отсутствие остатка; извлечь ровно один предмет в переданном контексте. При отказе вернуть `OptionalInt.empty()`, при полном успешном извлечении — положительную длительность. Метод не открывает корневую транзакцию, не подтверждает её, не запускает цикл или производство. Списание топлива и старт цикла атомарны в корневой транзакции общего процесса; при отказе подготовки не подтверждать расход. Тик расходуется только после успешной полной FE-выработки. При редстоуне или полном буфере оплаченный цикл сохраняется; следующее топливо расходуется только на следующем допустимом тике после завершения. Правила возврата при разрушении блока отдельно не согласованы.

Изменения хранилища и цикла отмечают dirty по фактическим подтверждённым изменениям; уведомления модели отдельно. Семантика commit/rollback callback определена в [спецификации хранилища](../resources/item/item-storage-system.md#уведомления-об-изменениях); фактическую интеграцию проверить тестами. Не считать текущий callback автоматически доказательством соблюдения root commit.

## Производственное состояние и лицевая панель

Сохранить `CoalGeneratorFrontState` и `calculateTotalBurnTime()` для лицевой панели: `remainingTicks + количество топлива × длительность горения единицы` (long). `LOW_FUEL_THRESHOLD = 8_000L` подтверждён исходным Coal. OFF при остановке, RUNNING_NORMAL при производстве и total >= 8000, RUNNING_LOW_FUEL при производстве и total < 8000. При непригодном топливе считать только remainingTicks, умножение выполнять в long. Поле frontState первоначально OFF; не хранить его в BlockState. `onProductionStateUpdated(producing)` сообщает штатный результат; обновление модели только при фактическом изменении. Не отождествлять оплаченный цикл с текущей выработкой.

## Серверная миграция и границы

- Удалить `BlockState.OUTPUT_*` только после переноса обязанностей; источник истины — BE-owned конфигурация. Сохранить ориентацию. Динамическая модель по Lava; согласованный контракт и границы будущей реализации — в разделе сохранения, GUI, сети и визуализации ниже.
- Не переносить старые FE-поля Coal: tracker, extractionBudget, coordinator, distributionManager, energyComponent, policy, pushTransferOld, outputHandlers, productionRate, redstoneMode. Использовать унаследованный API после адаптации общей базы; не создавать параллельный контур над тем же ресурсом.
- Убрать ежетиковый пересчёт портов, оставить событийное согласование и живые проверки. Статический ticker делегирует `serverTick()`. Для одноблочной машины подходят стандартные structureReady/physical availability.
- Сохранить регистрацию Energy capability и BE type, если сигнатуры не меняются. Старые общие `EnergyTransferCoordinator` / `EnergyPushTransferOld` не удалять до переноса Lava и проверки всех зависимостей.
- Серверный фундамент и границы клиентской интеграции — в разделе сохранения, GUI, сети и визуализации ниже.

<a id="a14-сохранение-gui-сеть-и-визуализация"></a>

## Сохранение, GUI, сеть и визуализация

Согласованный эталон: **новая общая архитектура — серверная логика; существующий Lava Generator — GUI, сеть, клиентская синхронизация и динамическая модель**. Не проектировать заново проверенный GUI/codec без причины.

### Сохранение и проекция мира

Старые миры на неопубликованном этапе не мигрируются. Секции energy/stored_energy, energy_ports, redstone_control_mode, generation_process/fuel_cycle/remaining_ticks и total_ticks, item_ports, item_storage/stacks следуют общим контрактам. Coal хранит front_state строкой enum.name(): OFF, RUNNING_NORMAL, RUNNING_LOW_FUEL; отсутствующий, неверный тип/имя → OFF. Не использовать ordinal или getSerializedName для NBT. В saveAdditional/loadAdditional вызвать super, делегировать весь предметный контур участнику через itemParticipant.save(output) / itemParticipant.load(input), front_state сохранять/восстанавливать тихо. Не открывать runtime, не запускать процесс или уведомления из loadAdditional.

По Lava: getUpdateTag(registries) = saveWithoutMetadata(registries), getUpdatePacket() = ClientboundBlockEntityDataPacket.create(this). onDataPacket сравнивает frontState и набор VisualPort до/после super.onDataPacket(connection,input); при изменении requestModelDataUpdate и на клиенте sendBlockUpdated с Block.UPDATE_CLIENTS. handleUpdateTag после super вызывает requestModelDataUpdate. Использовать полную сериализацию, не отдельный частичный визуальный пакет, клиентский runtime остаётся CLOSED. Не вводить жёсткий общий guard loadAdditional; фактические Minecraft пути проверить интеграционно. ModelData содержит FRONT_STATE и VISUAL_PORTS — проекции, не источники прав передачи. Порты Energy/Item независимы, снимок отражает настроенные активные порты по Lava, не capability-ready (на клиенте runtime закрыт). Для FRONT портов нет; DISABLED не отображается. При фактическом изменении режима соответствующий hook обновляет визуализацию/отправляет Block.UPDATE_CLIENTS, не синхронизирует другой ресурс. При изменении frontState отметить dirty и уведомить клиентов; изменения топлива/FE сами по себе не требуют отправки полной визуальной проекции каждый тик. Точная разметка областей и ресурсы — при реализации.

### Меню и ручные операции

Сохранить ResourceHandlerSlot, координаты и стандартную синхронизацию слота. Серверное меню получает itemParticipant.getStorage() и доверенный setter storage::set; клиентское — отдельный ItemStacksResourceHandler(1), ContainerLevelAccess.NULL, SimpleContainerData(DATA_COUNT). Ручная вставка/извлечение не зависят от режимов внешних портов; вставка/обмен соблюдают фильтр и эффективную вместимость, извлечение не проверяет пригодность. Меню не получает логический или физический capability-handler вместо storage. Индексы: 0 — топливо, [1,28) — основной инвентарь, [28,37) — хотбар. Shift+ЛКМ из 0 в [1,37) с reverse=true, из инвентаря в [0,1) с reverse=false, сохранить штатное обновление исходного слота/onTake и EMPTY при отсутствии переноса. Не создавать отдельный класс слота заранее; проверить ResourceHandlerSlot, moveItemStackTo, доверенный set, полную/частичную загрузку и обмен реальными тестами. Не дублировать содержимое в ContainerData.

### Числовая проекция меню

MachinePortDataCodec: стороны FRONT/BACK/LEFT/RIGHT/TOP/BOTTOM = 0/1/2/3/4/5. Унифицировать Energy с Fluid и Item: null=-1, DISABLED=0, INPUT=1, OUTPUT=2, SERVICE=3 (только Fluid/Item). Изменить encode/decodeEnergy, добавить encode/decodeItem, Fluid без изменений. Неизвестный код → IAE. Отсутствие порта отличается от DISABLED. Это числовой формат меню, не NBT/сетевой codec; старые клиенты не поддерживаются. Обновить тесты и проверить всех потребителей общего кодека, включая Lava, не менять остальную архитектуру Lava сейчас.

ContainerData — 21 поле, значения полного int:

| Индекс | Поле |
|---:|---|
| 0 | ENERGY |
| 1 | BURN_TIME (remainingTicks) |
| 2 | BURN_DURATION (totalTicks) |
| 3 | FRONT_STATE (OFF=0, RUNNING_NORMAL=1, RUNNING_LOW_FUEL=2) |
| 4 | PRODUCTION |
| 5 | TRANSFER |
| 6–11 | ENERGY_PORT_START + encodeSide |
| 12–17 | ITEM_PORT_START + encodeSide |
| 18 | REDSTONE_MODE |
| 19 | REDSTONE_BLOCKED (0/1) |
| 20 | REDSTONE_SIGNAL (0/1) |

DATA_COUNT=21; порт FRONT=-1, отключённый известный порт=0. Серверные значения проецируются из текущих компонентов; FE 0..40000 помещается в int, время горения 0..Integer.MAX_VALUE, производство 0..40, выдача 0..80. Не делить на LOW/HIGH, не вводить универсальный long-codec. NeoForge на закреплённой ревизии [AdvancedContainerSetDataPayload](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/network/payload/AdvancedContainerSetDataPayload.java) кодирует полный int через VAR_INT, [ServerPlayer patch](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/patches/net/minecraft/server/level/ServerPlayer.java.patch) отправляет его при согласованном канале. Цель — штатное модифицированное соединение с NeoForge; доступность канала и передачу 32768, 40000, Integer.MAX_VALUE и -1 проверить в реальном клиентском меню, включая начальное открытие и последующие обновления. Если проверка не подтвердится, вернуться к контракту, не вводить скрытое усечение или запасной codec. Lava LOW/HIGH пока не менять. Существующую проекцию редстоуна сохранить с fallback IGNORE и отдельными флагами; на клиенте использовать серверные значения, не вычислять блокировку из закрытого runtime.

### Сетевые запросы

SetCoalGeneratorPortModePayload(MachineSide side, VisualPortType portType, String modeId) implements CustomPacketPayload, TYPE astralspace:set_coal_generator_port_mode, StreamCodec как Lava: NeoForgeStreamCodecs.enumCodec для side/type, ByteBufCodecs.stringUtf8(32). SetCoalGeneratorPortModeHandler в modules.energy.network; серверный игровой поток по действующей регистрации payload. Проверить ServerPlayer, открытый CoalGeneratorMenu, stillValid, актуальную BE нужного типа через ContainerLevelAccess; ENERGY принимает только disabled/output, ITEM disabled/input/service; FLUID/GAS, неизвестные строки и FRONT отклоняются без мутации. Перевести side в логический ID, делегировать changeEnergyPortMode/changeItemPortMode; политика и ready проверяются участником. Не менять карту напрямую; повтор режима no-op. Сохранить общий RedstoneConfigurableMenu и SetMachineRedstoneModePayload/Handler, делегировать changeRedstoneControlMode. Не создавать клиентскую авторитетную конфигурацию. Удалить ToggleCoalGeneratorOutputPayload/Handler, DATA_OUTPUT_MASK и CoalGeneratorEnergyOutputMapper только после проверки зависимостей.

### GUI, статусы и 3D-превью

GuiSideConfigTab вместо Old, GuiSideConfigData с независимыми Energy и Item entries, FRONT без entries. Режимы — подтверждённые серверные данные, допустимые варианты по Coal. Статусы по приоритету: REDSTONE_DISABLED; BUFFER_FULL при свободном месте <40 FE; RUNNING_NORMAL → RUNNING, RUNNING_LOW_FUEL → LOW_FUEL, OFF → существующий fallback remainingTicks>0 ? RUNNING : NO_FUEL. Fallback — отображение GUI, не доказательство производства. Сохранить отображение запасов и прогресса; арифметика прогресса использует long/достаточную точность без int overflow для полного int длительности.

В мире — динамическая модель по Lava. В GUI — обычная модель с вращением и подсветкой выбранной стороны; текущие режимы показываются в GuiSideConfigTab. Не расширять MachinePreviewRenderState/MachinePreviewRenderer поддержкой ModelData, не передавать дополнительные сетевые данные. Последний null в текущем Lava createPreviewState — selectedSide, не ModelData. Динамические разъёмы/фронт в preview не являются требованием текущей миграции. Удаление прежних GUI-классов, multipart и визуальных ресурсов — после проверки зависимостей; конкретные модели, текстуры, визуальные области при реализации.

Уточнение источника 031: старые DATA_OUTPUT_MASK и CoalGeneratorEnergyOutputMapper удаляются после переноса обязанностей **и проверки зависимостей**; альтернативный codec не вводится. MachinePortDataCodec определяет именно явную числовую проекцию меню, не NBT и не кодирование payload. Данные и права передачи не принадлежат визуальной модели.

Общие утверждённые правила сохранения — [целевой контракт сериализации](../core/persistence-and-networking.md#целевой-контракт-сериализации-общей-машины); существующие форматы и кодирование Lava — [реализованный сетевой контур](../core/persistence-and-networking.md#реализованный-сетевой-контур-coallava); визуальная архитектура — [visual-system.md](../core/visual-system.md). Согласованные контракты не являются реализованными API, ресурсами или результатами тестов.

Реализация использует готовые общий lifecycle, FE и Item-контуры; требуется интеграция конкретного владельца и его проверки. Матрица и план — [test-matrix.md](../test-matrix.md), [implementation-plan.md](../implementation-plan.md).
