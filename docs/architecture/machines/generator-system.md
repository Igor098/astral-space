# Генераторная подсистема

**Статус:** базовый генератор этапа 9 реализован; интеграция конкретных Coal/Lava впереди.  
**Область:** AbstractGeneratorBlockEntity, производственный тик, статистика, активный Push и производственные callbacks.  
**Связанные решения:** [023](decisions/AS-MACHINE-023.md), [024](decisions/AS-MACHINE-024.md), [025](decisions/AS-MACHINE-025.md), [028](decisions/AS-MACHINE-028.md).  
**Источник:** согласованные контракты AS-MACHINE-023 и `common/energy/blockentity/AbstractGeneratorBlockEntity.java` на `ea96784dc0f42c6560fd2ba2e0a0c88ac23f3326`. Последующее проектирование общего lifecycle A.3 интегрируется отдельно. Здесь описана опубликованная реализация этапа 9, не будущая миграция.

## Ответственность

Генераторная база координирует производство и исходящий FE-контур над единственным EnergyComponent. Производственный процесс — Strategy, топливный цикл и конкретные ресурсы не принадлежат базе. Выходной контроллер, фабрика, бюджеты и транзакционные контракты — [energy-output-system.md](energy-output-system.md). Общая FE-база — [energy-system.md](energy-system.md). Генератор не создаёт INPUT-контур.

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

Неизменяемая GeneratorConfiguration передаётся единым аргументом. Null configuration отклоняется до передачи её ёмкости в super. Реализованный порядок сборки:

1. Родительская FE-база создаёт единственный EnergyComponent.
2. EnergyPortPolicyFactory.create(configuration.portRules(), this::isEnergyPortAvailable, this::handleEnergyPortConfigurationChanged) создаёт связанную пару policy/configuration. FIXED не получает фиктивную изменяемую конфигурацию; CONFIGURABLE получает её.
3. EnergyOutputFactory.create(energy, portIds, policy, maxOutputPerTick, this::getCurrentGameTime) создаёт распределитель, общий OUTPUT-бюджет, tracker, контроллер и Push. Все используют согласованные зависимости; подробности — [energy-output-system.md](energy-output-system.md).
4. EnergyPortDispatcher(energy, null, outputController) связывает направления. Для генератора INPUT отсутствует. Создаётся неизменяемая карта логических EnergyPortHandler по всем известным ID, один handler на ID, с общей policy и диспетчером.
5. RedstoneController создаётся с this::isEnergyRuntimeReady, this::readRedstoneSignal, this::setChanged.

Весь обязательный стандартный FE-контур готов к завершению конструктора, не ожидает Level. Сборка не обращается к миру, времени, живой политике или переопределяемым методам наследников и не выполняет initial refresh. Обязательные зависимости final; GenerationProcess привязывается один раз в конструкторе конкретной машины после super. Null процесса — NPE, повторная привязка — IllegalStateException, requireGenerationProcess() при отсутствии — IllegalStateException. Привязка не запускает производство. Контракт Strategy — [025](decisions/AS-MACHINE-025.md).

## Серверный runtime и lifecycle

Реализация этапа 9 владеет приватным флагом energyRuntimeReady, изначально false; наследник не открывает его вручную. Не вводить отдельный initialized/firstTick для этого контракта.

- private hasServerContext(): level instanceof ServerLevel && !isRemoved().
- private isEnergyRuntimeReady(): hasServerContext() && energyRuntimeReady. Готовность структуры не является частью этого условия.
- private getCurrentGameTime(): только реальное игровое время готового серверного runtime; при неготовности IllegalStateException, фиктивный 0 не используется.
- final onLoad(): super.onLoad(), requireGenerationProcess() (в том числе без серверного контекста), проверка hasServerContext(), выход при уже открытом флаге. Установить флаг true, затем synchronizeAvailableEnergyPorts() и synchronizeExposedEnergyPorts(emptySet). При RuntimeException или Error — closeEnergyRuntime() и проброс исходного исключения при успешной очистке. Временное открытие флага перед согласованием предполагает последовательный серверный вызов без произвольного повторного входа в ресурсные операции. Не обещать устойчивость к исключению самой очистки или принудительную доставку всех callbacks в этом случае.
- setRemoved()/onChunkUnloaded(): closeEnergyRuntime() перед super. closeEnergyRuntime() закрывает флаг, очищает карту физических привязок и exposedEnergyPorts, согласует пустой набор доступных выходов. Не сбрасывает EnergyComponent, оплаченный процесс, режимы, логические handlers, бюджет/статистику и не пересоздаёт контур. Исключённые порты теряют историю распределения согласно контракту распределителя. Штатную выгрузку/удаление обслуживает NeoForge; в closeEnergyRuntime() нет отдельного вызова ручной инвалидации.
- setBlockState(): проверить аргумент, получить старый facing, вызвать super, получить новый facing. Если равны или runtime закрыт, не согласовывать порты. Иначе отозвать перемещённые физические привязки, затем согласовать распределитель и снимок предоставляемых портов. Не сбрасывать FE, режимы, топливо, бюджет или статистику при повороте. Технические контракты топологии, идентичности и адресной инвалидации — [energy-port-system.md](energy-port-system.md#физические-привязки-генератора).

При обычной повторной загрузке не выполнять безусловные dirty, визуальные уведомления или инвалидацию. Первоначальное появление предоставляемых портов учитывается сравнением снимков, включая cached null. Соседи могут быть недоступны даже после onLoad. Незавершённые транзакции, произвольный повторный вход и многопоточный доступ не являются поддерживаемыми сценариями произвольного lifecycle. Реальный протокол загрузки структуры и привязка хэтчей проектируются отдельно ([026](decisions/AS-MACHINE-026.md)).

## API портов и точки расширения

Сигнатуры реализованного AbstractGeneratorBlockEntity (extends AbstractEnergyMachineBlockEntity, implements RedstoneControllable), дополнительно к производственным методам ниже:

```java
public final @NonNull EnergyPortMode getEnergyPortMode(@NonNull EnergyPortId portId);
public final boolean changeEnergyPortMode(@NonNull EnergyPortId portId, @NonNull EnergyPortMode newMode);
public final @Nullable EnergyHandler getEnergyHandlerForSide(@Nullable Direction side);
public final @Nullable EnergyHandler getEnergyHandlerAt(@NonNull BlockPos worldPos, @Nullable Direction side);
public final @NonNull RedstoneControlMode getRedstoneControlMode();
public final boolean changeRedstoneControlMode(@NonNull RedstoneControlMode mode);
public final boolean hasRedstoneSignal();
public final boolean isRedstoneBlockingOperation();

protected final @NonNull Direction getFacing();
protected final void onEnergyPortAvailabilityChanged();
protected final void onEnergyPortEndpointChanged(@NonNull EnergyPortId portId);
protected boolean isStructureReady();
protected boolean isEnergyPortPhysicallyAvailable(@NonNull EnergyPortPoint point);
protected boolean readRedstoneSignal();
protected void onEnergyPortConfigurationChanged(@NonNull EnergyPortId portId);

@Override public final void onLoad();
@Override public void setRemoved();
@Override public void onChunkUnloaded();
@Override public void setBlockState(@NonNull BlockState blockState);
@Override protected void saveAdditional(@NonNull ValueOutput output);
@Override protected void loadAdditional(@NonNull ValueInput input);
```

- Унаследованы final getters запаса/ёмкости и защищённые getEnergyComponent()/onEnergyChanged(). Не раскрывать mutable-конфигурацию, контроллер редстоуна, бюджет, распределитель и трекер. Переопределяемые lifecycle и NBT методы сохраняют обязательные действия super.
- getFacing() — горизонтальный FACING блока или NORTH при отсутствии свойства; не отдельная настройка порта. resolveEnergyPort(id) вычисляет точку с актуальными origin/facing.
- isEnergyPortAvailable(id) проверяет null, runtime, готовность структуры, наличие известной точки и isEnergyPortPhysicallyAvailable(point). Режим проверяет policy независимо. По умолчанию физически доступны точки localOffset == BlockPos.ZERO по значению. Вынесенные точки и проверка принадлежности хэтчей требуют специализированного владельца. Проверки структуры и точки — лёгкое чтение без мутаций, сканирования, force-load, обращения к соседним capabilities, reentry или уведомлений.
- getEnergyHandlerForSide(side) делегирует getEnergyHandlerAt(getBlockPos(), side). getEnergyHandlerAt проверяет ненулевую worldPos до runtime, затем сторону, обратный поиск через топологию и allowsExtract(id). При неготовности, null стороны, неизвестной точке или запрете OUTPUT возвращает null; запас и бюджет не определяют наличие capability. При разрешении возвращается лениво созданный физический EnergyEndpointHandler. Логический EnergyPortHandler не предоставляется напрямую. Регистрация capability через RegisterCapabilitiesEvent для конкретных типов BE; мультиблочная принадлежность проверяется владельцем. Не распространять OUTPUT-only ограничение на все будущие механизмы.
- readRedstoneSignal() по умолчанию возвращает serverLevel.hasNeighborSignal(getBlockPos()) при ServerLevel, иначе false. RedstoneController владеет режимом и координацией; публичный RedstoneControllable, сохранение через RedstoneControlSerializer и controller.restoreMode — [028](decisions/AS-MACHINE-028.md). Настройки FE и редстоуна доступны независимо от готовности конструкции при открытом runtime; состояние структуры не трактуется как запрет редстоуна.
- Методы hasServerContext, isEnergyRuntimeReady, getCurrentGameTime, requireGenerationProcess, isEnergyPortAvailable, synchronizeAvailableEnergyPorts, resolveEnergyPort, активный Push и сохранение портов — внутренние. Специализированный генератор не получает прямого доступа к картам физической привязки.

## Согласование портов и внешние эффекты

getEnergyPortMode(id) валидирует аргумент и делегирует policy, без требования открытого runtime и без синхронизации клиента. changeEnergyPortMode(id, newMode) проверяет оба аргумента, затем runtime и наличие CONFIGURABLE; при закрытом runtime или FIXED возвращает false. Далее делегирует configuration.changeMode(id, newMode, policy). Физическая недоступность сама по себе не запрещает настройку. При запрете или неизменности callback и побочные эффекты отсутствуют.

При фактической смене режима EnergyPortConfiguration после записи вызывает Consumer<EnergyPortId> ровно один раз. Не требуется снимок всех режимов для определения ID, отдельный event со старым/новым режимом не вводится. Private handleEnergyPortConfigurationChanged(id):

1. Проверяет ненулевой ID, вызывает synchronizeAvailableEnergyPorts().
2. Вызывает setChanged().
3. Вызывает synchronizeExposedEnergyPorts(emptySet): сравнивает предоставляемые точки и инвалидирует изменившиеся позиции при необходимости.
4. Вызывает protected onEnergyPortConfigurationChanged(id), пустой по умолчанию.

Hook не вызывается из конструктора или тихого NBT restore; не повторяет обязательные действия и не требует super ради них. Ошибка callback пробрасывается, уже записанный режим автоматически не откатывается. GUI, серверный сетевой handler и BE используют один путь изменения вне FE-транзакций. FE и Fluid callbacks при миграции Lava разделяются; изменение Fluid не пересчитывает FE. Модель и клиентские уведомления принадлежат конкретной машине.

onEnergyPortAvailabilityChanged() при открытом runtime согласует распределитель и снимок предоставляемых портов; временная недоступность не отзывает физическую привязку автоматически. onEnergyPortEndpointChanged(id) проверяет null, при закрытом runtime или неизвестном ID ничего не делает; иначе удаляет запись привязки, добавляет прежнюю представленную позицию к инвалидации и согласует распределитель/предоставление, даже если геометрия прежняя. Режимы и логические handlers сохраняются.

Одна private точка synchronizeAvailableEnergyPorts() делегирует outputController.refreshAvailablePorts(). Она используется при открытии/закрытии, повороте, фактической смене режима, доступности или идентичности. Отбор осуществляет контроллер по каноническому списку и живой allowsExtract; при отсутствии выходов передаётся пустой список. Повторный список сохраняет историю оставшихся, исключённые её теряют. Сам refresh не делает setChanged, capability invalidation, GUI/ModelData, сканирование структуры. Снимок exposedEnergyPorts обновляется до адресной инвалидации старых/новых загруженных позиций, не является источником права передачи. Детальные гарантии endpoint — [energy-port-system.md](energy-port-system.md#логический-и-физический-обработчики).

Вызовы согласования и уведомлений производятся на безопасных границах вне FE-транзакции. При обычном событии вне транзакции — сразу; если изменение обнаружено внутри транзакции, живой запрет новых операций действует немедленно, а согласование вызывается владельцем в ближайшей контролируемой точке после её завершения. Реализация не обнаруживает открытые транзакции автоматически, не вводит универсальной очереди/commit-подписки. Судьба уже начатой передачи при смене доступности до root commit отдельно не согласована; автоматический rollback по факту смены режима не гарантирован.

## Сохранение и восстановление

saveAdditional/loadAdditional валидируют аргумент и требуют привязанный процесс. Каждый уровень вызывает super и отвечает за собственное состояние: FE, настраиваемые порты, редстоун и необязательный PersistentGenerationProcess. Точный формат, строгие типы, fallback, тихое восстановление и границы клиентской сериализации — [persistence-and-networking.md](persistence-and-networking.md). Runtime, карты handlers, бюджеты и статистика не сериализуются. Не поддерживается горячая внешняя модификация NBT работающего сервера. Отдельная миграция старых сохранений не требуется на текущем этапе.

## Серверный тик: FULL-TICK-OR-PAUSE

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
2. Прочитать generationPerTick из GeneratorEnergySpec, вычислить long freeSpace = capacity - storedEnergy. При недостатке места вернуть false. Спецификация гарантирует положительную порцию, не превышающую ёмкость ([024](decisions/AS-MACHINE-024.md)).
3. isRedstoneBlockingOperation(): true означает штатный отказ.
4. Получить обязательный GenerationProcess, вызвать prepareProductionTick(); false означает штатный отказ.
5. Вызвать EnergyComponent.storeProducedEnergy(generationPerTick).
6. Если результат не равен generationPerTick, выбросить IllegalStateException. Иначе записать фактическое количество в currentProductionRate, вызвать onProductionTickCompleted() ровно один раз и вернуть true.

Штатная пауза до подготовки не списывает новое топливо и не уменьшает активный цикл. Накопленная FE сохраняется, может передаваться при разрешении портов. При свободных 30 FE и номинальной порции 40 FE производство ждёт освобождения полного объёма; это не потерянная энергия, частичной генерации или компенсации нет. Выходной бюджет не ограничивает внутреннее производство.

Не вводить переопределяемый canProduce(int amount), Strategy заполнения FE-буфера или топливные hooks в генераторную базу. Общий storeProducedEnergy() сохраняет разрешённую частичную вставку в иных сценариях; внешняя INPUT также может быть частичной. Только общий алгоритм генерации требует полной порции.

### Исключительная неполная запись

Fail-fast: при неполной записи после подготовки нет Completion, ненулевой статистики успеха, штатного production hook и второго Push. Исключения не маскируются. Успешная запись предшествует вызову Completion: если сам Completion или последующий callback выбрасывает исключение, автоматического отката уже записанной FE/подготовки нет. Общей транзакции всего серверного тика нет. Транзакционный старт топливного цикла ([025](decisions/AS-MACHINE-025.md)) не делает атомарной нетранзакционную запись произведённой FE.

### Структура и редстоун

Готовность структуры, серверный runtime и доступность отдельного порта — независимые условия. isStructureReady() по умолчанию true; будущий мультиблок возвращает true для подтверждённой FORMED и false для UNFORMED/SUSPENDED. Это лёгкое чтение состояния без сканирования, force-load, мутаций, callbacks и проверок топлива/FE/редстоуна/режима порта. Генератор не знает о хэтчах, assemblyId и статусах сборки.

При неготовой структуре runtime не закрывается: первый Push фильтрует доступность и обновляет снимок распределителя (включая пустой); производство не подготавливается, hook получает false, второго Push нет. FE, настройки и оплаченный цикл сохраняются. Специфические аварийные последствия будущих реакторов не определены.

RedstoneController ограничивает только производство через isRedstoneBlockingOperation(). Редстоун не закрывает Push/Pull, не определяет готовность структуры и не передаётся в EnergyComponent, FE-политику или GenerationProcess. Точный публичный контракт — [028](decisions/AS-MACHINE-028.md).

## Статистика и уведомления

- getCurrentProductionRate() возвращает фактически сохранённую полную порцию последнего обработанного серверного тика или 0 при штатной паузе/закрытом runtime. isProducingEnergy() вычисляется из положительной выработки без отдельного boolean. Между изменением структуры или редстоун-режима и следующим тиком предыдущее значение может сохраняться. Статистика не пересчитывается задним числом при смене структуры.
- getCurrentTransferRate() читает EnergyTransferTracker за предыдущий завершённый игровой тик. Только подтверждённые Push/Pull; не пробы, откаты или текущий тик. При закрытом runtime возвращает 0 без чтения времени.
- Статистика временная, не сохраняется в NBT.
- onProductionStateUpdated(boolean) — protected hook с пустой реализацией; Updated, не Changed. Вызывается после каждого штатного результата вне открытых энергетических транзакций до второго Push. Даже при неизменном producing изменение топлива может требовать нового визуального варианта. Hook сообщает результат, не принуждает к перерисовке; наследник сравнивает состояние и синхронизирует только фактическое изменение.
- onEnergyChanged(), onEnergyPortConfigurationChanged(id) и onProductionStateUpdated(producing) имеют разные причины. Не объединять их и не выполнять рекурсивную генерацию, внешнюю передачу или изменение FE из визуальных hooks. Не вводить обязательные dirty-флаги, отдельный визуальный контроллер или enum причин остановки.
- ModelData, ModelProperty, VisualPort, FRONT_STATE, визуальные enum и renderer остаются у конкретной машины. При миграции Coal ориентироваться на Lava ([visual-system.md](visual-system.md)), не старые BlockState-флаги.

## Активный Push по физической топологии

Генератор координирует обход и корневые транзакции; EnergyPushTransfer выполняет передачу, EnergyOutputController применяет квоты, общий бюджет и учёт. Отдельный компонент обхода не вводится заранее; его переиспользование с накопителем рассматривается при реализации накопителя.

### Порядок и поиск получателя

- private pushEnergyToNeighbors() проверяет runtime, читает текущий игровой тик и получает локальный список через getRotatedOutputPorts(long currentTick). Фильтрация канонического порядка EnergyPortRules.portIds() по живой policy.allowsExtract(); при непустом списке Collections.rotate(ports, -Math.floorMod(currentTick, ports.size())). Канонический порядок распределителя не изменяется. Разные логические порты с одинаковым Direction сохраняются.
- private getNeighborEnergyHandler(EnergyPortId) проверяет ненулевой ID, runtime, живую политику, ServerLevel и разрешение точки через топологию. Соседняя позиция = worldPos.relative(outwardFace), сторона запроса = outwardFace.getOpposite(). Если чанк отсутствует, вернуть null без force-load. Запрос Capabilities.Energy.BLOCK выполняется заново, без кеширования получателей. Ориентация — getFacing(), NORTH при отсутствии HORIZONTAL_FACING ([024](decisions/AS-MACHINE-024.md)).

### Discovery

Для каждого доступного порта найти соседний handler и вызвать private probeEnergyAcceptance(target): открыть отдельную корневую транзакцию, пробно вызвать target.insert(maxOutputPerTick, transaction), закрыть без commit. Это наблюдение потенциального приёма, не расход источника или бюджета; корректный получатель откатывает пробу. Discovery выполняется и при пустом буфере. В карту включаются только положительные результаты. После закрытия всех проб передаётся полный снимок, включая пустой, в distribution.updatePushAvailability(map, currentTick) вне транзакции.

### Transfer

Повторно обойти тот же список. Перед каждым портом проверять runtime; остановиться при пустом буфере или исчерпанном бюджете. Повторно проверить policy и получить соседний handler. Открыть отдельную корневую транзакцию на получателя, вызвать pushTransfer.push(portId, handler, maxOutputPerTick, transaction); commit только при положительном результате. Не считать пробу гарантией успешной передачи. Контроллер ограничивает извлечение и учитывает подтверждённое количество; Push не создаёт Pull-спрос.

Первый и второй Push, а также внешний Pull используют общий OUTPUT-бюджет одного игрового тика. Повторный Discovery в том же тике заменяет текущие наблюдения без повторного сдвига предыдущего тика. Редстоун не блокирует выдачу накопленной FE. Операции выполняются последовательно в серверном контексте; независимый многопоточный доступ и разрушение генератора из энергетической операции в нарушение контракта не поддерживаются.

## Границы проверки и дальнейшая интеграция

Базовый генератор и его алгоритмы реализованы. Фактическое покрытие 80/80 JUnit, 88/88 новых GameTest и 126/126 общей игровой регрессии приведено по подтверждению разработчика в [test-matrix.md](test-matrix.md); это не новый прогон. Миграция Coal/Lava, реальные мультиблочные хэтчи, клиентская визуальная интеграция и профилирование больших массивов машин остаются отдельными задачами. Текущая Coal-реализация подлежит переходу от частичной порции с расходом топливного тика к общему FULL-TICK-OR-PAUSE. Архитектурные решения — [023](decisions/AS-MACHINE-023.md); детальная физическая топология и привязки — [energy-port-system.md](energy-port-system.md); NBT — [persistence-and-networking.md](persistence-and-networking.md).
