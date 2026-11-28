# AS-MACHINE-029 — Общий жизненный цикл машины и ресурсных контуров

**Статус:** утверждено (проектирование 10.1.6.A.3.1–A.3.7, 2026-11-28); реализация впереди.  
**Пересматривает:** [023](AS-MACHINE-023.md) и [024](AS-MACHINE-024.md) в части владельца lifecycle, FE-портов и привязок; не отменяет производство, топливный цикл, физическую модель хэтчей или редстоун ([025](AS-MACHINE-025.md), [026](AS-MACHINE-026.md), [028](AS-MACHINE-028.md)).

## Причина и границы

Coal требует Energy + Item, Lava — Energy + Fluid. Координация нескольких контуров стала реальной общей обязанностью. Вместо hooks в генераторе, специализированного общего менеджера, DI/event bus или универсальных generic-ресурсных компонентов вводим общий узкий слой:

    BlockEntity
      AbstractMachineBlockEntity
        AbstractEnergyMachineBlockEntity
          AbstractGeneratorBlockEntity
            CoalGeneratorBlockEntity (Energy + Item)
            LavaGeneratorBlockEntity (Energy + Fluid, позднее)
          будущие Consumer / Storage
        будущие машины без FE

Общая база не знает о ресурсах, редстоуне, рецептах, GUI, тиках и моделях. Функциональные и мультиблочные специализации из 023/026/027 сохраняются как направление, не создаются заранее.

## A.3.1–A.3.3: API и состояние

Пакеты: common.machine.blockentity.AbstractMachineBlockEntity; common.machine.lifecycle.MachineRuntimeState, MachineRuntimeParticipant.

    public enum MachineRuntimeState { CLOSED, OPENING, OPEN, CLOSING }
    public interface MachineRuntimeParticipant {
        void open(@NonNull Consumer<BlockPos> capabilityChanges);
        void close(@NonNull Consumer<BlockPos> capabilityChanges);
        void onFacingChanged(@NonNull Direction previousFacing,
            @NonNull Direction currentFacing,
            @NonNull Consumer<BlockPos> capabilityChanges);
    }

Участники получают только сборщик затронутых позиций, не публикуют инвалидацию сами. Регистрация в конструкторах после инициализации зависимостей; никаких вызовов мира, открытия или виртуальных hooks при регистрации. Порядок регистрации определяет открытие, обратный — закрытие. Состав неизменен с первого onLoad (включая клиентский и неудачный). Дубликат проверяется по идентичности объекта (==), не equals.

    protected AbstractMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState);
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

Сигнатуры — спецификация, не готовый исходник. private runtimeState = CLOSED; private final List<MachineRuntimeParticipant> runtimeParticipants (ArrayList); participantRegistrationClosed = false; lifecycleOperationInProgress, runtimeReopenBlocked, facingSynchronizationInProgress — внутренние флаги, не состояния enum. Null при регистрации — NPE, дубликат/поздняя регистрация — ISE. Нет setters состояния. hasServerContext = level instanceof ServerLevel && !isRemoved(); isMachineRuntimeOpen = OPEN + серверный контекст + отсутствие синхронизации ориентации. getFacing читает HORIZONTAL_FACING, иначе NORTH; шесть направлений не вводим. validateRuntimeDependencies по умолчанию пуст, наследники вызывают super, не меняют мир/ресурсы и не открывают контуры. Обязательные зависимости проверяются даже без серверного контекста (сохранить регрессию отсутствующего GenerationProcess).

## A.3.4: открытие, закрытие, исключения

onLoad: super.onLoad(), закрыть регистрацию, проверить обязательные зависимости и серверный контекст/состояние; OPENING, последовательно open, OPEN, только затем опубликовать объединённые инвалидации. Повторный onLoad открытой машины не пересоздаёт контуры. Клиент/отсутствие серверного контекста не открывают runtime. Пустой список допустим. Пока не открыты все участники, внешний доступ запрещён.

При ошибке open закрыть и частично открытого участника, и всех ранее открытых в обратном порядке, не трогать ещё не начатых. При ошибке публикации после открытия — аварийное закрытие всех. CLOSING немедленно закрывает допуск; cleanup продолжается после исключения любого участника. Сохранять первичное исключение, остальные addSuppressed (не добавлять исключение к самому себе); собрать позиции открытия/закрытия и попытаться опубликовать отзыв. Итог CLOSED даже при ошибках. Неуспешная очистка блокирует повторное открытие того же экземпляра (runtimeReopenBlocked), новый экземпляр независим; успешная очистка допускает штатное повторное открытие, не автоматический retry. lifecycleOperationInProgress защищает от рекурсивных синхронных входов (open/close/rotation/регистрация); сбрасывается после операции.

setRemoved/onChunkUnloaded: закрытие в обратном порядке перед стандартным callback; super должен выполниться даже при ошибке, дополнительные ошибки не теряются. Повторное закрытие идемпотентно; не сбрасывать FE, предметы, жидкости, оплаченный цикл, настройки портов/редстоуна. Отозванная физическая привязка никогда не оживает.

## A.3.5: ориентация и публикация capability

setBlockState: проверить аргумент и отсутствие reentry, запомнить FACING, вызвать super, прочитать новый FACING. При неизменном направлении или CLOSED синхронизации нет (новая ориентация сохранена до открытия). При OPEN временно установить facingSynchronizationInProgress: состояние остаётся OPEN, внешний допуск закрыт. В порядке регистрации вызвать onFacingChanged, собрать позиции, снять временный флаг до внешней публикации. Все контуры согласованы прежде инвалидации. Не допускать сторонних запросов/уведомлений внутри согласования. Не перезапускать runtime, не менять логические ID, режимы, ресурсы.

Сравнивать WorldPortPoint по позиции и outwardFace. Неизменившиеся привязки (например TOP/BOTTOM при горизонтальном повороте) сохранять; переместившиеся окончательно отзывать, даже если порт был отключён. Снимок предоставляемых точек: появление/исчезновение — соответствующая позиция, перенос — старая и новая, смена грани на том же блоке — одна позиция, неизменная точка — нет инвалидации, кроме явной замены endpoint. У отключённого перемещённого порта без предоставления capability инвалидация не нужна.

Центральная инвалидация NeoForge по BlockPos, а не типу ресурса: LinkedHashSet, детерминированный порядок, immutable() при захвате; пустой набор/нет мира/клиент — no-op; не грузить чанки, пропускать незагруженные позиции; доступна и в CLOSED. Попытаться обработать все позиции даже при ошибке, накопить suppressed. При исключении синхронизации или публикации при повороте аварийно закрыть все контуры в обратном порядке, объединить позиции поворота/закрытия, попытаться инвалидировать, пробросить исходную ошибку, не откатывать BlockState и не открывать автоматически; при неуспешной очистке запретить reopen.

Не инвалидировать только из-за изменения FE, количества топлива/предметов, burn time, визуального состояния, редстоуна, того же режима или неизменной физической доступности. Политика инвалидации Item INPUT↔SERVICE (видимость/индексы/контракт чтения) ещё открыта. Точное имя и видимость общего helper инвалидации для обычных ресурсных изменений нужно согласовать при реализации, не дублировать алгоритм. Фактический порядок callback NeoForge проверить GameTest.

## A.3.6: адаптация FE (уточняет 023/024)

Не переписывать алгоритмы EnergyComponent, OutputFactory, контроллеры, dispatcher, tracker, budget, distributor, Push, логический/физический handler, rules/policy/topology, FuelCycle, RedstoneController. Общая FE-база наследует AbstractMachineBlockEntity, владеет общими портами и приватным вложенным (нестатическим) EnergyRuntimeParticipant, а не генератором, не отдельным компонентом с адаптером. Владелец регистрирует его даже для машины без портов.

### Конструирование

    protected AbstractEnergyMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, long capacity);
    protected AbstractEnergyMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, long capacity,
        EnergyPortRules rules, EnergyPortTopology topology);
    protected final void bindEnergyPortOperations(@NonNull EnergyPortOperations operations);

Старый capacity-only конструктор делегирует с FIXED пустыми rules и пустой topology. Поля: final energy, energyPortRules, energyPortTopology, energyPortPolicy, nullable final energyPortConfiguration; nullable Map<EnergyPortId, EnergyPortHandler> energyPortHandlers; final map energyEndpointBindings; map exposedEnergyPorts (изначально пустой); boolean energyRuntimePrepared = false. Совпадение ID rules/topology обязательно. CONFIGURABLE на уровне машины обязан разрешать DISABLED каждому порту (не менять EnergyPortRules/PolicyFactory); иначе безопасное NBT-восстановление не гарантировано. FIXED любой одиночный режим.

Политика создаётся один раз; bind один раз после создания зависимых контроллеров, без мира/открытия/уведомлений. Карта логических обработчиков неизменяема, один policy и один operations для всех. null означает «объявлены, не связаны»; пустая карта — нет портов (bind запрещён); непустая — связаны. Null operations отклоняется, повторный bind ISE. validateRuntimeDependencies проверяет bind; генератор вызывает super и requireGenerationProcess; конкретная машина регистрирует Item после Energy. GeneratorConfiguration сохраняет запрет INPUT; общей EnergyMachineConfiguration не вводим. Согласованность допустимых режимов и реально подключённых контроллеров — обязанность специализированной сборки; EnergyPortOperations не расширяем.

### Общий API и владение

В FE-базу переносятся final getStoredEnergy/getEnergyCapacity/getEnergyPortMode/changeEnergyPortMode/getEnergyHandlerForSide/getEnergyHandlerAt; protected final getEnergyComponent/getEnergyPortPolicy/getEnergyPortRules/getEnergyPortTopology/isEnergyRuntimeReady/getCurrentGameTime/resolveEnergyPort/onEnergyPortAvailabilityChanged/onEnergyPortEndpointChanged и bindEnergyPortOperations. protected hooks: onEnergyChanged(), isStructureReady() (true), isEnergyPortPhysicallyAvailable(EnergyPortPoint) (ZERO offset), onEnergyPortConfigurationChanged(EnergyPortId), synchronizeEnergyTransferPorts() (no-op), validateRuntimeDependencies(). Сохраняются текущие публичные сигнатуры и семантика (nullable side/handler; unknown mode DISABLED; null pos запрещён); getCurrentGameTime и внешние изменения требуют готовности. Карты и mutable configuration не раскрывать.

Переносятся private EnergyEndpointBinding, EnergyRuntimeParticipant, createEnergyPortHandlers, isEnergyPortAvailable, isEnergyPortExposed, isEnergyEndpointValid, getOrCreateEnergyEndpointHandler, revokeMovedEnergyEndpointBindings, collectExposedEnergyPorts, collectChangedEnergyPortPositions, synchronizeExposedEnergyPorts, handleEnergyChanged, handleEnergyPortConfigurationChanged, saveEnergyPorts/loadEnergyPorts. Сигнатуры сверять с текущим исходником при переносе. Generator остаётся владельцем GeneratorConfiguration, distribution, outputBudget, transferTracker, outputController, pushTransfer, generationProcess, currentProductionRate, redstoneController. Его override synchronizeEnergyTransferPorts вызывает outputController.refreshAvailablePorts; не выполняет передачу, не требует OPEN. Генератор сохраняет serverTick, bindGenerationProcess, requireGenerationProcess, производство, поиск соседей/Push и редстоун API/hooks; общую FE-часть не дублирует. isStructureReady переходит в FE-базу пока; будущий перенос общей структурной готовности отдельно. 

### Подготовка против допуска

private isEnergyRuntimePrepared() = prepared + hasServerContext; protected final isEnergyRuntimeReady() = prepared + isMachineRuntimeOpen. Политика внутренней доступности, сбор exposed snapshot и sync используют prepared, внешние запросы/операции, endpoint validity, тик, изменения конфигурации, статистика, соседи и редстоун — ready. Чтение FE/ёмкости/логического режима, NBT не требуют OPEN. OPENING после подготовки Energy: prepared true, ready false; поворот: true/false; закрытие до Energy.close: true/false; после false/false.

- open: prepared=true, synchronizeEnergyTransferPorts(), synchronizeExposedEnergyPorts(emptySet, collector); без передачи и публикации. 
- close: prepared=false; сообщить старые exposed positions, очистить bindings и snapshot, sync transfer ports (пустой список). Продолжать очистку даже если один шаг бросает; первичное/suppressed передать координатору. Не пересоздавать FE, логические обработчики, контроллеры, процесс/бюджет; distributor может отбросить историю удалённых доступных портов.
- rotation: revokeMovedEnergyEndpointBindings, sync transfer, sync snapshot с collector. prepared сохраняется. Текущий BlockState уже обновлён.
- private synchronizeExposedEnergyPorts(Set<BlockPos> additionalPositions, Consumer<BlockPos> capabilityChanges): вычислить новый snapshot, собрать различия и дополнительные позиции, сообщить collector, сохранить snapshot. Обход по порядку rules, старая затем новая точка; обычные изменения используют локальный сборщик и общую инвалидацию, не lifecycle-публикацию. Согласование на open/close/rotation/фактическую смену режима/изменение доступности/endpoint replacement, не на чтение, NBT или одинаковый режим.

isEnergyPortExposed = policy.allowsInsert || policy.allowsExtract (не только extract); getEnergyHandlerAt проверяет ready, side, топологию, exposed, создаёт/возвращает только физический endpoint, не логический handler. Одинаковая физическая привязка — стабильный handler. INPUT↔OUTPUT не инвалидирует и не отзывает при неизменном предоставлении; ENABLE↔DISABLED инвалидирует предоставление, но сохраняет привязку. Временная недоступность может восстановиться; перенос, replacement, закрытие отзывают навсегда. Endpoint проверяет ready, идентичность binding в карте, сервер, загруженный чанк, идентичность BE и текущую WorldPortPoint; политика проверяется при insert/extract. Физически действительный временно отключённый handler может читать amount/capacity, операции запрещены. Старый handler после закрытия/поворота назад не оживает. Никакого force-load. 

### Сериализация (A.3.6.5)

AbstractMachineBlockEntity ничего из lifecycle не сохраняет. FE-база владеет energy/stored_energy (strict long, default 0, clamp 0..capacity, silent) и energy_ports (строковые имена enum по ID, CONFIGURABLE; FIXED игнорирует/не пишет секцию). Generator — redstone_control_mode и generation_process для PersistentGenerationProcess. Портовый формат переносится без изменений; существующий EnergyPortConfigurationSerializer с другим форматом astralspace_energy_ports не переиспользуем/не удаляем сейчас. Пустая CONFIGURABLE — без записей портов.

Восстановление начинается с новой defaultModes map каждый раз, отсутствующий ключ оставляет default; неверная строка/тип/запрещённый режим -> DISABLED, неправильный тип секции -> все DISABLED, неизвестный ID игнорируется. Case-sensitive, без trim. restoreModes silent, без dirty/callback/world/refresh/invalidation/open. requireGenerationProcess до super save/load (после проверки null), чтобы ошибка обязательной зависимости не меняла сохранение/восстановление частично. Не сериализовать runtime, bindings/snapshots, бюджеты, историю, статистику, rules/topology/capacity. NBT-восстановление предполагается CLOSED, горячее внешнее восстановление не поддерживается; не вводить жёсткий guard loadAdditional до проверки реальных Minecraft/update путей. Сохранение при OPEN допустимо вне незавершённых ресурсных транзакций; эти границы требуют интеграционной проверки.

## A.3.7: проверка

[Подробная проектная матрица](../coal-stage10-test-matrix.md). Обязательная целевая регрессия: 80 unit + 88 GameTest генератора и 34 unit энергетической базы (202 исторических сценария), затем полная регрессия. Ни новый код, ни новые тесты этим ADR не реализованы. Конкретный порядок callbacks, допуск при ошибках обычных изменений и helper инвалидации проверяются отдельно.
