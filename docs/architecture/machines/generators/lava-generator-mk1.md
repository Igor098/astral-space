# Lava Generator Mk I — техническая спецификация

**Статус:** действующая конкретная реализация; серверная миграция на общую генераторную базу и Fluid-runtime не выполнена.  
**Область:** действующий серверный контур, сохранение, проекция меню, сетевые запросы и клиентская синхронизация Lava Generator Mk I; Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21.  
**Источник:** `modules/energy/blockentities/LavaGeneratorBlockEntity.java`, `modules/energy/menus/LavaGeneratorMenu.java`, `common/network/MachineNetworkRegistration.java`.  
**Связано:** [игровой дизайн](../../../design/astral_space_game_design_v0_2.md), [генераторная подсистема](generator-system.md), [сохранение и сеть](../core/persistence-and-networking.md), [визуальная система](../core/visual-system.md).

## Серверный контур и топливный цикл

LavaGeneratorBlockEntity непосредственно наследуется от BlockEntity, владеет собственными FE-компонентом, `PortConfiguration<EnergyPortId, EnergyPortMode>`, `PortConfiguration<FluidPortId, FluidPortMode>`, бюджетом выдачи, трекером, распределителем, EnergyPushTransferOld и счётчиками burnTime/burnDuration. Общие EnergyRuntimeParticipant и FuelCycleGenerationProcess не используются.

serverTick обнуляет текущую статистику производства, выполняет первый Push, проверяет свободное место не меньше номинальной порции и разрешение редстоуна. Если активного цикла нет, tryStartBurning() требует LAVA_PER_CYCLE в резервуаре и открывает корневую транзакцию извлечения. При полном извлечении генератор устанавливает оба счётчика в BURN_DURATION_TICKS, вызывает setChanged и затем tx.commit(). Счётчики присваиваются обычным способом, не через FuelCycleComponent/SnapshotJournal; атомарность общей Strategy здесь не обеспечивается.

После подготовки выполняется storeProducedEnergy, записывается фактическая выработка, burnTime уменьшается на один, вызываются setChanged и обновление фронта. Второй Push выполняется при положительной выработке и остатке бюджета. Проверки полного результата записи с fail-fast и Completion общего процесса отсутствуют. Это описание существующего серверного пути, не изменение согласованного [общего контракта генерации](generator-system.md#серверный-тик-full-tick-or-pause). Серверная миграция остаётся отдельной задачей.

## Ресурсная конфигурация

Энергетический буфер 120 000 FE, номинальное производство 60 FE/t, общий лимит Push/Pull 120 FE/t. Правила FE и выдачи — [энергетическая подсистема](../resources/energy/energy-system.md) и [выходной контур](../resources/energy/energy-output-system.md).

### Жидкостный контур

- Один FluidTankDefinition с ID lava_input, INPUT, 8 000 mB; фильтр resource.equals(FluidResource.of(Fluids.LAVA)).
- BACK/LEFT/RIGHT/TOP/BOTTOM имеют отдельные FluidPortId lava_generator.<side>; FRONT отсутствует. Все пять используют один маршрут: inputTanks=[lava_input], outputTanks=[], serviceTanks=[lava_input]. Начальный RIGHT=INPUT, остальные DISABLED; допустимы только INPUT/SERVICE/DISABLED.
- Один MachineFluidStorage, один `PortConfiguration<FluidPortId, FluidPortMode>` и `ConfigurablePortPolicy<FluidPortId, FluidPortMode>`; предикат доступности в Lava пока portId -> true для известных портов. Кэшированные FluidPortHandler по MachineSide создаются в конструкторе. getFluidPortHandlerForWorldSide возвращает null для null стороны, иначе преобразует Direction через MachineSideDirections и возвращает handler известной стороны либо null. **DISABLED не скрывает сам Fluid-handler**, но живые проверки блокируют передачу. В отличие от новой FE-базы физический отзыв при повороте/закрытии runtime здесь не реализован. Не распространять это поведение на реализованный Item или общий lifecycle.
- changeFluidPortMode проверяет ненулевые side/mode и серверный Level, неизвестная сторона — false; делегирует конфигурации. saveFluidPorts сохраняет строковые имена в fluid_ports по логическим ID; loadFluidPorts читает известные ID, пропускает отсутствующее/неизвестное имя, restoreModes пропускает недопустимый режим. Сохраняется fluid_storage через serialize/deserialize. Это действующий старый формат восстановления, не новый строгий fail-closed контракт FE.

Общие контракты — [жидкостная подсистема](../resources/fluid-system.md). Результаты интеграционных проверок — [матрица](../test-matrix.md).

### Границы серверной миграции

`PortConfiguration<EnergyPortId, EnergyPortMode>` и `PortConfiguration<FluidPortId, FluidPortMode>` используют общий onPortConfigurationChanged(): syncAvailableEnergyPorts(), setChanged(), инвалидация capabilities, sendBlockUpdated и updateNeighborsAt. Изменение Fluid поэтому приводит к лишнему FE-согласованию. При миграции разделяются ресурсные реакции по общему lifecycle; инвалидация по позиции не означает выборочную инвалидацию одного типа ресурса.

Реализованный [FluidRuntimeParticipant](../resources/fluid-system.md#fluidruntimeparticipant) владеет хранилищем и обеими NBT-секциями. При миграции конкретный генератор создаёт и регистрирует его после Energy. Сохраняется отдельная ответственность за расход топлива: FuelConsumption.tryConsume(TransactionContext) извлекает всю порцию жидкости в переданной транзакции и возвращает положительную длительность. Частичное извлечение либо ошибка до root commit откатываются вместе с попыткой старта FuelCycleComponent. Правила использования общего процесса — [генераторная подсистема](generator-system.md#производственная-strategy-и-топливный-цикл). Это согласованное направление, не реализованная миграция.

## Сохранение и восстановление

LavaGeneratorBlockEntity непосредственно наследуется от BlockEntity. Действующий формат принадлежит конкретному владельцу; он не определяет общую схему сохранения генераторов.

| Ключ | Тип / значение |
|---|---|
| energy_stored | long |
| burn_time | int |
| burn_duration | int |
| front_state | строка OFF/RUNNING/LOW_LAVA |
| redstone_control_mode | строка enum.name() |
| energy_ports | CompoundTag: portId.value() → mode.name() |
| fluid_ports | CompoundTag: portId.value() → mode.name() |
| fluid_storage | секция сериализации хранилища |

saveAdditional/loadAdditional вызывают super. При восстановлении energy_stored читается через getLongOr и передаётся restoreStoredEnergy. burn_duration ограничивается 0..BURN_DURATION_TICKS, затем burn_time — 0..burn_duration. Неизвестный/отсутствующий front_state даёт OFF; redstone_control_mode — IGNORE. Для FE/Fluid читаются известные ID и корректные имена режимов, restoreModes пропускает запрещённые значения и сохраняет остальные текущие режимы. loadEnergyPorts дополнительно вызывает syncAvailableEnergyPorts. fluidStorage.deserialize получает childOrEmpty("fluid_storage"). Это действующий конкретный формат, не строгий общий fail-closed контракт и не полностью тихое восстановление.

Общий формат после серверной миграции определяется [сериализацией общей машины](../core/persistence-and-networking.md#контракт-сериализации-общей-машины). Обратная совместимость со старыми неопубликованными сохранениями не требуется.

## Меню и сеть

ContainerData — 23 поля.

| Индекс | Поле |
|---:|---|
| 0 | LAVA_STORED |
| 1–2 | ENERGY_LOW / ENERGY_HIGH |
| 3–4 | BURN_TIME / BURN_DURATION |
| 5 | FRONT_STATE |
| 6–7 | PRODUCTION / TRANSFER |
| 8–13 | ENERGY_PORT_START + encodeSide |
| 14–19 | FLUID_PORT_START + encodeSide |
| 20 | REDSTONE_MODE |
| 21 | REDSTONE_BLOCKED |
| 22 | REDSTONE_SIGNAL |

LavaGeneratorMenu восстанавливает FE как (high << 16) | low, обе части маскируются 0xFFFFL. Это текущая 32-битная проекция, не универсальная передача произвольного long. Режимы портов кодируются общим [MachinePortDataCodec](../core/persistence-and-networking.md#machineportdatacodec).

Меню реализует PortConfigurableMenu и RedstoneConfigurableMenu; использует общие [сетевые запросы](../core/persistence-and-networking.md#запросы-клиента). Принимает ENERGY disabled/output или FLUID disabled/input/service; ITEM/GAS и неизвестные имена игнорирует. ContainerLevelAccess используется для поиска актуальной LavaGeneratorBlockEntity, вызовы делегируются changeEnergyPortMode/changeFluidPortMode и setRedstoneControlMode. Допустимость стороны и режима проверяет владелец.

## Клиентская визуальная проекция

getUpdateTag возвращает saveWithoutMetadata(registries), getUpdatePacket — ClientboundBlockEntityDataPacket.create(this). onDataPacket сравнивает набор VisualPort и состояние фронта до/после super; при различии вызывает requestModelDataUpdate и на клиенте sendBlockUpdated с Block.UPDATE_CLIENTS. handleUpdateTag после super всегда запрашивает обновление ModelData. [Общая визуальная система](../core/visual-system.md) определяет контракт модели.

ModelData содержит VISUAL_VARIANTS и VISUAL_PORTS. Область `front`: OFF → `off`, RUNNING → `running`, LOW_LAVA → `low_lava`. Порты Energy/Fluid отображаются независимо, ID получают префиксы energy. и fluid.; DISABLED не отображается. Ресурсное определение `blockstates/lava_generator.json` использует `astralspace:machine_dynamic`, корпус `block/lava_generator/body`, front с default off, общие модели Energy/Fluid-портов для BACK, LEFT, RIGHT, TOP, BOTTOM. NORTH/EAST/SOUTH/WEST соответствуют rotation_y 0/90/180/270.

LavaGeneratorGuiStatus определяет собственные состояния, подписи и цвета. RUNNING использует ENERGY_GENERATION, BUFFER_FULL — ENERGY_BUFFER_FULL, REDSTONE_DISABLED — одноимённую иконку, LOW_LAVA/NO_LAVA — LIQUID_FUEL_LOW/LIQUID_FUEL_EMPTY. Размер иконок 6×6, отрисовка через общий GuiStatusIconRenderer. Ключ подсказки запаса жидкости `gui.astralspace.tooltip.lava` относится к конкретному топливу, не к универсальному резервуару. Превью — обычная вращаемая модель с подсветкой стороны, без ModelData.

## Границы

Спецификация фиксирует действующий серверный контур, форматы сохранения, сетевую и визуальную интеграцию, не заменяет проектирование дальнейшей серверной миграции. Её статус и проверки определяются [планом](../implementation-plan.md) и [матрицей тестирования](../test-matrix.md).
