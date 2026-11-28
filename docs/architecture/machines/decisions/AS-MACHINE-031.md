# AS-MACHINE-031 — Миграция Coal Generator Mk I: игровой контракт и границы

**Статус:** согласованные решения аудита и A.1–A.4, 2026-11-28; миграция впереди.  
**Связано:** [021](AS-MACHINE-021.md), [023](AS-MACHINE-023.md), [024](AS-MACHINE-024.md), [025](AS-MACHINE-025.md), [028](AS-MACHINE-028.md), [029](AS-MACHINE-029.md), [030](AS-MACHINE-030.md). Точные контракты ещё не спроектированных частей указаны как открытые.

## Баланс и топология

| Параметр | Coal после миграции | Lava (утверждённый баланс) |
|---|---:|---:|
| Ёмкость FE | 40 000 | 120 000 |
| Производство FE/t | 40 | 60 |
| Максимальный вывод FE/t | 80 | 120 |

Coal в текущем коде имеет 10 000 FE; цель — 40 000. GeneratorEnergySpec(40_000L, 80, 40). FULL-TICK-OR-PAUSE: если свободно меньше 40 FE, не производить и не расходовать топливо; первый Push/Pull накопленной FE, общий бюджет и алгоритм 023 сохраняются. Можно отключить все FE-выходы; буфер заполняется до предела полной порции.

| MachineSide | ID (Energy и Item отдельные типы) | Локальная грань при NORTH | Energy default | Item default |
|---|---|---|---|---|
| FRONT | нет | NORTH | нет | нет |
| BACK | coal_generator.back | SOUTH | OUTPUT | DISABLED |
| LEFT | coal_generator.left | EAST | DISABLED | DISABLED |
| RIGHT | coal_generator.right | WEST | DISABLED | DISABLED |
| TOP | coal_generator.top | UP | DISABLED | INPUT |
| BOTTOM | coal_generator.bottom | DOWN | DISABLED | DISABLED |

Все точки ZERO offset; порядок BACK, LEFT, RIGHT, TOP, BOTTOM. LEFT/EAST при NORTH — система координат при взгляде на лицевую панель. При повороте режим/ID не меняется. FE CONFIGURABLE OUTPUT/DISABLED, Item CONFIGURABLE INPUT/SERVICE/DISABLED, независимы на одной грани. FRONT конструктивно отсутствует, не DISABLED. Все Item-порты обращаются к одному топливному инвентарю; ручной GUI не зависит от внешних настроек. Сервисное извлечение только неиспользованного топлива, оплаченный цикл сохраняется. В этапе 10 только пассивная стандартная NeoForge capability; без труб, активного импорта/экспорта, Round Robin предметов, сети и сложных рецептов.

## Аудит 10.1.1–10.1.4: сервер

Удалить старые OUTPUT_* BlockState, источник истины BE-конфигурация; динамическая модель по Lava. Не переносить старые поля FE Coal (tracker, extractionBudget, coordinator, distributionManager, energyComponent, policy, pushTransferOld, outputHandlers, productionRate, redstoneMode); использовать наследуемый API после адаптации 029. Убрать ежетиковый пересчёт портов в Coal, оставить событийное согласование и живые проверки. Статический ticker делегирует serverTick. Регистрации Energy capability и BE type сохранять, если сигнатуры не меняются. Старые общие EnergyTransferCoordinator/EnergyPushTransferOld не удалять до миграции Lava и проверки всех зависимостей. Одноблоку подходят стандартные structureReady/physical availability.

Один fuel-слот, Minecraft FuelValues, положительное время горения, без остаточного предмета (ведро лавы не принимается); никакой отдельной системы рецептов. Удалить burnTime/burnDuration, использовать FuelCycleComponent + FuelCycleGenerationProcess. Не создавать CoalFuelSource: метод private OptionalInt tryConsumeFuel(TransactionContext transaction) проверяет серверный контекст, предмет, отсутствие остатка и FuelValues, извлекает ровно 1 в переданной транзакции; возвращает длительность либо empty. Не открывает root, не commit, не запускает цикл/производство. Списание топлива и старт цикла атомарны по 025, расход тика только после успешной полной генерации. Редстоун/буфер приостанавливают оплаченный цикл. Следующее топливо только на следующем допустимом тике после завершения.

calculateTotalBurnTime = remainingTicks + количество топлива × длительность горения единицы (long); порог LOW_FUEL_THRESHOLD 8 000 тиков сохраняется по согласованному аудиту. OFF при остановке, RUNNING_LOW_FUEL по запасу при производстве. onProductionStateUpdated(producing) — обновление визуального результата, не обязательная отправка пакета каждый тик. Изменения хранилища и цикла отмечают dirty по фактическим подтверждённым изменениям, уведомления модели отдельно. Проверить commit/rollback callback ItemStacksResourceHandler в A.5; точный API хранения/синхронизации пока открыт.

## 10.1.5, 10.1.6: сохранение, GUI, сеть, модель

Не восстанавливаем не предоставленный полностью подробный аудит 10.1.5 по догадке; действуют существующий 025, [сохранение](../persistence-and-networking.md) и новый 029. Старые миры по существующей документации на неопубликованном этапе не требуют миграции, новый формат не обязан читать старые ключи. Предварительная схема Coal: energy/stored_energy, energy_ports, redstone_control_mode, generation_process, item_ports, fuel_inventory, front_state. Первые четыре по 029/025/028, Item-схема детализируется A.9, front_state — проектная схема, проверить сохранение/клиентскую проекцию отдельно; не считать весь NBT API согласованным. 

Lava уже утверждён эталоном GUI, сети, клиентской синхронизации и динамической модели. Новая серверная архитектура — эталон серверной реализации. Не сохранять старые DATA_OUTPUT_MASK и CoalGeneratorEnergyOutputMapper (удалить после переноса обязанностей и проверки зависимостей), не вводить альтернативный codec. Использовать MachinePortDataCodec (явные коды MachineSide FRONT/BACK/LEFT/RIGHT/TOP/BOTTOM=0..5, Energy null=-1, DISABLED=0, OUTPUT=1, INPUT=2), расширить для Item позднее, не ordinal. GuiSideConfigTab вместо Old, GuiSideConfigData для Energy + Item; независимые разъёмы. Сетевой Set вместо Toggle; предварительно отдельный SetCoalGeneratorPortModePayload(MachineSide side, VisualPortType portType, String modeId), по Lava; точные имена, коды и API пока не утверждены. Сервер проверяет ServerPlayer, открытый CoalGeneratorMenu, stillValid, тип/режим, актуальную BE, делегирует разрешения владельцу, не меняет карту напрямую. Общий RedstoneConfigurableMenu и SetMachineRedstoneModePayload/Handler сохранить, changeRedstoneControlMode вместо старого setter.

ContainerData для открытого GUI, отдельный BlockEntityDataPacket/ModelData/requestModelDataUpdate для наблюдающих блок клиентов. FE LOW/HIGH как в Lava (40 000 превышает signed short; две 16-битные части покрывают 32 бита, long-расширение отдельно). Предыдущая предварительная раскладка 16 полей только Energy устарела после добавления Item; нужны ещё режимы Item, точные индексы/диапазоны FuelValues int и общий числовой codec проверить. ResourceHandlerSlot и стандартная синхронизация слота, Shift+ЛКМ, хотбар — сохраняются, не дублировать содержимое в ContainerData.

GUI-статусы RUNNING, LOW_FUEL, BUFFER_FULL, NO_FUEL, REDSTONE_DISABLED сохранить; BUFFER_FULL при свободном месте <40 FE, активный цикл сам по себе не доказывает производство. Точный приоритет статусов проверить. 3D-превью по Lava/MachinePreviewRenderState; проверить ModelData (Lava createPreviewState передаёт null), не считать режимы автоматически отображаемыми. Модели/текстуры, визуальные области, обновления, удаление старых GuiSideConfigTabOld/SideConfiguration/SidePortConfig/PortMode — после аудита зависимостей и отдельного проектирования. Не изменять реальные ресурсы в документационном PR.

## Следующий шаг

[План](../implementation-plan.md): A.1–A.4 согласованы, A.5 хранение и определения слотов — следующая задача. Не считать текущий Item-runtime, API обработчиков, NBT, GUI и визуальную интеграцию реализованными.
