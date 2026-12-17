# Coal Generator Mk I — техническая спецификация

**Статус:** серверная и клиентская реализация завершена; интеграционные и ресурсные регрессии пройдены. Границы проверки приведены ниже.  
**Область:** Coal Generator Mk I; Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21.  
**Источник:** `modules/energy/blockentities/CoalGeneratorBlockEntity.java`, `modules/energy/blocks/CoalGeneratorBlock.java`, `modules/energy/menus/CoalGeneratorMenu.java`, `modules/energy/client/screens/CoalGeneratorScreen.java`, [матрица тестирования](../test-matrix.md).  
**Связано:** [игровой дизайн](../../../design/astral_space_game_design_v0_2.md), [023](../decisions/AS-MACHINE-023.md), [024](../decisions/AS-MACHINE-024.md), [025](../decisions/AS-MACHINE-025.md), [020](../decisions/AS-MACHINE-020.md), [028](../decisions/AS-MACHINE-028.md), [генераторная подсистема](generator-system.md).

<a id="состояние-до-миграции"></a>

## Устройство генератора

CoalGeneratorBlockEntity наследуется от AbstractGeneratorBlockEntity и использует общие [lifecycle](../core/machine-lifecycle.md), [энергетический контур](../resources/energy/energy-system.md#целевой-контракт-общей-fe-базы), [генераторную подсистему](generator-system.md) и самостоятельный [ItemRuntimeParticipant](../resources/item/item-port-system.md#сборка-владельца-и-item-runtime). Конкретный владелец определяет конфигурацию портов, топливный слот, источник топлива, лицевую панель и проекции для меню и модели. Энергетический участник регистрируется базой, предметный — конкретным владельцем после super.

CoalGeneratorBlock хранит в BlockState горизонтальный FACING (по умолчанию NORTH). Режимы портов и рабочее состояние хранятся в BE. Серверный тикер делегирует работу общей генераторной базе.

## Энергетическая конфигурация и производство

Игровой баланс задаёт [главный дизайн-документ](../../../design/astral_space_game_design_v0_2.md). Техническая конфигурация:

```java
new GeneratorEnergySpec(40_000L, 80, 40)
```

Порядок аргументов: ёмкость FE, максимальный вывод FE/t, номинальное производство FE/t. Ёмкость 40 000 FE, лимит выдачи 80 FE/t, производство 40 FE/t.

Применяется общий FULL-TICK-OR-PAUSE по контрактам [генератора](generator-system.md#серверный-тик-full-tick-or-pause) и [выходного контура](../resources/energy/energy-output-system.md). При свободном месте меньше 40 FE не записывать частичную порцию, не расходовать оплаченный тик и не накапливать компенсацию за незаписанные FE. Первый Push накопленной FE предшествует попытке производства; второй Push выполняется только после успешной полной порции при наличии бюджета. Push и Pull делят общий OUTPUT-бюджет. Редстоун ограничивает производство, не отдачу уже накопленной FE. Можно отключить все FE-выходы; буфер заполняется до границы полной порции. Неполная запись после подготовки — нарушение инварианта с fail-fast, не штатная пауза и не гарантия отката всего серверного тика.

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

Предметный контур использует пассивную NeoForge Item capability. Активный предметный импорт/экспорт отсутствует. Общие правила — [Item-система](../resources/item/item-system.md#целевая-архитектура-предметной-подсистемы), [Item-порты](../resources/item/item-port-system.md), [FE-порты](../resources/energy/energy-port-system.md). Для обеих ресурсных топологий физически доступны точки с ZERO offset. Предметный endpoint принадлежит владельцу, если worldPos совпадает с позицией его BE; остальные проверки выполняет участник.

При открытии, повороте и смене конфигурации ресурсные изменения публикуются общим [Machine Core](../core/machine-lifecycle.md#machineresourcechanges). Все точки расположены в одном блоке, поэтому при общем lifecycle-событии каждая категория изменений дедуплицируется по его позиции. Адресные hooks изменения режима только обновляют клиентскую визуальную проекцию, не выполняют отдельную инвалидацию или уведомление соседей.

Регистрация capabilities в EnergyCapabilitiesRegistration для конкретного типа BE:

```java
event.registerBlockEntity(
    Capabilities.Energy.BLOCK,
    EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
    CoalGeneratorBlockEntity::getEnergyHandlerForSide
);
event.registerBlockEntity(
    Capabilities.Item.BLOCK,
    EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
    CoalGeneratorBlockEntity::getItemHandlerForSide
);
```

Методы чтения и изменения режима и выдачи Item-handler делегируют ItemRuntimeParticipant.

## Топливный слот и источник процесса

Один топливный слот принадлежит Coal, не общей энергетической или генераторной базе. Используется Minecraft `FuelValues`: допускается положительная длительность горения и отсутствие crafting remainder; ведро лавы не принимается. Не вводить отдельную систему топливных рецептов. ID слота `fuel`, роль INPUT, вместимость 64 с учётом максимального размера стака конкретного предмета. Общий API и вместимость — [спецификация хранилища](../resources/item/item-storage-system.md).

Coal после super создаёт и регистрирует itemParticipant, создаёт FuelCycleComponent с dirty callback и FuelCycleGenerationProcess (ссылка this::tryConsumeFuel), однократно вызывает bindGenerationProcess(process). Хранит private final itemParticipant и fuelCycle; экземпляр процесса передаётся базовому владельцу. Конкретный механизм связывает `FuelCycleGenerationProcess` с `FuelCycleComponent` и узким действием `FuelConsumption` по [AS-MACHINE-025](../decisions/AS-MACHINE-025.md). getBurnTime()/getBurnDuration() делегируют FuelCycleComponent. Сигнатура источника:

```java
private OptionalInt tryConsumeFuel(@NonNull TransactionContext transaction);
```

Один private int getFuelBurnTime(@NonNull ItemResource resource) возвращает 0 для пустого ресурса, отсутствующего level, crafting remainder или неположительного stack.getBurnTime(null, level.fuelValues()), иначе положительный int. Используется фильтром, фактическим потреблением и расчётом запаса. Фильтр не требует OPEN (клиентское меню имеет отдельное хранилище); источник потребления требует серверный контекст. Не кешировать FuelValues, не ограничивать длительность short. Контракт: проверить серверный контекст, наличие топлива, положительную длительность горения и отсутствие остатка; извлечь ровно один предмет в переданном контексте. При отказе вернуть `OptionalInt.empty()`, при полном успешном извлечении — положительную длительность. Метод не открывает корневую транзакцию, не подтверждает её, не запускает цикл или производство. Списание топлива и старт цикла атомарны в корневой транзакции общего процесса; при отказе подготовки не подтверждать расход. Тик расходуется только после успешной полной FE-выработки. При редстоуне или полном буфере оплаченный цикл сохраняется; следующее топливо расходуется только на следующем допустимом тике после завершения. При разрушении блока возвращается только неиспользованное содержимое слота.

Изменения хранилища и цикла отмечают dirty по фактическим подтверждённым изменениям; уведомления модели отдельно. Семантика commit/rollback callback определена в [спецификации хранилища](../resources/item/item-storage-system.md#уведомления-об-изменениях).

### Удаление блока

CoalGeneratorBlockEntity.preRemoveSideEffects(pos, state) вызывает super, проверяет серверный контекст, получает стек из топливного слота через ItemUtil.getStack. Пустой слот не создаёт дроп. Непустой слот очищается через storage.set(FUEL_SLOT, ItemResource.EMPTY, 0) до вызова Containers.dropItemStack в позиции удаляемого блока. Выпадает весь остаток с компонентами независимо от режимов портов. Уже оплаченное топливо не возвращается. Повторный callback не дублирует содержимое. Обычное закрытие runtime и выгрузка чанка не выбрасывают топливо; правила жизненного цикла определены в [Machine Core](../core/machine-lifecycle.md).

## Производственное состояние и лицевая панель

`CoalGeneratorFrontState` определяется по суммарному запасу топлива из `calculateTotalBurnTime()`: `remainingTicks + количество топлива × длительность горения единицы` (long). `LOW_FUEL_THRESHOLD = 8_000L`. OFF при остановке, RUNNING_NORMAL при производстве и total >= 8000, RUNNING_LOW_FUEL при производстве и total < 8000. При непригодном топливе считать только remainingTicks, умножение выполнять в long. Поле frontState первоначально OFF; не хранить его в BlockState. `onProductionStateUpdated(producing)` сообщает штатный результат; обновление модели только при фактическом изменении. Не отождествлять оплаченный цикл с текущей выработкой.

<a id="серверная-миграция-и-границы"></a>

## Серверный контур

FE-буфер, политика портов, бюджет передачи, распределение энергии, статистика, редстоун и производственный тик принадлежат общим базам. Настройки Energy и Item согласуются событийно, без ежетикового пересчёта портов. Конкретный генератор не создаёт параллельный энергетический контур.

<a id="a14-сохранение-gui-сеть-и-визуализация"></a>

## Сохранение, GUI, сеть и визуализация

Сохранение постоянных данных, синхронизация меню и визуальная проекция мира — отдельные контуры по [общим правилам](../core/persistence-and-networking.md).

### Сохранение и проекция мира

Старые миры на неопубликованном этапе не мигрируются. Секции energy/stored_energy, energy_ports, redstone_control_mode, generation_process/fuel_cycle/remaining_ticks и total_ticks, item_ports, item_storage/stacks следуют общим контрактам. Coal хранит front_state строкой enum.name(): OFF, RUNNING_NORMAL, RUNNING_LOW_FUEL; отсутствующий, неверный тип/имя → OFF. Не использовать ordinal или getSerializedName для NBT. В saveAdditional/loadAdditional вызвать super, делегировать весь предметный контур участнику через itemParticipant.save(output) / itemParticipant.load(input), front_state сохранять/восстанавливать тихо. Не открывать runtime, не запускать процесс или уведомления из loadAdditional.

getUpdateTag(registries) возвращает saveWithoutMetadata(registries), getUpdatePacket() — ClientboundBlockEntityDataPacket.create(this). handleUpdateTag после super вызывает requestModelDataUpdate. onDataPacket сравнивает frontState и множество VisualPort до/после super.onDataPacket(connection, input); при различии вызывает requestModelDataUpdate и на клиенте sendBlockUpdated с Block.UPDATE_CLIENTS. Используется полная сериализация; клиентский ресурсный runtime остаётся CLOSED.

ModelData содержит неизменяемые снимки MachineModelProperties.VISUAL_VARIANTS и VISUAL_PORTS. Вариант слота `front`: OFF → `off`, RUNNING_NORMAL → `running`, RUNNING_LOW_FUEL → `low_fuel`. Идентификаторы визуальных портов формируются с префиксом `energy.` или `item.` перед логическим ID. Тип ресурса и логическая сторона сохраняются в VisualPort; настроенные активные порты отображаются независимо от готовности runtime. FRONT отсутствует, DISABLED не отображается. Семантика снимков и модели — [визуальная система](../core/visual-system.md).

При смене режима соответствующий hook вызывает notifyVisualStateChanged() (sendBlockUpdated с Block.UPDATE_CLIENTS на сервере). При изменении frontState также вызывается setChanged(). Изменение количества FE или предметов само по себе не требует обновления модели. Ресурсные уведомления выполняются отдельно общим координатором.

### Меню и ручные операции

Меню использует ResourceHandlerSlot и стандартную синхронизацию слота. Серверное меню получает itemParticipant.getStorage() и доверенный setter storage::set; клиентское — отдельный ItemStacksResourceHandler(1), ContainerLevelAccess.NULL, SimpleContainerData(DATA_COUNT). Ручная вставка/извлечение не зависят от режимов внешних портов; вставка/обмен соблюдают фильтр и эффективную вместимость, извлечение не проверяет пригодность. Меню не получает логический или физический capability-handler вместо storage. Индексы: 0 — топливо, [1,28) — основной инвентарь, [28,37) — хотбар. Shift+ЛКМ из 0 в [1,37) с reverse=true, из инвентаря в [0,1) с reverse=false, штатное обновление исходного слота/onTake; при отсутствии переноса возвращается EMPTY. Не дублировать содержимое в ContainerData.

### Числовая проекция меню

Используется общий MachinePortDataCodec для сторон и режимов Energy/Item. FRONT кодируется как отсутствующий порт (-1), известный DISABLED — 0. Числовые коды не используются в NBT или сетевых запросах изменения режимов.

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

DATA_COUNT=21. Серверные значения проецируются из текущих компонентов: FE 0..40000, время горения 0..Integer.MAX_VALUE, производство 0..40, выдача 0..80. Все значения передаются как int без LOW/HIGH. Режим редстоуна читается с fallback IGNORE и отдельными флагами; клиент использует серверные значения. Полный int-канал NeoForge и его границы описаны в [сетевом контуре](../core/persistence-and-networking.md).

### Сетевые запросы

CoalGeneratorMenu реализует PortConfigurableMenu и RedstoneConfigurableMenu. Запросы изменения режима поступают через общий SetMachinePortModePayload/Handler (`astralspace:set_machine_port_mode`); редстоун — через SetMachineRedstoneModePayload/Handler. Общие проверки и форматы относятся к [сетевому контуру](../core/persistence-and-networking.md).

Меню повторно проверяет stillValid, использует ContainerLevelAccess для поиска актуального CoalGeneratorBlockEntity. ENERGY принимает только disabled/output, ITEM — disabled/input/service; FLUID/GAS и неизвестные имена игнорируются. BE отклоняет отсутствующую сторону и неподдерживаемый режим, а участник проверяет ready и политику. Повтор того же режима не изменяет конфигурацию. Клиент отправляет запрос и отображает синхронизированные данные меню, не хранит авторитетную конфигурацию.

### GUI, статусы и 3D-превью

GuiSideConfigTab использует GuiSideConfigData с независимыми Energy и Item entries, включая отключённые существующие порты; FRONT без entries. Режимы берутся из синхронизированных данных меню.

| Приоритет | Условие | Статус |
|---:|---|---|
| 1 | Редстоун блокирует производство | REDSTONE_DISABLED |
| 2 | Свободное место меньше 40 FE | BUFFER_FULL |
| 3 | RUNNING_NORMAL | RUNNING |
| 4 | RUNNING_LOW_FUEL | LOW_FUEL |
| 5 | OFF, remainingTicks > 0 | RUNNING |
| 6 | OFF, remainingTicks = 0 | NO_FUEL |

Fallback при OFF относится только к отображению, не доказывает производство. CoalGeneratorGuiStatus связывает подпись, цвет и GuiStatusIcon.

Размер GUI 176×196, основные слои текстуры 704×784. Слева топливный слот и индикатор горения 14×14, справа индикатор FE высотой до 44 GUI-пикселей. Заполнение пропорционально синхронизированным значениям, промежуточное умножение выполняется в long. Время горения показывается в MM:SS с округлением вверх до секунды. Центральная камера отображает 16 циклических кадров (1 игровой тик на кадр, 20 кадров/с и цикл 0,8 с при штатных 20 TPS), только когда frontState не OFF. Индекс определяется по gameTime с циклическим переходом; дополнительных текстур и интерполяции нет. Индикаторы, подсказки и статусы не меняют серверное состояние.

В мире используется `astralspace:machine_dynamic` с ресурсным определением `blockstates/coal_generator.json`: корпус `block/coal_generator/body`, область `front` с default `off` и тремя вариантами, общие модели Energy/Item-портов для BACK, LEFT, RIGHT, TOP, BOTTOM. Для NORTH/EAST/SOUTH/WEST заданы rotation_y 0/90/180/270. В GUI статусные иконки отображаются в размере 6×6 через общий GuiStatusIconRenderer; LOW_FUEL/NO_FUEL используют SOLID_FUEL_LOW/SOLID_FUEL_EMPTY. В GUI используется обычное превью блока с вращением и подсветкой стороны. Текущие режимы показываются в GuiSideConfigTab; превью не получает ModelData и дополнительные сетевые данные.

## Границы проверки

Фактические результаты, ревизии и сопоставление требований — [матрица тестирования](../test-matrix.md). Проверены серверная интеграция Energy/Item, производство, конфигурация портов, удерживаемые обработчики, сохранение, меню, проекция ModelData, ресурсные уведомления и выпадение топлива. Начальная синхронизация реального меню проверена для 32 768 FE, полного буфера 40 000 FE и длительности Integer.MAX_VALUE. Последующее обновление полного int по сетевому каналу и передача сырого -1 отдельно не подтверждены. Физическая выгрузка чанка, многоклиентские сценарии и пограничные случаи загрузки соседних чанков не считаются покрытыми callback-level тестами.

Известная визуальная проблема совместимости: существующая труба FastPipes может не обновить отображение при установке генератора и смене режима, несмотря на передачу предметов. Дополнительное обновление соседнего блока восстанавливает изображение соединения. Первопричина в установленной версии FastPipes не подтверждена; это не является доказанным нарушением ресурсного контракта генератора. Специальный обход для стороннего мода отсутствует.

