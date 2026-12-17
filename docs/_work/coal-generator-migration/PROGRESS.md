# Прогресс миграции Coal Generator Mk I

## Старт — 2026-12-08

База main — [e4f4ea0](https://github.com/Igor098/astral-space/commit/e4f4ea0672e45e87d1f027e12816df230d7786aa), PR #16 слит. Machine Core, EnergyRuntimeParticipant, общая FE/генераторная база, самостоятельная Item-система и композиция FE + Item на тестовой BE реализованы. Конкретный Coal ещё использует прежний контур. Следующий блок после Coal — Fluid-runtime, затем Lava.

### Подтверждённая исходная точка

- Этап 9 — 20/20; проектирование A.1–A.10 — 10/10; самостоятельный Item — 14/14 строк прежнего рабочего плана. Исторический аудит 10.1 — 6/10, миграция этапа 10 — 0/11. Не пересчитывать по новой рабочей разбивке.
- На ревизии исходников [5c963f8](https://github.com/Igor098/astral-space/commit/5c963f8ee52b88da212685218142cfb4cc604210) подтверждены 181/181 required GameTest, 2.662 s, и успешный clean build. 429 Item + 9 StrictCodecs — новые методы JUnit, не число всех исполнений. Все 789 ID матрицы сохранены. Отдельная генерация Javadoc не подтверждена.
- Ревью постоянной документации Item принято, рабочий каталог очищен. История — [финальный Item-checkpoint](https://github.com/Igor098/astral-space/tree/c32bd86a983c92fede7cf635ea8ba78b36371c7c/docs/_work/item-system).
- Открытый исторический PR #8 служит источником решений; не использовать его как рабочую ветку. Неполную историческую нумерацию этапа 10 не восстанавливать по предположению.

### Текущий статус

| Блок | Статус |
|---|---|
| 0. Подготовка | Ветка и рабочий план подготовлены; ревью checkpoint и сверка зависимостей впереди |
| 1–3. Серверная миграция | Не начата |
| 4–6. Menu/сеть/визуализация | Не начаты |
| 7. Cleanup кода | Не начат |
| 8–9. Итог и PR | Не начаты |

Согласован переход к отдельной ветке и checkpoint. Новые API и технические решения не утверждались. В этом коммите меняются только три рабочих Markdown-файла; production, тесты, ресурсы, сборка и постоянная документация не затрагиваются. Новый запуск тестов не выполнялся.

При восстановлении контекста замечена устаревшая формулировка этапа 2 постоянного плана о несогласованных codec/ContainerData: точные контракты уже зафиксированы в спецификации Coal, их фактическая интеграция ещё предстоит. Исправить при соответствующей актуализации документации, не менять контракт попутно.

**Следующий шаг после ревью текущего коммита:** сверить production-исходники Coal и готовой базы, реальные зависимости прежней инфраструктуры, определить границу первого компилируемого серверного изменения и представить её владельцу. Не начинать правки Java до этого согласования.

## Контрольная точка — 2026-12-09

**Текущая работа:** локальная миграция Coal, блок 4 (Codec и Menu), остановились непосредственно перед переработкой `ContainerData`. Изменения Java выполняет владелец, по сообщениям и фрагментам кода в ходе ревью; полный локальный diff не проверен. На момент фиксации код не компилируется из-за оставшихся зависимостей Coal от прежней реализации. Java и тесты не закоммичены в ветку; этот checkpoint не является подтверждением сборки.

| Блок | Текущее состояние |
|---|---|
| 0. Подготовка | Ревью плана и аудит исходных зависимостей выполнены |
| 1. Серверная база | Основная реализация локально; ревью отдельных фрагментов, сборка не подтверждена |
| 2. Item и топливо | Основная реализация локально; ревью отдельных фрагментов, сборка не подтверждена |
| 3. Persistence и серверная интеграция | save/load, capability и ticker подключены локально; интеграционные проверки впереди |
| 4. Codec и Menu | Кодек принят по ревью, тестовый файл подготовлен; ContainerData и меню ещё не адаптированы |
| 5–7. Сеть, визуализация, cleanup | Предстоят |
| 8–9. Итог и PR | Предстоят |

### Локальные изменения и принятые решения

- Coal наследует AbstractGeneratorBlockEntity; GeneratorEnergySpec(40_000L, 80, 40), пять FE-портов OUTPUT/DISABLED (BACK по умолчанию OUTPUT). Самостоятельный ItemRuntimeParticipant, пять Item-портов INPUT/SERVICE/DISABLED (TOP по умолчанию INPUT), общий маршрут в один слот fuel (индекс 0, вместимость 64), независимые конфигурации. FRONT не имеет ресурсных портов. Конфигурационные объявления и сборка зависимостей сделаны владельцем локально; сверить полный класс после push.
- FuelCycleComponent привязан через FuelCycleGenerationProcess; фильтр использует FuelValues, исключает пустые ресурсы, crafting remainder и неположительное время горения. tryConsumeFuel списывает один предмет в переданной транзакции, возвращает OptionalInt длительности, не создаёт/завершает транзакцию и не запускает цикл сам. calculateTotalBurnTime использует long (remainingTicks + amount * burnTime); determineFrontState выбирает OFF при отсутствии производства и порог 8000 для RUNNING_NORMAL/RUNNING_LOW_FUEL.
- frontState хранится в BE. onProductionStateUpdated изменяет поле, отмечает dirty и уведомляет только при смене состояния. FE и Item callbacks делегируют notifyVisualStateChanged(), который проверяет серверный контекст и вызывает sendBlockUpdated с Block.UPDATE_CLIENTS; повторно не маркирует dirty и не инвалидирует capabilities.
- Публичные перегрузки чтения/изменения режимов по MachineSide проверяют аргументы, один раз находят ID в карте и делегируют участнику/родителю. Отсутствующий порт: null при чтении, false при изменении; DISABLED — существующий порт. getItemHandlerForSide(Direction) делегирует физический доступ участнику; регистрация Capabilities.Item.BLOCK добавлена в EnergyCapabilitiesRegistration. FE-регистрация сохраняется, Lava не меняется.
- getBurnTime()/getBurnDuration() делегируют remainingTicks/totalTicks; getFrontState() возвращает поле. Публичный геттер внутреннего storage не добавляем: createMenu получает itemParticipant.getStorage() непосредственно.
- saveAdditional/loadAdditional: проверка аргумента, super, Item save/load, front_state через enum.name(); getStringOr с OFF, valueOf с узким catch IllegalArgumentException и fallback OFF. Без уведомлений, повторного dirty, проверки открытости runtime или миграции старого NBT.
- Согласован новый protected final @NonNull ServerLevel requireServerLevel() в AbstractMachineBlockEntity: pattern matching instanceof ServerLevel и !isRemoved(); иначе IllegalStateException("Machine server context is not available"). CLOSED допустим, проверки чанка/присутствия владельца не добавляются. Подробный Javadoc принят. Предупреждение IDE о ресурсе относится к заимствованному ServerLevel: закрывать его нельзя; при необходимости точечно настроить инспекцию, результат настройки не подтверждён.
- Согласован общий public static void serverTick(Level, BlockPos, BlockState, AbstractGeneratorBlockEntity) в AbstractGeneratorBlockEntity, делегирующий существующему protected final void serverTick(). Сигнатура и Javadoc приняты. Старый статический Coal-метод удалён по подтверждению владельца; существующая ссылка CoalGeneratorBlockEntity::serverTick оставлена (наследуемый статический метод), getTicker и Lava не меняем. Оба расширения общего API дополнительно проверить и документировать после интеграции.
- MachinePortDataCodec: Energy INPUT=1/OUTPUT=2, добавлены encodeItem/decodeItem с null=-1, DISABLED=0, INPUT=1, OUTPUT=2, SERVICE=3; неизвестный код — IAE. Side и Fluid без изменений. Javadoc обновлён владельцем. Lava BE и Menu используют общий encodeEnergy/decodeEnergy; править коды вручную там не нужно, полную регрессию потребителей провести позже.
- Подготовлен и передан владельцу обновлённый MachinePortDataCodecTest.java: Energy expectations и четыре новых Item-метода (стабильные коды encode/decode, отклонение неизвестных, round-trip режимов и null). Всего 17 тестовых методов. Установка файла в локальный проект отдельно не подтверждена; при продолжении проверить наличие. Тесты не запускались: компиляция основного Coal пока блокирует даже отдельный JUnit-класс.

### Точная точка возобновления

Начать с индексов и серверного ContainerData в CoalGeneratorBlockEntity (старые индексы/реализация ещё требуют замены).

| Индекс | Значение |
|---|---|
| 0 | DATA_ENERGY (полный int, ёмкость Coal 40000) |
| 1–5 | DATA_BURN_TIME, DATA_BURN_DURATION, DATA_FRONT_STATE, DATA_PRODUCTION, DATA_TRANSFER |
| 6–11 | DATA_ENERGY_PORT_START = 6; шесть логических сторон |
| 12–17 | DATA_ITEM_PORT_START = 12; шесть логических сторон |
| 18–20 | DATA_REDSTONE_MODE, DATA_REDSTONE_BLOCKED, DATA_REDSTONE_SIGNAL |
| — | DATA_COUNT = 21 |

Использовать существующие геттеры, MachinePortDataCodec.decodeSide для индексов групп и encodeEnergy/encodeItem для режимов. Не добавлять LOW/HIGH в Coal; подтвердить полный int на реальном клиенте (32768, 40000, Integer.MAX_VALUE, -1) для начальных и последующих обновлений. DATA_OUTPUT_MASK удалять вместе с переносом зависимых потребителей; не оставлять параллельную авторитетную конфигурацию. Затем createMenu/CoalGeneratorMenu (внутреннее storage и доверенный setter, отдельное клиентское хранилище, shift-click, redstone), сетевой payload/handler, GUI и ModelData/update packets, очистка старых зависимостей, компиляция, JUnit и GameTests.

До восстановления компиляции не вводить заглушки, не коммитить промежуточный нерабочий Java-код и не отмечать проверки пройденными. После полного локального diff и push сверить все фактические изменения, включая оставшиеся старые поля/методы, BlockState и тесты. Предыдущие 181 GameTest — результат исходной точки, не этой миграции. Постоянные документы и матрицу актуализировать только по факту проверенной реализации.

### Рабочий режим

Владелец пишет production Java самостоятельно. Ассистент объясняет конкретные API (сигнатуры, назначение, аргументы, результат, крайние случаи), даёт алгоритм и проводит ревью; компактный Javadoc конкретных классов, подробные контракты общей инфраструктуры. Не выдавать полный production-код без запроса. Тестовые файлы готовит ассистент, владелец добавляет и запускает их. В репозитории ассистент меняет только docs/.

## Контрольная точка — 2026-12-09, генератор и меню

**Текущая работа:** локальная реализация `CoalGeneratorBlockEntity` завершена по плану и принята по статическому ревью; основная адаптация `CoalGeneratorMenu` выполнена. Владелец прислал полный актуальный класс BE (817 строк на момент ревью, до добавления итогового Javadoc) и подтвердил добавление Javadoc. Остальные изменения подтверждены отдельными фрагментами и сообщениями владельца. Полный diff всей рабочей копии не проверен. Java-код не опубликован; сборка всё ещё блокируется потребителями старого Coal API. Не считать этот checkpoint подтверждением компиляции или тестов.

| Блок | Текущее состояние |
|---|---|
| 0. Подготовка | Выполнена |
| 1–2. Серверная база, Item и топливо | Реализация локально, статическое ревью BE завершено |
| 3. Persistence и серверная интеграция | save/load, capability и ticker реализованы локально; проверки впереди |
| 4. Codec и Menu | Codec, ContainerData и основная адаптация меню приняты по ревью; удаление старых методов меню и интеграционные проверки впереди |
| 5. Сеть | Следующий блок; контракт разобран, новый payload ещё не представлен на ревью |
| 6. GUI и визуализация | BE-side ModelData и update-пути реализованы и приняты; Block, динамическая модель и GUI впереди |
| 7. Cleanup кода | Устаревший код внутри BE удалён; внешние потребители и старые ресурсы ещё предстоит убрать |
| 8–9. Итог и PR | Предстоят |

### Что завершено с предыдущего checkpoint

- ContainerData: реализованы все 21 значение по согласованной таблице предыдущего checkpoint; диапазоны 6–11 Energy и 12–17 Item декодируют логическую сторону через MachinePortDataCodec.decodeSide(index - start). Приватные getEnergyPortData/getItemPortData кодируют режим через соответствующий codec; FRONT передаётся как -1 (отсутствие порта). Индексы 0–5 получают энергию (int, 40000 безопасно), remaining/total ticks, frontState.ordinal(), production/transfer. Индексы 18–20 читают getRedstoneControlMode().ordinal(), isRedstoneBlockingOperation() и hasRedstoneSignal() (boolean в 0/1). set() пустой; getCount() = 21; неизвестный индекс возвращает 0. Старый DATA_OUTPUT_MASK удалён. Полный int по сети ещё не проверен.
- createMenu: сохранена проверка level != null; серверное меню получает itemParticipant.getStorage() напрямую, ContainerLevelAccess и ContainerData. MachineItemStorage совместим с существующим параметром ItemStacksResourceHandler. Не использовать внешний capability для ручного слота; отдельный публичный getter storage не введён.
- CoalGeneratorMenu (пакет modules.energy.menus): setRedstoneControlMode сохраняет stillValid(player) и withGenerator, делегирует changeRedstoneControlMode. Добавлены nullable getEnergyPortMode(MachineSide) и getItemPortMode(MachineSide): проверка side, encodeSide, чтение start + offset из data, decodeEnergy/decodeItem. withGenerator(@NonNull Consumer<CoalGeneratorBlockEntity>) проверяет action и получает актуальную BE через access.execute; stillValid остаётся обязанностью вызывающего кода. Существующие конструкторы, ResourceHandlerSlot и доверенный setter, клиентский ItemStacksResourceHandler(1), SimpleContainerData(DATA_COUNT), quickMoveStack пока сохранены. Старые getEnergyOutputMask()/getEnergySideConfiguration() должны быть удалены при переносе GUI; временных заглушек не делать.
- По просьбе владельца до сети завершили сам CoalGeneratorBlockEntity. Удалены прежние собственные FE handlers/tracker/budget/push/policy, ручная реализация ticker/топливного цикла, старые getCurrentProductionRate/getCurrentTransferRate/getEnergyHandlerForSide, toggleEnergyOutput, setRedstoneControlMode, маска и BlockState-based updateFrontState. Карта OUTPUT_PORT_IDS переименована в ENERGY_PORT_IDS во всех обращениях; сами значения ID и правила не изменены. Общая инфраструктура, ещё используемая Lava, не удаляется.
- createVisualPortsSnapshot(): неизменяемый List.copyOf, перебор ENERGY_PORT_IDS и ITEM_PORT_IDS, пропуск DISABLED. VisualPortId формируется с префиксом energy. или item. + ресурсный ID; тип ENERGY/ITEM, логическая сторона. Для зарегистрированного ID режим non-null (сверено с API участников); не проверяется готовность runtime, capability, ориентация или наличие ресурса. Начальный снимок — Energy BACK и Item TOP. INPUT ↔ SERVICE визуально эквивалентны. Порядок обхода карт не считается визуально значимым.
- Публичные static final ModelProperty<CoalGeneratorFrontState> FRONT_STATE и ModelProperty<List<VisualPort>> VISUAL_PORTS в BE; getModelData() формирует снимок через builder.with(...).build(). Не кэшировать вторую авторитетную конфигурацию.
- getUpdateTag(HolderLookup.Provider) использует saveWithoutMetadata(registries); getUpdatePacket() — ClientboundBlockEntityDataPacket.create(this). handleUpdateTag(ValueInput) вызывает super, затем requestModelDataUpdate(). onDataPacket(Connection, ValueInput) сохраняет frontState и Set.copyOf(visualPorts) до super и после него, сравнивает enum и множества; только при визуальном изменении запрашивает ModelData и при наличии клиентского level вызывает sendBlockUpdated(getBlockPos(), state, state, Block.UPDATE_CLIENTS). Без dirty, capability invalidation или серверного notify. Сверено с Lava и IBlockEntityExtension ветки NeoForge 1.21.11: оба default load-пути независимо вызывают loadWithComponents; фактическое поведение на клиенте не проверено. Полный update tag по согласованному контракту; изменения только содержимого хранилищ без визуального изменения не требуют перестройки модели.
- Финальное статическое ревью присланного BE: функциональных замечаний не выявлено, явных лишних импортов нет, порядок групп полей/методов принят. Владелец подтвердил добавление Javadoc класса и getFuelBurnTime. Форматирование задаётся линтером проекта; не требовать ручного переформатирования правил портов и других подобных мест.

### Точная точка возобновления

Начать с `modules/energy/network/SetCoalGeneratorPortModePayload.java` (внутри src/main/java/ru/greatdragonx/astralspace/). Эталон — существующий SetLavaGeneratorPortModePayload; реализация нового файла ещё не подтверждена.

- Record: MachineSide side, VisualPortType portType, String modeId; implements CustomPacketPayload. TYPE — Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID, "set_coal_generator_port_mode"); type() возвращает TYPE. STREAM_CODEC типа StreamCodec<FriendlyByteBuf, SetCoalGeneratorPortModePayload>: composite(enumCodec(MachineSide.class), ::side, enumCodec(VisualPortType.class), ::portType, ByteBufCodecs.stringUtf8(32), ::modeId, ::new) с ссылками на новый record. Не вводить отдельный сетевой формат для Coal; ограничения на допустимые значения применяет серверный handler.
- Затем SetCoalGeneratorPortModeHandler: сверить актуальный Lava handler и регистрацию сети; проверить ServerPlayer, CoalGeneratorMenu, stillValid и актуальную BE через withGenerator. ENERGY принимает disabled/output; ITEM — disabled/input/service; FLUID/GAS, неизвестные строки и FRONT не изменяют состояние. Делегировать changeEnergyPortMode/changeItemPortMode, не дублировать политику, dirty или invalidation. Повтор текущего режима не изменяет конфигурацию. Редстоун-пакет сохраняется. Новый payload/handler зарегистрировать; прежний toggle удалить после переноса потребителей.
- Далее согласованный порядок: CoalGeneratorBlock (удалить устаревшие OUTPUT_* и FRONT_STATE BlockState, сохранить FACING, ориентацию и lifecycle), динамическая модель мира по ModelData (ориентир Lava), GUI (GuiSideConfigTab, независимая конфигурация FE/Item, статусы и обычное preview), окончательный cleanup Coal-специфичных mapper, payload/handler, старых ресурсов и тестовых ссылок. Не вводить заглушки или параллельную конфигурацию. Уточнить границы связанных правок Block/модели/ресурсов, чтобы избежать промежуточного нерабочего коммита.
- GUI: порядок статусов REDSTONE_DISABLED, BUFFER_FULL (свободно меньше 40 FE), затем frontState/остаток цикла (RUNNING при remaining > 0, иначе NO_FUEL для OFF). Точные области текстур и размещение совместных портов сверить при переносе; не менять ранее согласованные визуальные контракты.

### Проверки и рабочий режим

Нового запуска тестов не было. Предыдущие 181/181 GameTest относятся к Item-базе, а не миграции Coal. Проверить существование и содержание обновлённого MachinePortDataCodecTest.java в локальной копии: ранее его передача была заявлена, но создание и установка файла не подтверждены; при необходимости подготовить проверенный файл заново. Сверить всех потребителей общего codec, включая Lava, тесты requireServerLevel и общего ticker, конкретные CG-G/CG-M/CG-N/CG-V, ручной доступ/shift-click, физические unload/reload и дисковый restart. Отдельно проверить на реальном клиенте начальные и последующие полные int (32768, 40000, Integer.MAX_VALUE, -1), синхронизацию BE, визуальные изменения, GUI и сетевые запросы. Не утверждать покрытие или успешную сборку до фактических результатов.

Владелец пишет production Java, ассистент объясняет конкретные API и алгоритмы, проводит ревью, готовит тесты и Javadoc; в репозитории ассистент изменяет только docs/. Соблюдать форматирование линтера. Не дробить мелкие однотипные правки без необходимости. Не менять согласованные контракты, постоянную документацию и матрицу до подтверждения реализации. Перед публикацией локального Java-кода учесть удалённые docs-коммиты ветки, интегрировать их без force-push и потери локальных изменений.

## Решение — 2026-12-09, общая сеть портов

Владелец предложил обобщить payload и пакет, согласовал общее решение для Coal и Lava. Это осознанное изменение ранее согласованного сетевого контракта (спецификация Coal явно называла SetCoalGeneratorPortModePayload/Handler и astralspace:set_coal_generator_port_mode). Нижеследующее решение заменяет только сетевую часть прежних точек возобновления; все остальные контракты и результаты ревью сохраняются. Реализация ещё не начата/не представлена на ревью. Постоянную документацию актуализировать по факту реализации.

### Контракт и ответственность

- `common.machine.menu.PortConfigurableMenu`: интерфейс по аналогии с RedstoneConfigurableMenu, метод `void setPortMode(@NonNull ServerPlayer player, @NonNull MachineSide side, @NonNull VisualPortType portType, @NonNull String modeId)`. Серверный запрос к механизму, обслуживаемому текущим меню; конкретное меню отвечает за допустимость взаимодействия и применение запроса к актуальной BE.
- `common.network.SetMachinePortModePayload`: record(MachineSide side, VisualPortType portType, String modeId) implements CustomPacketPayload. TYPE — astralspace:set_machine_port_mode. STREAM_CODEC типа StreamCodec<FriendlyByteBuf, SetMachinePortModePayload>, тот же composite как у Lava: enumCodec для side/type, stringUtf8(32) для modeId, соответствующие record-accessors и конструктор. Не добавлять координаты, тип машины или отдельный ID BE; запрос относится к текущему открытому меню игрока. Не смешивать с MachinePortDataCodec и NBT.
- `common.network.SetMachinePortModeHandler`: по аналогии с SetMachineRedstoneModeHandler проверить ServerPlayer, текущее player.containerMenu instanceof PortConfigurableMenu, stillValid(player); делегировать setPortMode(player, side, portType, modeId). Общий handler не знает конкретных меню/BE, режимов ресурсов и их политики.
- CoalGeneratorMenu и LavaGeneratorMenu реализуют интерфейс, сохраняют проверку stillValid(player) в методе и используют withGenerator/ContainerLevelAccess для актуальной BE соответствующего типа. Преобразование строки в типизированный режим — в конкретном меню, не в общем handler. Coal: ENERGY disabled/output, ITEM disabled/input/service; Lava: ENERGY disabled/output, FLUID disabled/input/service. Остальные типы, неизвестные строки, FRONT не приводят к изменению. Делегирование действующим changeEnergyPortMode/changeItemPortMode/changeFluidPortMode; допустимость стороны/режима и побочные эффекты — ответственность BE/участника, без прямой мутации конфигурации, повторного dirty или invalidation. Не вводить универсальный ресурсный runtime.
- Зарегистрировать один новый playToServer в MachineNetworkRegistration, сохранив существующий общий redstone payload и версию регистратора "1". Согласованный объём: модифицированные клиент и сервер одной актуальной версии; не сохранять устаревшие сетевые запросы ради смешанных версий. После перевода отправителей и проверки ссылок удалить ToggleCoalGeneratorOutputPayload/Handler, SetLavaGeneratorPortModePayload/Handler и EnergyNetworkRegistration, если регистрация пуста. Перенести/адаптировать существующие тесты Lava payload и дополнить общими/интеграционными проверками. GUI Coal переводится на общий пакет при своей миграции; GUI Lava меняет только сетевую отправку.
- Не менять Lava BE, Fluid-runtime, баланс, числовую раскладку меню LOW/HIGH, алгоритмы и визуальное поведение Lava. Сохранить все 789 ID матрицы; проверить регрессию сетевой настройки обоих генераторов, отклонение неподдерживаемых меню/ресурсов/режимов/сторон, повтор запроса, актуальную BE, серверную авторитетность.

### Точка продолжения

1. Создать PortConfigurableMenu в common.machine.menu; ориентир — RedstoneConfigurableMenu.
2. Создать SetMachinePortModePayload и SetMachinePortModeHandler в common.network; зарегистрировать в MachineNetworkRegistration.
3. Реализовать контракт в CoalGeneratorMenu и LavaGeneratorMenu, перенести отправку Lava; Coal GUI — при переходе на новый GuiSideConfigTab.
4. Продолжить ранее согласованный план Block/динамическая модель/GUI, затем удалить старые сетевые и прочие Coal-specific зависимости. Все связанные правки довести до компилируемого состояния без временных заглушек.
5. Интеграционные проверки и обновление постоянных документов с учётом согласованного общего сетевого контракта.

Изменяются только рабочие Markdown-файлы. Java-код, ресурсы и тесты не изменены этим checkpoint; компиляция и тесты не запускались. Не выдавать общую сеть за реализованную. Владелец пишет production Java самостоятельно; ассистент предоставляет конкретные сигнатуры, алгоритмы, Javadoc и ревью. Форматирование линтера сохраняется.

## Контрольная точка — 2026-12-09, сеть и блок завершены

**Текущая работа:** локальная миграция Coal. Общий сетевой контур реализован по ранее согласованному решению, основные меню Coal/Lava адаптированы, LavaScreen переведён на новый пакет; реализация CoalGeneratorBlock принята по статическому ревью. Владелец предложил остановиться перед созданием reader/model Coal и обсудить обобщение динамической визуализации, поскольку в моде будет много блоков с динамической отрисовкой. Не считать какой-либо вариант общей модели согласованным или реализованным.

| Блок | Текущее состояние |
|---|---|
| 0. Подготовка | Выполнена |
| 1–3. Серверная реализация и интеграция | Coal BE локально реализована, статическое ревью завершено; сборка и проверки впереди |
| 4. Codec и Menu | Основной API и ContainerData приняты; очистка старого API меню и проверки впереди |
| 5. Сеть | Общие классы, регистрация, меню и отправка Lava реализованы локально; Coal GUI ещё использует старый toggle; тесты не запускались |
| 6. Визуализация и GUI | BE-side ModelData/update-пути и CoalGeneratorBlock приняты; следующее действие — обсуждение общей динамической модели, затем модель/ресурсы и GUI |
| 7. Cleanup | Старые методы BE и свойства BlockState удалены; старые Lava payload/handler и их регистрация удалены по сообщению владельца; остальные зависимости предстоят |
| 8–9. Итог и PR | Предстоят |

### Локальные изменения после решения об общей сети

- Создан `common.machine.menu.PortConfigurableMenu` с void setPortMode(ServerPlayer, MachineSide, VisualPortType, String); обязательные аргументы @NonNull, Javadoc контракта принят. Созданы `common.network.SetMachinePortModePayload` и `SetMachinePortModeHandler`. Payload — три согласованных компонента и тот же composite enumCodec/enumCodec/stringUtf8(32); TYPE исправлен с ошибочно оставшегося generic Lava на SetMachinePortModePayload. Handler проверяет ServerPlayer, PortConfigurableMenu текущего меню и stillValid, делегирует запрос. Ревью фрагментов завершено.
- MachineNetworkRegistration регистрирует redstone и общий port-mode пакет через playToServer, версия "1". На ревью замечен старый Javadoc register(), рекомендовано обновить; отдельно подтверждение правки не получено.
- CoalGeneratorMenu реализует setPortMode с requireNonNull всех аргументов, stillValid и маршрутизацией ENERGY/ITEM в приватные setEnergyPortMode/setItemPortMode. Energy принимает disabled/output; Item disabled/input/service; остальные строки игнорируются, делегирование через withGenerator и change*PortMode. В первом фрагменте Item ошибочно использовалось "output" для INPUT; требовалось заменить на "input". Итоговый полный helper не прислан, проверить при финальном ревью. Для FLUID/GAS рекомендованы явные пустые ветки; итоговая версия не показана.
- Согласовано единообразие публичных сетевых menu API: проверять обязательные аргументы через requireNonNull до stillValid, аннотации @NonNull в RedstoneConfigurableMenu/PortConfigurableMenu и реализациях; null — ошибка Java-контракта (NPE), недопустимый игровой запрос — без мутации. Coal setRedstoneControlMode делегирует changeRedstoneControlMode, Lava сохраняет старый BE setter. Владелец подтвердил изменение интерфейса и Lava. Проверить наличие @throws NullPointerException в обоих интерфейсах и итоговые Javadoc.
- LavaGeneratorMenu реализует общий контракт, ENERGY disabled/output, FLUID disabled/input/service; ITEM/GAS игнорируются. Пропущенный SERVICE добавлен по подтверждению владельца. LavaGeneratorScreen переключён на SetMachinePortModePayload с новым импортом; callback и GuiSideConfigTab сохранены. Старые SetLavaGeneratorPortModePayload/Handler и их запись в EnergyNetworkRegistration удалены по сообщению владельца. Lava BE, баланс, LOW/HIGH и остальная визуализация не менялись.
- EnergyNetworkRegistration пока необходим для ToggleCoalGeneratorOutputPayload/Handler; удалить их и пустую регистрацию после перевода Coal GUI. Общий payload зарегистрирован только в MachineNetworkRegistration. Не сохранять старые сетевые форматы ради совместимости смешанных версий.
- Передан SetMachinePortModePayloadTest.java (10 тестовых методов заявленного покрытия: прежний round-trip, стороны, TYPE, точный сетевой ID, все VisualPortType, Item, неизвестные modeId, граница 32 и отклонение слишком длинных строк при encode/decode). Целевой путь src/test/java/ru/greatdragonx/astralspace/common/network/SetMachinePortModePayloadTest.java; заменить старый SetLavaGeneratorPortModePayloadTest. Наличие файла в локальном проекте и удаление старого теста отдельно не проверены; владелец согласился перейти дальше. Компиляция и запуск тестов не подтверждены. Проверить сам файл и фактическое покрытие при итоговой интеграции.
- CoalGeneratorBlock: удалены FRONT_STATE и пять OUTPUT_* BooleanProperty/EnumProperty, оставлен FACING = HORIZONTAL_FACING. Конструктор и createBlockStateDefinition регистрируют только FACING, NORTH по умолчанию; ковариантный @NonNull CoalGeneratorBlockEntity newBlockEntity; rotate/mirror/getStateForPlacement/codec/getTicker сохранены, клиентский ticker null, серверная ссылка CoalGeneratorBlockEntity::serverTick использует общий статический адаптер. useWithoutItem переведён на проверку типа актуальной BE и открытие меню непосредственно через неё, по Lava: клиент SUCCESS, сервер с ожидаемой BE SUCCESS (открывает меню при ServerPlayer), без подходящей BE PASS. Фрагменты приняты. Предложен Javadoc класса, добавление отдельно не подтверждено. Переход на четыре FACING-состояния требует замены прежнего multipart и проверки старых потребителей. Не добавлять ручную lifecycle/capability invalidation при повороте: это обязанность AbstractMachineBlockEntity.setBlockState.
- Все перечисленные Java-правки находятся локально у владельца; в GitHub пока доступна исходная production-реализация. Полный diff ветки после push и успешная компиляция не подтверждены. Не отмечать реальные сетевые/клиентские проверки выполненными.

### Точная точка возобновления — проектирование общей динамической визуализации

Сначала обсуждение архитектуры, не создание очередной копии модели Lava. На текущей точке CoalGeneratorModelDataReader и CoalGeneratorBlockStateModel не представлены на ревью и их создание не подтверждено. Прежняя рекомендация реализовать отдельный reader Coal отложена по инициативе владельца.

Исходники для сверки: modules/energy/client/model/LavaGeneratorModelDataReader.java, LavaGeneratorBlockStateModel.java; common/machine/visual и common/machine/visual/layout; регистрация custom unbaked model, blockstate/model JSON и существующие тесты; постоянные visual-system.md, persistence-and-networking.md, coal-generator-mk1.md, test-matrix.md. Сверить действительные источники и не проектировать заново уже реализованный PortLayout.

Фактические наблюдения из просмотренного Lava-кода:
- Reader получает ModelData через BlockAndTintGetter.getModelData(pos), затем ключи конкретной BE; fallback OFF и пустой список визуальных портов. Coal и Lava имеют разные enum лицевой панели и разные ModelProperty; общие VisualPort/VisualPortType уже существуют.
- LavaGeneratorBlockStateModel implements DynamicBlockStateModel; body и три front parts, PortModelKey(type, side, offsetU, offsetV, scale), карта запечённых портов, выбор front part, collectParts, particleIcon, createGeometryKey. GeometryKey учитывает модель, BlockState, front state и множество активных port keys.
- Unbaked использует RecordCodecBuilder, custom ID lava_generator_dynamic, идентификаторы body/front/energy/fluid и Quadrant rotationY; resolveDependencies, bake через SimpleModelWrapper, подготовка ключей из поддерживаемых пресетов PortLayout, стороны кроме FRONT, матричные повороты/смещение/масштаб и ComposedModelState. groupPortsBySide, calculatePortPlacements и toPortModelKey почти не зависят от конкретного генератора.
- Это база для анализа переиспользования, а не утверждение, что вся модель должна стать одним классом. Обсудить общие части (чтение ModelData с fallback, размещение, bake, преобразования, ключ кэша, зависимости и формат JSON) отдельно от специфичных (front state/part, набор поддерживаемых ресурсов и сторон, геометрия, дополнительные динамические элементы). Оценить композицию, ограниченное обобщение и общий data-driven loader; не навязывать всем будущим механизмам три состояния фронта и геометрию генератора. Учесть многоблочные машины, но не расширять текущий этап до их реализации.
- При проектировании сохранить разграничение клиентского model/render и серверного runtime. Визуальная проекция не владеет ресурсной конфигурацией, не управляет capabilities. ModelData берётся из согласованного BE-контракта; не получать BE напрямую в render-path без обоснования. Сохранить эквивалентность геометрических ключей и реально собранных частей, повороты и пресеты, fallback при отсутствии данных, отсутствие лишнего bake на render-path; проверять на исходниках и тестах. GUI preview пока обычное, без расширения на ModelData.
- Объём изменения Lava для общего renderer пока не согласован (ранее разрешён только сетевой перенос). Согласовать API, границы миграции, регистрацию и ресурсы отдельно; затем обновить рабочий план. Не изменять постоянные документы и ID матрицы до согласованной реализации. Старые Coal multipart/mapper/GUI и прочие зависимости устранять после определения нового подхода.

### Что остаётся после проектирования

Реализация согласованной общей визуальной инфраструктуры и Coal world model, регистрация custom model, замена blockstates/models и необходимые текстуры; перенос Coal GUI на GuiSideConfigTab и общий payload; удаление старых меню/mapper/toggle/ресурсов и связанных тестовых ссылок. Проверки clean build, JUnit, GameTests, настоящий модифицированный клиент (int, меню, сеть, ModelData, повороты/размещение портов), реальные unload/reload и дисковый restart. Предыдущие 181 GameTest относятся к исходной Item-базе, не текущей миграции. Не вводить заглушки или промежуточный нерабочий production-коммит. Владелец пишет Java; ассистент объясняет API, ревью, готовит тесты и Javadoc, в репозитории меняет только docs/. Соблюдать линтер.

Этот checkpoint изменяет только рабочие Markdown-файлы. Новая архитектура динамической модели пока не утверждена, Java/ресурсы/тесты не менялись ассистентом, новых запусков проверок нет. При публикации локальных изменений интегрировать удалённые docs-коммиты без force-push и потери работы.

## Решение — 2026-12-10, общая динамическая визуализация

Владелец согласовал пробное внедрение общего data-driven подхода для большого числа будущих механизмов. Решение уточняет точку продолжения от 2026-12-09 и расширяет блок 6 на миграцию визуальной части Lava. Это согласованное направление реализации, не подтверждённая работоспособность или окончательный контракт всех сигнатур. Постоянные документы и существующие ID требований пока не изменяются.

### Принципы и границы

- Сохранить ADR 021/022 и существующее разделение: серверная конфигурация определяет права и режимы, ModelData — неизменяемая визуальная проекция. Не менять ресурсные права, lifecycle, NBT/сетевые контракты, баланс, GUI preview и серверную архитектуру Lava. Сохранить FACING и существующие механизмы клиентской синхронизации. Нет прямого получения BE в render-path.
- Не копировать конкретную Lava-модель в Coal. Общий корпус — обязательный BlockModelPart. Независимые необязательные компоненты: сменные статические части и ресурсные порты. Не вводить общий интерфейс ModelComponent, универсальную иерархию или обязательное понятие frontState; сохранять конкретные enum и их текущую сериализацию в BE. Сменные области произвольного количества, каждая выбирает один заранее описанный вариант.
- Общие свойства одного экземпляра ключа ModelProperty: VISUAL_PORTS — List<VisualPort>; VISUAL_VARIANTS — Map<VisualSlotId, VisualVariantId>. BE формирует неизменяемый снимок, client reader использует общие ключи, fallback пустые коллекции. Вариант, отсутствующий в данных или не описанный в JSON, заменяется default этой области; неизвестная область не добавляет геометрию. Согласовать в деталях валидацию и порядок выбора при реализации. Не включать в ключ кэша лишние данные BE.
- Порты: декларативная модель и набор логических сторон отдельно для каждого VisualPortType. Общая система допускает все шесть MachineSide, включая FRONT; конкретная конструкция может исключить любую сторону. Для Coal/Lava FRONT не разрешён. PortLayout сохраняется без изменений (0–2 порта на стороне, три пресета). Не вводить новые размеры, именованные области портов, стыковку транспорта, анимацию, более двух портов на стороне и динамическую геометрию мультиблоков.
- Запекание выполняется при загрузке ресурсов: зависимости всех частей, корпус, варианты каждой области, комбинации объявленных типов/сторон/пресетов. Runtime только разрешает отображаемые варианты и выбирает запечённые части. Сохранить ориентацию и геометрические преобразования Lava, добавить FRONT при реализации общей стороны. Общее разрешение визуального состояния для collectParts/createGeometryKey; ключ включает идентичность модели, BlockState и реально выбранную геометрию вариантов и портов, не произвольный порядок входного снимка, режим INPUT/SERVICE или количество ресурсов. Проверить согласованность ключа с фактической геометрией, fallback и обработку несовместимых данных; точные структуры и политика ошибок ещё уточняются.

### Структура (согласованные рабочие имена)

В common/machine/visual:
- VisualSlotId — идентификатор независимой сменной области модели.
- VisualVariantId — идентификатор варианта в контексте области.
- MachineModelProperties — общие ModelProperty для двух снимков.
- VisualPortId/VisualPort/VisualPortType и layout/ сохраняются.

В client/model/machine:
- MachineModelDataReader — чтение общих свойств из BlockAndTintGetter.getModelData(pos).
- variant/VariantSlotDefinition — default и отображение variant ID на Identifier модели.
- variant/VariantModelComponent — запечённые варианты и выбор частей.
- port/PortModelDefinition — модель порта и множество поддерживаемых сторон.
- port/PortModelKey — тип, сторона и параметры размещения, как в существующей Lava.
- port/PortModelComponent — запекание и разрешение геометрии портов через PortLayout.
- MachineBlockStateModel implements DynamicBlockStateModel — композиция корпуса и двух независимых компонентов, общие collectParts/particleIcon/createGeometryKey. Вложенный Unbaked implements CustomUnbakedBlockStateModel — codec, зависимости, bake и общий custom loader.

Всего десять новых верхнеуровневых классов (плюс вложенный Unbaked и необходимые внутренние структуры по факту). Не вводить общие фабрики или расширения без конкретной необходимости. Точные Java-сигнатуры и инварианты уточнять перед каждым шагом.

### Проект JSON

Рабочий формат одного facing-варианта (не готовый файл ресурсов, точные пути моделей Coal ещё сверить):

```json
{
  "type": "astralspace:machine_dynamic",
  "body": "astralspace:block/coal_generator/body",
  "rotation_y": 0,
  "variant_slots": {
    "front": {
      "default": "off",
      "variants": {
        "off": "astralspace:block/coal_generator/front_off",
        "running_normal": "astralspace:block/coal_generator/front_running",
        "running_low_fuel": "astralspace:block/coal_generator/front_low_fuel"
      }
    }
  },
  "ports": {
    "energy": {
      "model": "astralspace:block/common/energy_port/model",
      "sides": ["back", "left", "right", "top", "bottom"]
    },
    "item": {
      "model": "astralspace:block/common/item_port/model",
      "sides": ["back", "left", "right", "top", "bottom"]
    }
  }
}
```

variant_slots и ports необязательны. Для Lava — тот же loader и Java-модель, собственные variant IDs/ресурсы и energy/fluid. Сохранить четыре facing и rotation_y как в Lava. В JSON нет серверных режимов и разрешений. Рабочий формат согласован для пробной реализации; точные codec-правила, стабильность ID, валидация, сообщения ошибок и ресурсные пути уточняются до реализации соответствующего компонента.

### Порядок реализации и точка продолжения

1. VisualSlotId и VisualVariantId: два небольших неизменяемых record со String value по образцу VisualPortId. Проверки null, isBlank, leading/trailing whitespace через strip; без нормализации, регистр значим. Детальный Javadoc по стилю проекта. Не вводить общий базовый идентификатор. Не менять существующие ID.
2. MachineModelProperties, затем MachineModelDataReader с общими ключами и fallback; не удалять старые ключи/reader до переноса потребителей.
3. VariantSlotDefinition и VariantModelComponent: описание, codec/валидация, зависимости, bake и разрешение.
4. PortModelDefinition, PortModelKey, PortModelComponent: использовать существующий PortLayout, типы/стороны и пресеты, сохранить матричные преобразования.
5. MachineBlockStateModel и вложенный Unbaked, общий loader/регистрация; композиция и ключ геометрии. Точные структуры результата согласовать при реализации.
6. Сначала перенести визуализацию Lava, сохранив текущее поведение, ModelData/update-пути, ресурсы, баланс и runtime. Удалять прежние Lava reader/model/loader только после переноса всех потребителей. Реальная клиентская проверка возможна только после устранения блокирующих зависимостей Coal, не утверждать независимый успешный прогон заранее.
7. Интегрировать Coal: общие свойства ModelData, JSON/геометрия, затем GUI и cleanup прежних классов/ресурсов. Не создавать отдельные CoalGeneratorModelDataReader/CoalGeneratorBlockStateModel.
8. Тесты общих ID, codec, валидации, fallback, детерминированности и ключей, layout/bake/ориентаций и интеграции обоих генераторов. Полная регрессия согласно плану, реальный клиент, актуализация постоянных документов и матрицы с сохранением ID.

Непосредственная следующая задача владельца — реализовать два ID из п. 1. Java-код, ресурсы и тесты этим checkpoint не изменены; новых запусков нет. Сохраняются все прежние неподтверждённые правки и проверки, включая локальное исправление Item modeId и Javadoc. Интегрировать удалённые docs-коммиты перед публикацией локального Java, без force-push. Владелец пишет production Java, ассистент объясняет API/алгоритмы, ревьюит и готовит тесты/Javadoc; в репозитории ассистент изменяет только docs/.

## Контрольная точка — 2026-12-10, контракт визуализации и кодеки

**Текущая задача:** блок 6, общая динамическая визуализация. Первые пять из десяти согласованных верхнеуровневых классов реализованы владельцем и приняты по статическому ревью. Следующий класс — VariantModelComponent. Согласованная архитектура из предыдущего решения сохраняется.

### Опубликованный код и локальные изменения

На момент контрольной точки HEAD до документационного коммита — [f733026](https://github.com/Igor098/astral-space/commit/f733026917c7dbcdf0bfe1549066990fa572787e), «feat: сделал часть миграции угольного генератора», родитель 3680d99. В нём 20 изменённых путей Java: серверная база Coal, BE/Block/Menu, общий port-mode network, адаптация Lava меню/сетевой отправки, capability registration, MachinePortDataCodec и его тест, новый SetMachinePortModePayloadTest, удаление старых Lava payload/handler/test. Это подтверждает публикацию предыдущих локальных изменений, но не прохождение полной сборки данной ревизии.

Повторно сверены опубликованные MachineNetworkRegistration (Javadoc исправлен), оба menu-интерфейса (@NonNull и @throws NPE присутствуют), CoalGeneratorBlock (Javadoc добавлен), CoalGeneratorMenu (FLUID/GAS игнорируются явно, ошибка Item modeId исправлена: input соответствует INPUT). MachinePortDataCodecTest и SetMachinePortModePayloadTest присутствуют в дереве. Предыдущие записи об отсутствии этих файлов или публикации устарели. Полный повторный аудит Java и тестов не выполнялся.

Пять новых классов визуализации и три новых тестовых класса пока отсутствуют в опубликованном дереве f733026; их реализация и результат запуска относятся к локальной рабочей копии владельца. Точный diff временно закомментированного кода не представлен.

### Реализованные классы и контракты

| Класс | Статус |
|---|---|
| common.machine.visual.VisualSlotId | Реализован, ревью принято |
| common.machine.visual.VisualVariantId | Реализован, ревью принято |
| common.machine.visual.MachineModelProperties | Реализован, ревью принято |
| client.model.machine.MachineModelDataReader | Реализован, ревью принято |
| client.model.machine.variant.VariantSlotDefinition | Реализован, ревью принято |
| VariantModelComponent | Следующий шаг |
| PortModelDefinition, PortModelKey, PortModelComponent | Предстоят |
| MachineBlockStateModel / Unbaked | Предстоят |

- VisualSlotId и VisualVariantId — record(String value), Objects.requireNonNull, isBlank, сравнение со strip; регистр значим, допустимое значение сохраняется без нормализации, внутренние пробельные символы не запрещены. CODEC = Codec.STRING.comapFlatMap(Id::decode, Id::value). Приватный static @NonNull DataResult<Id> decode(@NonNull String value) создаёт record через его конструктор, возвращает DataResult.success либо DataResult.error(exception::getMessage) при IllegalArgumentException. Null от штатного строкового кодека не ожидается; NullPointerException не перехватывается, общий RuntimeException не перехватывается. Javadoc record и компактных конструкторов представлен; Javadoc CODEC дан владельцу, окончательный фрагмент после добавления не показан.
- MachineModelProperties — final utility class с приватным конструктором и двумя общими публичными static final ModelProperty: VISUAL_PORTS (List<VisualPort>), VISUAL_VARIANTS (Map<VisualSlotId, VisualVariantId>). Оба необязательны, ключи создаются единожды. Неизменяемость снимков обеспечивает производитель ModelData, не сами ключи. Класс и поля документированы.
- MachineModelDataReader — final utility class в client/model/machine, приватный конструктор; public static @NonNull @Unmodifiable List<VisualPort> readVisualPorts(@NonNull BlockAndTintGetter level,@NonNull BlockPos pos), аналогичный readVisualVariants с Map<VisualSlotId, VisualVariantId>. Обе функции проверяют аргументы, читают level.getModelData(pos).get(общий ключ), при null возвращают Collections.emptyList/emptyMap; иначе возвращают снимок без копирования. Не интерпретируют варианты и порты. Javadoc принят. Старые BE-ключи и Lava reader пока сохраняются до миграции.
- VariantSlotDefinition — public record(VisualVariantId defaultVariant, Map<VisualVariantId, Identifier> variants), идентификатор области хранится во внешней карте. Compact ctor проверяет defaultVariant и variants на null, делает Map.copyOf (отклоняет null-ключи/значения), запрещает пустую карту ("Visual variants cannot be empty") и отсутствующий default ("Default visual variant is not defined: " + defaultVariant.value()). Не запекает и не выбирает геометрию. Javadoc класса, конструктора и обоих codec-полей принят.
- VariantSlotDefinition.VARIANTS_CODEC — private static final Codec<Map<VisualVariantId, Identifier>> = StrictCodecs.rejectPartial(Codec.unboundedMap(VisualVariantId.CODEC, Identifier.CODEC)). Публичный CODEC = Codec.mapPair(VisualVariantId.CODEC.fieldOf("default"), VARIANTS_CODEC.fieldOf("variants")).codec().comapFlatMap(VariantSlotDefinition::decode, VariantSlotDefinition::encode). Приватный encode возвращает Pair.of(defaultVariant(), variants()); decode создаёт record из pair и переводит IllegalArgumentException в DataResult.error. Оба JSON-поля обязательны, валидация централизована в конструкторе, частичная карта не принимается. Не вводить RecordCodecBuilder с бросающим конструктором без обработки ошибки. Точный представленный код принят; новые правки не требуются.

### Тестирование

Передан архив astral-space-visual-contract-tests.zip с путями от корня проекта:
- src/test/java/ru/greatdragonx/astralspace/common/machine/visual/VisualSlotIdTest.java — 11 тестовых методов;
- src/test/java/ru/greatdragonx/astralspace/common/machine/visual/VisualVariantIdTest.java — 11;
- src/test/java/ru/greatdragonx/astralspace/client/model/machine/variant/VariantSlotDefinitionTest.java — 17.

Итого 39 методов заявленного нового набора (не общее число тестов проекта). Покрытие: конструкторы ID, равенство, регистр, внутренний whitespace, строковый codec; инварианты области, defensive copy, обязательные поля, round-trip JSON, недопустимый default/ID/model Identifier, отклонение частично корректной карты без partial result. Тесты используют JUnit 5 и JsonOps, без правок production ради тестируемости.

Владелец 2026-12-10 сообщил: «Пришлось часть старого кода закомментировать, чтобы тесты запустить... Все тесты прошли». Результат зафиксирован как успешный запуск в локальной временно адаптированной конфигурации, по сообщению владельца. Команда, точный суммарный счётчик, лог, перечень закомментированных файлов и охват старых тестов не предоставлены. Не приписывать конкретному git SHA успешный clean build, полный JUnit/181+ GameTests или реальные клиентские проверки. Временное комментирование не является согласованным окончательным решением и не означает переноса обязанностей старого кода.

Перед итоговой публикацией/интеграцией инвентаризировать временно отключённые участки (в том числе тесты, если были отключены), восстановить необходимые обязанности либо удалить окончательно заменённый код; проверить отсутствие случайных временных исключений, выполнить чистую сборку, полный набор JUnit/GameTests и клиентские проверки. Не изменять или удалять общие механизмы, ещё используемые Lava. Не использовать закомментированный старый код как финальное состояние PR.

### Точка продолжения — VariantModelComponent

Следующий шаг — спроектировать и реализовать client/model/machine/variant/VariantModelComponent, используя готовый VariantSlotDefinition. Перед написанием уточнить конкретные поля, типы ключей/результата и сигнатуры: подготовка всех запечённых частей через ModelBaker/SimpleModelWrapper и общий ModelState, неизменяемые снимки, выбор одного варианта каждой объявленной области; fallback на default при отсутствии/неизвестном варианте, игнорирование неизвестных областей, детерминированность обхода, эквивалентность ключа и реально выбранных частей. Пустая карта определений означает отсутствие сменных частей. Не создавать общий ModelComponent без доказанной необходимости, не привязываться к enum конкретного генератора. Точные структуры результата, валидация и API компонента пока не утверждены; согласовывать по ходу реализации. Затем PortModelDefinition/Key/Component, MachineBlockStateModel/Unbaked, визуальная миграция Lava, Coal GUI/ресурсы и cleanup.

Сохранить прежние открытые интеграционные проверки (полный int ContainerData, lifecycle, NBT, capabilities, network, повороты/ModelData, реальный клиент, физические unload/reload/restart) и все ID матрицы. Владелец пишет Java, ассистент предоставляет конкретные API/алгоритмы, сообщения исключений и полный необходимый Javadoc с указанием места, проводит ревью и готовит тесты. В репозитории ассистент изменяет только docs/. Соблюдать форматирование линтера. Интегрировать новый удалённый docs-коммит перед публикацией дальнейшего Java без force-push и потери локальных изменений.

В этом checkpoint изменены только три рабочих Markdown-файла; production Java/ресурсы/тесты ассистентом не изменялись, тесты самостоятельно не запускались.

## Контрольная точка — 2026-12-10, компонент сменных областей завершён

Блок 6, общая динамическая визуализация. Шесть из десяти согласованных верхнеуровневых классов реализованы и приняты по ревью. Точка продолжения — PortModelDefinition; его реализация и окончательное принятие ещё не подтверждены.

### Публикация и проверка текущего дерева

- [52c5f51](https://github.com/Igor098/astral-space/commit/52c5f51aadfa4849a885507b3c24c148cf8323bd), «feat: первая часть новых визуальных компонентов и коммент старого кода»: пять классов предыдущего checkpoint, тесты двух ID, временное отключение прежнего Coal-кода и его mapper-теста.
- [fe5005e](https://github.com/Igor098/astral-space/commit/fe5005eb314697d9546d3cf7cfae7d4dfd7147d7), «feat: компонент динамической модели со сменными визуальными областями»: VariantModelComponent, VariantModelComponentTest и VariantSlotDefinitionTest. Это HEAD до текущего docs-коммита.
- Сверено дерево fe5005e: все шесть классов и четыре тестовых файла присутствуют. Повторно просмотрены исходники VariantModelComponent и его теста; Javadoc класса, BakedSlot, slots, bake(), ResolvedVariants, его компактного конструктора и resolve() присутствуют. Javadoc CODEC обоих ID также добавлен. Предыдущие записи об отсутствии этих файлов в GitHub и неподтверждённом Javadoc кодеков устарели. PortModelDefinition в дереве отсутствует.

### VariantModelComponent — реализованный контракт

Пакет client.model.machine.variant. Public final class, не record; скрывает внутреннее хранение. Приватный BakedSlot(VisualSlotId slotId, VisualVariantId defaultVariant, Map<VisualVariantId, BlockModelPart> variants). Приватное final List<BakedSlot> slots, упорядоченное лексикографически по slotId.value(). Приватный конструктор List.copyOf(Objects.requireNonNull(slots, "slots cannot be null")). В BakedSlot неизменяемая карта передаётся фабрикой, отдельный компактный конструктор не нужен.

- public static @NonNull VariantModelComponent bake(@NonNull ModelBaker baker, @NonNull ModelState modelState, @NonNull Map<VisualSlotId, VariantSlotDefinition> definitions). Проверки null: "baker cannot be null", "modelState cannot be null", "definitions cannot be null". Map.copyOf перед сортировкой и запеканием отклоняет null ключи/значения. Пустая карта допустима и не вызывает запекание. ArrayList<>(snapshot.entrySet()), sort(Map.Entry.comparingByKey(Comparator.comparing(VisualSlotId::value))). Для каждой области отдельный HashMap<VisualVariantId, BlockModelPart>; для каждого варианта SimpleModelWrapper.bake(baker, modelId, modelState). В BakedSlot передаётся исходный default и Map.copyOf(bakedVariants). Порядок обхода вариантов внутри одной области не важен, выбор по ID. Один ModelState для корпуса и сменных частей. Регистрация всех зависимостей предстоит в общем Unbaked.resolveDependencies(), не внутри runtime resolve.
- Public nested record ResolvedVariants(List<BlockModelPart> parts, Map<VisualSlotId, VisualVariantId> selectedVariants). Compact ctor: requireNonNull ("parts cannot be null", "selectedVariants cannot be null"), List.copyOf и Map.copyOf, равенство размеров, иначе IllegalArgumentException("Resolved parts count must match selected variants count"). Две пустые коллекции допустимы. Это неизменяемость коллекций, а не утверждение о глубокой неизменяемости объектов Minecraft.
- public @NonNull ResolvedVariants resolve(@NonNull Map<VisualSlotId, VisualVariantId> visualVariants). Проверяет аргумент ("visualVariants cannot be null"), не копирует и не изменяет входной снимок. Обходит this.slots, а не запрошенные данные; берёт visualVariants.get(slot.slotId()). Если null или !slot.variants().containsKey(selectedVariant), заменяет на slot.defaultVariant(); проверка null выполняется первой, чтобы не вызвать containsKey(null) на immutable map. Запечённая часть получается через slot.variants().get(selectedVariant); наличие обеспечивается инвариантами определения и bake. Добавляет часть в список, фактически выбранный вариант в карту. Необъявленные области игнорируются. Возвращает ResolvedVariants, повторного запекания нет.
- Будущий collectParts добавляет resolved.parts(), createGeometryKey использует resolved.selectedVariants(), а не входной ModelData. Разрешение единым алгоритмом; порядок частей стабилен благодаря сортировке при bake. Карта selectedVariants сравнивается по содержимому, порядок обхода её ключей не является контрактом. Отсутствующий и неизвестный вариант дают тот же default, что явно запрошенный default. Согласованность общего ключа с фактической геометрией ещё предстоит проверить при интеграции. Не вводить обязательный общий ModelComponent.

### Тестирование

Сверены аннотации @Test в опубликованных исходниках:
- VisualSlotIdTest — 11 методов;
- VisualVariantIdTest — 11;
- VariantSlotDefinitionTest — 17;
- VariantModelComponentTest — 11.

Всего 50 новых методов визуального блока. Это количество методов в четырёх классах, не подтверждённое общее число тестов одного запуска. Владелец подтвердил успешный запуск предыдущих тестов и затем всех тестов VariantModelComponent («Все прошло»); точная команда, общий лог и конфигурация последнего запуска не предоставлены. Самостоятельно тесты ассистент не запускал.

VariantModelComponentTest покрывает пустой и непустой ResolvedVariants, сохранение ссылки на часть и выбранного ID, неизменяемость и независимость коллекций, несовпадение размеров, null аргументы и элементы, null аргументы bake и null в definitions до запекания, пустой компонент без запекания, игнорирование неизвестных областей в пустом компоненте, null вход resolve. Приватные UnusedPart и UnusedBaker реализуют интерфейсы Minecraft и намеренно выбрасывают AssertionError при обращении к реальной геометрии/запеканию. Это не моки реального bake и не интеграционная проверка. В build.gradle JUnit 5.14.1, без Mockito; не добавлять зависимость и не вскрывать BakedSlot или расширять production API исключительно для тестов.

Открыты: реальное непустое запекание, выбор корректных вариантов и fallback для непустых областей, игнорирование неизвестных областей при наличии известных, порядок нескольких областей, согласованность общего geometry key/collectParts, клиентские повороты и resource reload. Проверить при интеграции общей модели. Полная регрессия пока не подтверждена.

### Временное отключение старого кода — установленный перечень

По diff коммита 52c5f51 обнаружены следующие шесть изменённых legacy-файлов (относительно соответствующего Java source root):
- main/modules/energy/client/screens/CoalGeneratorScreen.java — временно отключены прежние обращения к side configuration/tooltip/click и отправке toggle; необходимо полноценное новое GUI, не считать старую настройку работоспособной.
- main/modules/energy/config/CoalGeneratorEnergyOutputMapper.java — класс закомментирован полностью.
- main/modules/energy/menus/CoalGeneratorMenu.java — закомментированы getEnergyOutputMask() и getEnergySideConfiguration(), удалены неиспользуемые импорты.
- main/modules/energy/network/EnergyNetworkRegistration.java — прежняя регистрация toggle закомментирована.
- main/modules/energy/network/ToggleCoalGeneratorOutputHandler.java — обработчик закомментирован.
- test/modules/energy/config/CoalGeneratorEnergyOutputMapperTest.java — тест старого mapper закомментирован полностью; его проверки не считать выполненными.

Это установленные изменения опубликованного diff, а не гарантия отсутствия иных локальных временных изменений. ToggleCoalGeneratorOutputPayload и старые ресурсы/прочие ссылки сверить при cleanup. После переноса обязанностей на новую модель, GUI и сеть удалить действительно заменённый legacy, восстановить/заменить необходимые тесты с сохранением требований матрицы. Не возвращать старый FE mask в качестве второй авторитетной конфигурации. Не менять общие FE-компоненты, необходимые Lava. Полная сборка, GameTests и реальные клиентские/дисковые проверки по прежнему плану.

### Точка продолжения — PortModelDefinition

Предложено создать client/model/machine/port/PortModelDefinition.java как public record(Identifier model, Set<MachineSide> sides). Тип VisualPortType — внешний ключ Map<VisualPortType, PortModelDefinition>, не дублировать внутри record. Описание незапечённой модели и поддерживаемых логических сторон, не серверная доступность/режим/права, не запекание или размещение.

Текущая задача владельца:
- compact ctor: requireNonNull(model, "model cannot be null"); sides = Set.copyOf(Objects.requireNonNull(sides, "sides cannot be null")); null внутри множества отклоняется.
- Предложено запрещать пустое множество (IllegalArgumentException("Port model sides cannot be empty")); отсутствие типа выражается отсутствием записи в общей карте ports. Это новое предлагаемое ограничение, подтверждение реализации ещё не получено.
- Все шесть MachineSide допустимы, включая FRONT; конкретная машина определяет стороны. Не проверять существование ресурсов в конструкторе.
- Javadoc record и компактного конструктора уже передан; после реализации провести ревью.

Затем общий связанный шаг кодеков: существующие MachineSide и VisualPortType в опубликованных исходниках не имеют CODEC. Предложены строковые MachineSide.CODEC (front/back/left/right/top/bottom), VisualPortType.CODEC (energy/fluid/item/gas), PortModelDefinition.CODEC (обязательные model и sides). Точный API и правила case sensitivity, неизвестных значений, повторов в JSON-массиве sides, частичных результатов, encode/decode и порядок проверки ещё согласовать; не менять MachinePortDataCodec и числовой сетевой/ContainerData-контракт. Не использовать непроверенные ordinal/enum API для JSON. После тестов — PortModelKey, PortModelComponent, MachineBlockStateModel/Unbaked, визуальная миграция Lava, Coal GUI/ресурсы и cleanup. Политика несовместимых type/side до группировки портов пока не согласована.

Сохраняются прежние границы, все 789 ID матрицы, все открытые проверки. Владелец пишет production Java. Ассистент при объяснении даёт конкретное расположение класса, сигнатуры и семантику используемого API, алгоритм и небольшие примеры без выдачи готового production-класса, английские сообщения исключений и русский Javadoc для класса/конструктора/существенных публичных методов и полей с точным местом размещения. Не ограничиваться перечнем действий без пояснения используемых методов. Тесты готовит ассистент, владелец добавляет и запускает. Ассистент изменяет только docs/. Соблюдать форматирование линтера. Интегрировать docs-коммит перед дальнейшим push без force-push и потери работы.

Текущий checkpoint меняет только три рабочих Markdown-файла, не Java, ресурсы, постоянную архитектурную документацию и матрицу.

## Контрольная точка — 2026-12-10, описание модели порта и кодеки

**Текущая задача:** блок 6, общая динамическая визуализация. Семь из десяти согласованных верхнеуровневых классов реализованы и приняты. PortModelDefinition и два строковых enum-кодека завершены, тесты прошли по сообщению владельца. Точка продолжения — PortModelKey.

### Опубликованный код

HEAD до документационного коммита — [e5db4cd](https://github.com/Igor098/astral-space/commit/e5db4cd9d263e7a11b665b2601d63f5e370a54f3), «feat: кодеки», родитель 4953328. Сверены diff, дерево и три production-исходника; в коммите ровно шесть Java-файлов: PortModelDefinition, MachineSide, VisualPortType и три соответствующих тестовых класса. Все новые файлы присутствуют в опубликованном дереве; код соответствует представленному и принятому ревью. Javadoc класса, компактного конструктора и обоих полей codec PortModelDefinition, а также CODEC обоих enum присутствуют. PortModelKey в дереве пока отсутствует. Старые временно отключённые файлы этим коммитом не менялись.

### Реализованные контракты

- client.model.machine.port.PortModelDefinition — public record(@NonNull Identifier model, @NonNull Set<MachineSide> sides). Внешний ключ будущей карты — VisualPortType; внутри не дублируется. Описывает незапечённую модель и поддерживаемые логические стороны, не серверные права или доступность. Compact ctor: requireNonNull(model, "model cannot be null"); sides = Set.copyOf(Objects.requireNonNull(sides, "sides cannot be null")); null-элементы отклоняются. Пустое множество запрещено: IllegalArgumentException("Port model sides cannot be empty"). Отсутствие типа выражается отсутствием записи в общей карте ports. Все шесть сторон, включая FRONT, допустимы. Существование ресурса в конструкторе не проверяется.
- common.machine.MachineSide: FRONT("front"), BACK("back"), LEFT("left"), RIGHT("right"), TOP("top"), BOTTOM("bottom"). Private final String serializedName, enum-конструктор сохраняет строку. Public static final Codec<MachineSide> CODEC = Codec.STRING.comapFlatMap(MachineSide::decode, side -> side.serializedName). Private static @NonNull DataResult<MachineSide> decode(@NonNull String value) перебирает MachineSide.values(), сравнивает serializedName.equals(value), возвращает DataResult.success(side) либо DataResult.error(() -> "Unknown machine side: " + value).
- common.machine.visual.VisualPortType: ENERGY("energy"), FLUID("fluid"), ITEM("item"), GAS("gas"); аналогичный private serializedName, CODEC и decode, ошибка "Unknown visual port type: " + value. Строковые имена определены явно, не выводятся из name()/ordinal(). Регистр значим, пробелы не удаляются, нормализации нет. Порядок enum сохранён; MachinePortDataCodec и существующая сетевая сериализация не менялись.
- PortModelDefinition.SIDES_CODEC: private static final Codec<List<MachineSide>> = StrictCodecs.rejectPartial(MachineSide.CODEC.listOf()). Не допускает использования частично декодированного списка.
- PortModelDefinition.CODEC: public static final Codec<PortModelDefinition> = Codec.mapPair(Identifier.CODEC.fieldOf("model"), SIDES_CODEC.fieldOf("sides")).codec().comapFlatMap(PortModelDefinition::decode, PortModelDefinition::encode). Оба поля обязательны.
- Private static @NonNull DataResult<PortModelDefinition> decode(@NonNull Pair<Identifier, List<MachineSide>> data): getFirst/getSecond; new HashSet<>(sides); если uniqueSides.size() != sides.size(), DataResult.error(() -> "Port model sides must not contain duplicates"); затем try DataResult.success(new PortModelDefinition(model, uniqueSides)), catch IllegalArgumentException -> DataResult.error(exception::getMessage). Пустота проверяется только конструктором. Дубликаты отклоняются до потери информации при преобразовании списка в множество.
- Private static @NonNull Pair<Identifier, List<MachineSide>> encode(@NonNull PortModelDefinition definition): definition.sides().stream().sorted().toList(); Pair.of(definition.model(), sides). Стабильный порядок JSON-массива по порядку объявления MachineSide; числовой ordinal в JSON не записывается. Внутренний Set не обещает порядок обхода.
- Строгий внешний codec карты ports ещё предстоит при реализации Unbaked; использовать явные строковые VisualPortType.CODEC и PortModelDefinition.CODEC, не допускать частично декодированных конфигураций. Не дублировать валидацию определения.

### Тестирование

Передан архив astral-space-port-model-tests.zip. Сверено количество аннотаций @Test и имена методов в опубликованных исходниках e5db4cd:

| Тестовый класс | Методов | Результат по сообщению владельца |
|---|---:|---|
| VisualSlotIdTest | 11 | Прошли ранее |
| VisualVariantIdTest | 11 | Прошли ранее |
| VariantSlotDefinitionTest | 17 | Прошли ранее |
| VariantModelComponentTest | 11 | Прошли ранее |
| MachineSideCodecTest | 7 | Прошли |
| VisualPortTypeCodecTest | 7 | Прошли |
| PortModelDefinitionTest | 18 | Прошли |
| Всего | 82 | Успешные прогоны по этапам |

Новые тесты: common/machine/MachineSideCodecTest.java и common/machine/visual/VisualPortTypeCodecTest.java покрывают все enum-константы, кодирование и декодирование всех имён, round-trip, неизвестное имя и сообщение, регистр/whitespace, неподходящие JSON-типы. client/model/machine/port/PortModelDefinitionTest.java покрывает создание, каждую сторону отдельно и все вместе, неизменяемый снимок, null аргументы и элемент, пустое множество, декодирование, FRONT, произвольный входной порядок, стабильное кодирование, round-trip, обязательные поля, пустоту/дубликаты/частичный список, некорректный тип sides и Identifier модели. JUnit 5 и JsonOps.INSTANCE; дополнительных зависимостей нет.

Владелец сообщил 2026-12-10: «тесты прошли, чекпойнт». Зафиксирован успешный прогон 32 новых тестовых методов по сообщению владельца. 82 — суммарное число методов семи классов, а не общий результат одного запуска проекта. Точная команда, общий лог и конфигурация запуска не предоставлены. Ассистент тесты не запускал. Предыдущий перечень шести временно отключённых legacy-файлов из 52c5f51 сохраняется; mapper-тест не считать пройденным. Полная регрессия, реальное непустое запекание и клиентские проверки не подтверждены.

### Актуальный статус и точка продолжения

| Класс | Статус |
|---|---|
| VisualSlotId | Готов |
| VisualVariantId | Готов |
| MachineModelProperties | Готов |
| MachineModelDataReader | Готов |
| VariantSlotDefinition | Готов |
| VariantModelComponent | Готов, интеграционные проверки открыты |
| PortModelDefinition | Готов |
| PortModelKey | Следующий шаг |
| PortModelComponent | Предстоит |
| MachineBlockStateModel / Unbaked | Предстоит |

Следующая задача — client/model/machine/port/PortModelKey.java. В существующей Lava-модели ключ является private record(VisualPortType type, MachineSide side, float offsetU, float offsetV, float scale). Использовать это как исходную структуру для общей системы; перед реализацией сверить PortLayout, PortPlacement, PortLayoutPreset и существующие проверки, уточнить инварианты ключа и способ преобразования из placement. Не включать VisualPortId, режим передачи, runtime-доступность или мировую позицию в ключ запечённой части; геометрическая идентичность должна зависеть от типа, логической стороны и размещения в пределах конкретной модели. Точные Java-сигнатуры, валидация float и Javadoc согласовываются при реализации, не считаются утверждёнными данным checkpoint. PortLayout не менять без необходимости.

Затем PortModelComponent: предварительное запекание комбинаций объявленных типов, сторон и трёх поддерживаемых пресетов; единое разрешение выбранных частей и ключей через PortLayout, стабильный порядок, пустые определения допустимы. Политику неподдерживаемых type/side до группировки ещё согласовать, чтобы неподдерживаемые порты не меняли размещение поддерживаемых. Проверить FRONT-преобразование по исходной ориентации модели и сохранение матричных преобразований Lava. Общий MachineBlockStateModel/Unbaked, визуальная миграция Lava, Coal GUI/ресурсы и cleanup — последующие шаги. Не начинать серверную миграцию Lava.

Сохранить все 789 ID матрицы и прежние открытые интеграционные проверки. Владелец пишет production Java, ассистент объясняет конкретные API и их семантику, алгоритмы с небольшими фрагментами, предоставляет английские сообщения исключений и русский Javadoc с точным местом размещения (включая compact ctor), ревью и тесты. В репозитории ассистент меняет только docs/. Соблюдать линтер, не вводить новые абстракции без необходимости. Интегрировать удалённый docs-коммит перед дальнейшим push без force-push и потери работы.

Текущий checkpoint изменяет только три рабочих Markdown-файла, не Java, ресурсы, постоянную архитектурную документацию и матрицу.

## Контрольная точка — 2026-12-10, ключ порта и подготовка запекания

**Текущая задача:** блок 6, общая динамическая визуализация. PortModelKey представлен владельцем и принят по статическому ревью. Восемь из десяти верхнеуровневых классов реализованы по представленным исходникам, семь опубликованы. PortModelComponent находится на этапе подготовки запечённой геометрии; предложенный код ещё не представлен владельцем.

### Состояние репозитория и тестирования

Перед текущим docs-коммитом HEAD ветки feature/coal-generator-migration — [bad407d](https://github.com/Igor098/astral-space/commit/bad407deda120a5caa9cb1ca5caa342247c961f0), tree 215aac5d5e434a230e120686836cd521eb1710e2. Последний production-коммит остаётся e5db4cd. Проверено дерево: PortModelKey.java, PortModelComponent.java и их тестовые классы отсутствуют. Поэтому PortModelKey фиксируется как локальная реализация по присланному в чат исходнику, а не опубликованный код. Не считать PortModelComponent реализованным или компилируемым. Новых запусков после предыдущих 82 тестовых методов не подтверждено; тесты PortModelKey отложены до связанного блока с PortModelComponent. Не утверждать прохождение тестов ключа либо компонента.

### PortModelKey — принятая локальная реализация

Путь: src/main/java/ru/greatdragonx/astralspace/client/model/machine/port/PortModelKey.java.
Public record(@NonNull VisualPortType type, @NonNull MachineSide side, @NonNull PortLayoutPreset preset). Вместо трёх отдельных float из Lava используется существующий неизменяемый PortLayoutPreset, чтобы переиспользовать валидацию и value equality. Compact ctor проверяет компоненты Objects.requireNonNull с сообщениями "type cannot be null", "side cannot be null", "preset cannot be null". Не проверяет поддержку типа/стороны конкретной моделью или принадлежность пресета supportedPresets(); эти обязанности у компонента. Дополнительный codec не нужен.

Public static @NonNull PortModelKey fromPlacement(@NonNull PortPlacement placement): requireNonNull(placement, "placement cannot be null"); VisualPort port = placement.port(); PortLayoutPreset preset = new PortLayoutPreset(placement.offsetU(), placement.offsetV(), placement.scale()); return new PortModelKey(port.type(), port.side(), preset). Javadoc record, compact ctor и метода представлены и приняты. Изменений не требуется. VisualPortId, режим, мировая позиция и ориентация не входят в ключ. Ключ имеет смысл в пределах конкретной запечённой модели: ориентация и ресурсный идентификатор уже учтены при запекании. Ключи, созданные из равных по значению пресетов, равны. PortLayout копирует float из пресетов непосредственно, без арифметики.

Повторно сверены существующие PortPlacement, PortLayoutPreset, PortLayout и VisualPort. PortPlacement содержит VisualPort port, float offsetU/offsetV/scale; PortLayoutPreset содержит те же float без порта. Оба валидируют конечность смещений и конечный положительный scale. PortLayout не меняется: supportedPresets() возвращает CENTER (0.0f,0.0f,1.0f), UPPER (0.0f,0.1375f,0.6f), LOWER (0.0f,-0.1375f,0.6f); arrange(@NonNull List<VisualPort>) требует одну сторону, уникальные ID внутри списка, null отклоняются, 0/1/2 порта поддерживаются, >2 — UnsupportedOperationException. При двух портах сортировка по естественному порядку VisualPortType, затем по id().value(), верхнее/нижнее размещение соответственно. VisualPortType порядок ENERGY, FLUID, ITEM, GAS. MachineSide порядок FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM.

### PortModelComponent — предложенная структура и этап bake

Путь: src/main/java/ru/greatdragonx/astralspace/client/model/machine/port/PortModelComponent.java. Public final class. Следующая реализация поручена владельцу; предложения ниже ещё не проверены в коде.

Поля:
- private static final PortLayout PORT_LAYOUT = new PortLayout(); общий stateless алгоритм.
- private final Map<PortModelKey, BlockModelPart> portModels; заранее запечённые части.
- private final Map<VisualPortType, Set<MachineSide>> supportedSides; производный снимок из тех же PortModelDefinition, а не самостоятельная конфигурация. Нужен для проверки поддержки до расчёта размещения.
- Приватный конструктор (@NonNull Map<PortModelKey, BlockModelPart> portModels, @NonNull Map<VisualPortType, Set<MachineSide>> supportedSides) сохраняет Map.copyOf обеих карт; при явных requireNonNull сообщения "portModels cannot be null", "supportedSides cannot be null". Вложенные множества уже неизменяемые из definition.sides(); повторное копирование не требуется при контролируемой фабрике.

Private static @NonNull ModelState createPortModelState(@NonNull ModelState modelState, @NonNull PortModelKey key):
1. new org.joml.Matrix4f() (identity).
2. switch (key.side()): BACK без поворота; FRONT rotateY((float) Math.toRadians(180)); LEFT rotateY(+90°); RIGHT rotateY(-90°); TOP rotateX(-90°); BOTTOM rotateX(+90°). Все шесть сторон, без ограничения FRONT. Пять прежних преобразований сверены с Lava; FRONT — новое предлагаемое преобразование, требуется проверка реальной геометрии.
3. PortLayoutPreset preset = key.preset(); matrix.translate(preset.offsetU(), preset.offsetV(), 1.0f); matrix.scale(preset.scale(), preset.scale(), 1.0f). Сохранять порядок вызовов rotate -> translate -> scale из Lava; не путать порядок умножения матриц с порядком применения к вершине. Не менять глубину и исходную модель порта. Проверен energy_port/model.json (NeoForge OBJ, origin corner), существующая геометрическая схема сохраняется.
4. Transformation transformation = new com.mojang.math.Transformation(matrix); return new net.neoforged.neoforge.client.model.ComposedModelState(modelState, transformation). Общий modelState задаёт мировую ориентацию механизма, локальная трансформация — размещение порта. Точные imports ModelState/ModelBaker: net.minecraft.client.resources.model; BlockModelPart/SimpleModelWrapper: net.minecraft.client.renderer.block.model. API сверены по существующему LavaGeneratorBlockStateModel.

Public static @NonNull PortModelComponent bake(@NonNull ModelBaker baker, @NonNull ModelState modelState, @NonNull Map<VisualPortType, PortModelDefinition> definitions):
1. requireNonNull с "baker cannot be null", "modelState cannot be null", "definitions cannot be null"; Map.copyOf definitions до начала запекания (null entries отклоняются). Пустые definitions допустимы.
2. Создать локальные HashMap<PortModelKey, BlockModelPart> portModels и EnumMap<VisualPortType, Set<MachineSide>>(VisualPortType.class) supportedSides; получить один раз List<PortLayoutPreset> presets = PORT_LAYOUT.supportedPresets().
3. for (VisualPortType type : VisualPortType.values()): definition = snapshot.get(type), отсутствующее определение пропустить; supportedSides.put(type, definition.sides()).
4. for (MachineSide side : MachineSide.values()): пропустить сторону, если !definition.sides().contains(side); FRONT не исключать автоматически.
5. for (PortLayoutPreset preset : presets): new PortModelKey(type, side, preset); ModelState portModelState = createPortModelState(modelState,key); BlockModelPart part = SimpleModelWrapper.bake(baker,definition.model(),portModelState); portModels.put(key,part).
6. return new PortModelComponent(portModels,supportedSides). Все снимки сохраняются приватным конструктором. Например, Coal ENERGY+ITEM на пяти сторонах x три пресета = 30 запечённых ключей на одну ориентацию. Повторного bake в runtime нет. Все model dependencies должны быть заранее зарегистрированы в общем Unbaked.resolveDependencies().

Владельцу передан русский Javadoc для класса, portModels, supportedSides, bake() и createPortModelState(); приватному конструктору отдельный Javadoc не требуется. Для восстановления рабочего контекста: класс отвечает за заранее запечённые части поддерживаемых типов/сторон/пресетов и выбор через PortLayout, не управляет ресурсами и не зависит от конкретных машин. Javadoc bake описывает комбинации, общий ModelState и локальное преобразование, пустую конфигурацию, @param всех аргументов, @return и @throws NPE для null аргументов/элементов карты. Javadoc createPortModelState описывает композицию общей ориентации с локальным поворотом/смещением/масштабом, два @param и @return.

### Следующий шаг и нерешённые вопросы

1. Получить/проверить реализацию владельцем полей, приватного конструктора, createPortModelState и bake. Если локальный код уже написан, провести ревью, не заставлять повторять работу. Если новый чат начат до реализации — продолжить с этого этапа, не перепроектировать PortModelKey. Не записывать production Java в GitHub от имени ассистента.
2. Затем согласовать resolve для PortModelComponent: политика неподдерживаемого типа/стороны ещё не утверждена; обработка до группировки/PortLayout обязательна, чтобы неподдерживаемые порты не искажали размер/смещение поддерживаемых. Не скрывать ошибки в валидных поддерживаемых портах: предусмотреть null, дубликаты, >2 и отсутствие запечённого ключа согласно согласованному контракту. Не придумывать окончательный формат результата до обсуждения. Предпочтительно единое разрешение фактических частей и ключей для collectParts/createGeometryKey, детерминированный обход MachineSide, переиспользование PortLayout; не повторять алгоритм сортировки.
3. Подготовить тесты PortModelKey и PortModelComponent одним блоком, не менять production ради тестов. Реальные непустые bake, fallback/размещение и все повороты проверить в клиенте; не выдавать заглушки за интеграционные тесты.
4. Общий MachineBlockStateModel/Unbaked (loader astralspace:machine_dynamic), обязательный body, optional variant_slots/ports, строгие codec карт, зависимости, общее запекание, ключ геометрии по реально выбранным частям и идентичности модели/BlockState. Затем сначала Lava visual migration, затем Coal и GUI, cleanup, итоговые проверки. Не начинать серверную миграцию Lava.

Сохранить прежние ограничения и все 789 ID матрицы. Перечень шести временно отключённых legacy-файлов установлен в checkpoint компонента сменных областей; mapper-тест не считать пройденным. Полная регрессия, реальный клиент (включая int ContainerData 32768/40000/Integer.MAX_VALUE/-1), физические unload/reload/restart, NBT/lifecycle/capabilities и все интеграционные проверки остаются открытыми. Не утверждать clean build или GameTests без результатов. Владелец пишет production Java, ассистент проверяет исходники через GitHub, даёт конкретное расположение, сигнатуры API, семантику, алгоритм и небольшие примеры, английские exception messages и русский Javadoc с точным местом размещения (включая compact ctor), готовит тесты. Не выдавать готовые production-классы без запроса; не ограничиваться общими описаниями. Соблюдать форматирование линтера. В репозитории ассистент меняет только docs/. Интегрировать удалённый docs-коммит перед дальнейшим push без force-push и потери локальной работы.

Текущий checkpoint меняет только три рабочих Markdown-файла, не Java, ресурсы, постоянную архитектурную документацию и матрицу.

## Контрольная точка — 2026-12-12, портовый компонент завершён

**Текущая задача:** блок 6, общая динамическая визуализация. Девять из десяти согласованных верхнеуровневых классов реализованы и приняты по статическому ревью. PortModelKey и PortModelComponent завершены, владелец подтвердил успешный запуск их тестов. Следующий класс — MachineBlockStateModel с вложенным Unbaked. Не возвращаться к реализации bake/resolve портового компонента без выявленной причины.

### Опубликованный и локальный код

HEAD до документационного коммита — [fdd0b6a](https://github.com/Igor098/astral-space/commit/fdd0b6aebbefb30ebeb1b862185b7112eeaa3ffd), tree 6f47d258482c0008fd30e313638d24e702759b2b, предыдущий docs-checkpoint. Последний production-коммит остаётся e5db4cd. Проверено дерево: PortModelKey.java, PortModelComponent.java, PortModelKeyTest.java, PortModelComponentTest.java и MachineBlockStateModel.java отсутствуют. Реализация ключа и компонента принята по исходникам, представленным владельцем в чате (полный PortModelComponent, 302 строки, 2026-12-12); компиляция и тесты подтверждены владельцем, но не привязаны к опубликованному SHA. Точные исходники локального рабочего дерева и полный лог запуска не доступны. Интегрировать новый docs-коммит перед публикацией Java, без force-push и потери работы.

### Реализованный контракт PortModelComponent

Путь: src/main/java/ru/greatdragonx/astralspace/client/model/machine/port/PortModelComponent.java. Public final class.

- private static final PortLayout PORT_LAYOUT = new PortLayout(); stateless, общий алгоритм.
- private final Map<PortModelKey, BlockModelPart> portModels; private final Map<VisualPortType, Set<MachineSide>> supportedSides. Приватный конструктор принимает обе карты, сохраняет Map.copyOf(Objects.requireNonNull(...)) с сообщениями "portModels cannot be null" и "supportedSides cannot be null". Это исправление замечания по первоначальному конструктору, где был только requireNonNull. Вложенные множества уже неизменяемы из definition.sides(); дополнительное копирование не нужно. Карта supportedSides производная из определений, не второй источник конфигурации.
- public static @NonNull PortModelComponent bake(@NonNull ModelBaker baker, @NonNull ModelState modelState, @NonNull Map<VisualPortType, PortModelDefinition> definitions). Проверки null с "baker cannot be null", "modelState cannot be null", "definitions cannot be null"; Map.copyOf(definitions). Локальные HashMap запечённых частей и EnumMap поддерживаемых сторон. Получает PORT_LAYOUT.supportedPresets() один раз. Обходит VisualPortType.values(), пропускает необъявленные типы, сохраняет definition.sides(); обходит MachineSide.values(), пропускает неподдерживаемые стороны; обходит все пресеты, создаёт PortModelKey, вызывает createPortModelState(modelState,key), SimpleModelWrapper.bake(baker,definition.model(),portModelState), сохраняет часть по ключу. Возвращает новый компонент. Пустая карта допустима и не вызывает запекание.
- private static @NonNull ModelState createPortModelState(@NonNull ModelState modelState, @NonNull PortModelKey key). Фактически реализованы все шесть веток switch: BACK identity, FRONT rotateY(180°), LEFT rotateY(90°), RIGHT rotateY(-90°), TOP rotateX(-90°), BOTTOM rotateX(90°); углы через (float)Math.toRadians. Затем preset=key.preset(); matrix.translate(preset.offsetU(),preset.offsetV(),1.0f); matrix.scale(preset.scale(),preset.scale(),1.0f); Transformation transformation=new Transformation(matrix); return new ComposedModelState(modelState,transformation). Последовательность перенесена из Lava, FRONT добавлен впервые. Статическое ревью принято, реальное запекание/повороты ещё не проверены.
- Public nested record ResolvedPorts(@NonNull List<BlockModelPart> parts, @NonNull Set<PortModelKey> selectedKeys). Компактный конструктор создаёт List.copyOf(Objects.requireNonNull(parts,"parts cannot be null")) и Set.copyOf(Objects.requireNonNull(selectedKeys,"selectedKeys cannot be null")); если размеры не совпадают, IllegalArgumentException("Resolved parts count must match selected port keys count"). Пустые коллекции допустимы, null элементы отклоняются. Порядок частей стабилен; Set ключей сравнивается по содержимому. Количество частей должно совпадать с количеством уникальных ключей.
- private boolean isSupported(@NonNull VisualPort port): Set<MachineSide> sides=this.supportedSides.get(port.type()); return sides != null && sides.contains(port.side()). Вход проверяет вызывающий метод.
- public @NonNull ResolvedPorts resolve(@NonNull List<VisualPort> visualPorts): requireNonNull(visualPorts,"visualPorts cannot be null"); EnumMap<MachineSide,List<VisualPort>> portsBySide. Для каждого port сначала requireNonNull(port,"Visual port cannot be null"), затем if (!this.isSupported(port)) continue; portsBySide.computeIfAbsent(port.side(),side -> new ArrayList<>()).add(port). Неподдерживаемые типы и стороны игнорируются до группировки и расчёта размещения. Не меняет входной список, не читает мир.
- resolve далее создаёт ArrayList<BlockModelPart> parts и HashSet<PortModelKey> selectedKeys, обходит MachineSide.values() (FRONT,BACK,LEFT,RIGHT,TOP,BOTTOM). Для каждой стороны portsBySide.getOrDefault(side,List.of()), PORT_LAYOUT.arrange(sidePorts). Для каждого placement: PortModelKey.fromPlacement(placement), this.portModels.get(key); если part==null, IllegalStateException("Missing baked port model for key: " + key). Иначе parts.add(part), selectedKeys.add(key). Возвращает new ResolvedPorts(parts,selectedKeys). Порядок внутри стороны определяет PortLayout; не дублировать сортировку и проверки. Повторного bake нет.
- Принята политика неподдерживаемых портов: неизвестный тип и неподдерживаемая сторона игнорируются, даже если исходный список из-за них содержал >2 портов или повторяющиеся ID. Null аргумент/элемент всегда ошибка, в том числе у пустого компонента. Повторяющиеся ID поддерживаемых портов на одной стороне и >2 поддерживаемых портов обрабатываются существующим PortLayout (IAE/UOE). Не вводить глобальную уникальность ID между сторонами в этом компоненте. Отсутствие ожидаемого запечённого ключа — нарушение внутреннего состояния, не скрывать continue. Политика закрыта на уровне реализованного контракта, интеграционные проверки остаются.
- Javadoc класса, portModels, supportedSides, ResolvedPorts, его compact ctor, resolve, bake, createPortModelState присутствует в представленном исходнике и принят. PortModelKey контракт из предыдущего checkpoint сохраняется без изменений.

### Тестирование

Передан архив astral-space-port-component-tests.zip, проверена целостность ZIP и количество @Test в переданных исходниках (не опубликованные файлы). Оба класса в src/test/java/ru/greatdragonx/astralspace/client/model/machine/port/.

| Тестовый класс | Методов | Результат по сообщению владельца |
|---|---:|---|
| VisualSlotIdTest | 11 | Прошли ранее |
| VisualVariantIdTest | 11 | Прошли ранее |
| VariantSlotDefinitionTest | 17 | Прошли ранее |
| VariantModelComponentTest | 11 | Прошли ранее |
| MachineSideCodecTest | 7 | Прошли ранее |
| VisualPortTypeCodecTest | 7 | Прошли ранее |
| PortModelDefinitionTest | 18 | Прошли ранее |
| PortModelKeyTest | 11 | Прошли |
| PortModelComponentTest | 15 | Прошли |
| Всего | 108 | Успешные прогоны по этапам |

PortModelKeyTest: сохранение компонентов и параметров placement, null аргументы, независимость от VisualPortId, value equality и HashMap lookup, различие типа/стороны/каждого геометрического параметра, 72 уникальные комбинации 4 типов x 6 сторон x 3 пресета, совпадение ключей с фактическим PortLayout для одиночных/двойных портов и независимость от входного порядка, два порта одного типа.
PortModelComponentTest: пустой и непустой ResolvedPorts, сохранение части и ключа, immutable snapshots, несовпадение размеров, null аргументы/элементы, null bake/entries до запекания, пустой компонент без запекания, игнорирование всех типов/сторон пустым компонентом, фильтрация неподдерживаемых портов до layout validation в пустой конфигурации, неизменность входного списка, null visualPorts и null port даже в пустом компоненте, независимость от исходной изменяемой карты definitions. Используются fail-fast stand-ins для BlockModelPart/ModelBaker, не реальная геометрия; без новых зависимостей/Reflection/production test seams.

Владелец 2026-12-12 сообщил «Все прошло. Сделай чекпойнт и обнови промпт». Зафиксирован успешный прогон 26 новых методов по его сообщению. 108 — количество методов девяти классов, а не общее число тестов одного запуска или проекта. Самостоятельно тесты ассистент не запускал; точная команда, общий лог и список временных исключений последнего запуска не представлены. Полную регрессию не считать выполненной.

Открыты: реальное непустое запекание и выбор частей обоих компонентов; смешанные поддерживаемые/неподдерживаемые порты при непустых definitions; реальные дубликаты/>2 поддерживаемых портов на стороне в контексте компонента (PortLayout уже имеет собственные проверки); FRONT и все мировые ориентации; соответствие ключа геометрии реально собранным частям, reload и клиентская интеграция. Не выдавать тесты пустого компонента за покрытие этих путей.

### Точка продолжения — MachineBlockStateModel / Unbaked

Последний из десяти основных классов: src/main/java/ru/greatdragonx/astralspace/client/model/machine/MachineBlockStateModel.java. Реализация ещё не начата. Сначала сверить действующий LavaGeneratorBlockStateModel, регистрацию loader (найти фактический файл), blockstates/lava_generator.json, модели ресурсов и актуальные NeoForge/Minecraft API по существующему коду. Учитывать локально реализованные PortModelKey/PortModelComponent, а не требовать их повторной реализации из-за отсутствия в remote.

Согласованное направление (не утверждённые точные сигнатуры новой реализации):
- Общая DynamicBlockStateModel, обязательный запечённый body, VariantModelComponent и PortModelComponent. Пустые карты определений дают пустые компоненты, отсутствие front/портов допустимо. Никаких конкретных Coal/Lava enum, runtime/resource policies, обязательной анимации, общего ModelComponent без необходимости.
- collectParts(BlockAndTintGetter,BlockPos,BlockState,RandomSource,List<BlockModelPart>) — корпус, фактически разрешённые сменные части, фактически разрешённые порты. Использовать MachineModelDataReader, VariantModelComponent.resolve(map).parts(), PortModelComponent.resolve(list).parts(). particleIcon — из корпуса. Сверить точные override сигнатуры с Lava.
- createGeometryKey — тот же алгоритм разрешения, selectedVariants() и selectedKeys(), идентичность конкретной запечённой модели и BlockState. Не включать исходные неизвестные ID/варианты, VisualPortId, количество ресурса или режим, не влияющие на геометрию. Детерминированный порядок частей, равенство наборов ключей. Уточнить структуру общего результата, identity semantics, key и возможные оптимизации отдельно; не придумывать окончательный контракт заранее.
- Вложенный Unbaked implements CustomUnbakedBlockStateModel, общий loader ID astralspace:machine_dynamic. Обязательные body и rotation_y (точную обязательность/default rotation_y сверить и согласовать), optional variant_slots и ports (пустые карты по умолчанию). Использовать существующие Identifier.CODEC, Quadrant.CODEC из Lava, VisualSlotId.CODEC, VariantSlotDefinition.CODEC, VisualPortType.CODEC и PortModelDefinition.CODEC. StrictCodecs.rejectPartial для карт, не принимать частичные конфигурации. Не вводить второй набор строковых enum codec. JSON структура: body, rotation_y, variant_slots:{slotId:{default,variants}}, ports:{type:{model,sides}}.
- resolveDependencies(ResolvableModel.Resolver) регистрирует body, все model Identifier из вариантов и все модели портов; использовать фактический API resolver.markDependency из Lava. bake(ModelBaker) формирует общее состояние ориентации из Quadrant/BlockModelRotation, SimpleModelWrapper.bake для body, VariantModelComponent.bake и PortModelComponent.bake для карт определений. Не запекать в runtime. Не менять существующую архитектуру ресурсных портов.
- Сначала завершить общий класс по функциональным блокам и тесты; затем миграция визуальной проекции, loader/JSON/ресурсов Lava без серверной миграции, затем Coal и GUI. Не удалять старые классы/ресурсы до переноса потребителей. Реальный клиент после устранения блокирующих зависимостей.

Сохранить прежние ограничения и все 789 ID матрицы. Известные шесть временно отключённых legacy-файлов из 52c5f51 остаются на контроле; mapper-тест не считать пройденным. Проверить полный int ContainerData (32768,40000,Integer.MAX_VALUE,-1), lifecycle, NBT, capabilities, сеть, физические unload/reload/restart, клиентскую модель/GUI, clean build и полный GameTests. Предыдущие 181 GameTest относятся к завершённому Item-этапу, не текущей миграции. Не менять баланс, общие FE-алгоритмы или серверную архитектуру Lava. Владелец пишет production Java. Ассистент объясняет конкретные API/алгоритмы, английские exception messages, русский Javadoc с точным местом размещения (включая compact ctor), ревью и тесты; не выдавать готовые production-классы без запроса и не ограничиваться общими описаниями. Соблюдать линтер. В репозитории ассистент меняет только docs/. 

Текущий checkpoint меняет только три рабочих Markdown-файла, не Java, ресурсы, постоянную архитектурную документацию и матрицу.

## Контрольная точка — 2026-12-14, общая динамическая модель и строгий MapCodec

**Текущая задача:** блок 6. Все десять основных классов общей динамической визуализации реализованы, приняты по ревью и опубликованы. Общая инфраструктура завершена на уровне реализации и подтверждённых unit-тестов. Следующий этап — регистрация общего загрузчика и интеграция визуализации Lava Generator, затем Coal и GUI. Не перепроектировать реализованные компоненты и не начинать серверную миграцию Lava.

### Репозиторий и статус публикации

HEAD перед docs-коммитом: [1f7f717](https://github.com/Igor098/astral-space/commit/1f7f7179a62b45ffa5a4adfc5d00f261ee16253e), tree d3b4e5822f33a3e431e97c85331ee2eabaf41197, сообщение «feat: общая динамическая отрисовка модели». Проверены дерево, список файлов коммита, исходник MachineBlockStateModel, наличие трёх новых production-классов и имена тестовых методов. В коммите ровно шесть Java-файлов: MachineBlockStateModel.java, port/PortModelComponent.java, port/PortModelKey.java и соответствующие три тестовых класса. Все десять основных классов теперь опубликованы. В текущем remote StrictCodecs НЕ содержит rejectPartialMapCodec, Unbaked.CODEC ещё не обёрнут в него, StrictMapCodecTest.java отсутствует. Последующие исправления представлены владельцем в чате, приняты по ревью и протестированы локально; SHA исправления пока не подтверждён. Не считать текущий remote идентичным успешному локальному запуску. Интегрировать docs-коммит и сохранить локальные исправления перед дальнейшим push, без force-push.

### Реализованный MachineBlockStateModel

Путь: src/main/java/ru/greatdragonx/astralspace/client/model/machine/MachineBlockStateModel.java.
Public final class implements net.neoforged.neoforge.client.model.DynamicBlockStateModel. Не record и без переопределения equals/hashCode: идентичность конкретной запечённой модели участвует в ключе геометрии. Три обязательных private final поля: BlockModelPart body, VariantModelComponent variantComponent, PortModelComponent portComponent. Приватный конструктор проверяет null с "body cannot be null", "variantComponent cannot be null", "portComponent cannot be null". Пустые компоненты вместо null.

Private record ResolvedGeometry(VariantModelComponent.ResolvedVariants variants, PortModelComponent.ResolvedPorts ports), оба @NonNull; private record GeometryKey(MachineBlockStateModel model, BlockState state, Map<VisualSlotId,VisualVariantId> selectedVariants, Set<PortModelKey> selectedPortKeys), все @NonNull. Приватные record создаются контролируемыми методами, отдельных compact ctor нет; коллекции уже неизменяемые. Не сохранять разрешённую геометрию в поле: экземпляр модели обслуживает множество блоков.

Private @NonNull ResolvedGeometry resolveGeometry(@NonNull BlockAndTintGetter level,@NonNull BlockPos pos): MachineModelDataReader.readVisualVariants(level,pos), this.variantComponent.resolve(visualVariants), MachineModelDataReader.readVisualPorts(level,pos), this.portComponent.resolve(visualPorts), new ResolvedGeometry(variants,resolvedPorts). Не повторяет логику fallback или размещения.
Public void collectParts(@NonNull BlockAndTintGetter level,@NonNull BlockPos pos,@NonNull BlockState state,@NonNull RandomSource random,@NonNull List<BlockModelPart> parts): requireNonNull(parts,"parts cannot be null"), resolveGeometry, parts.add(this.body), parts.addAll(geometry.variants().parts()), parts.addAll(geometry.ports().parts()). Не очищает список; сначала разрешение, потом добавление. State/random не влияют на выбор частей; ориентация запечена, случайного выбора нет.
Public @NonNull TextureAtlasSprite particleIcon(): this.body.particleIcon().
Public @NonNull Object createGeometryKey(@NonNull BlockAndTintGetter level,@NonNull BlockPos pos,@NonNull BlockState state,@NonNull RandomSource random): requireNonNull(state,"state cannot be null"), resolveGeometry, new GeometryKey(this,state,geometry.variants().selectedVariants(),geometry.ports().selectedKeys()). В ключе только фактически выбранные варианты и ключи портов, модель и BlockState; не исходные неизвестные ID, VisualPortId, позиции, количества ресурсов или режимы. Равные ключи при одинаковой фактической геометрии в пределах модели/BlockState, независимость от порядка исходных портов. Реальную эквивалентность ключей и геометрии предстоит подтвердить интеграционно.
Русский Javadoc класса, body, двух внутренних record, resolveGeometry и override-методов принят. Фактический опубликованный runtime соответствует представленному и принятому исходнику.

### Реализованный Unbaked

Public nested record Unbaked(@NonNull Identifier body,@NonNull Quadrant rotationY,@NonNull Map<VisualSlotId,VariantSlotDefinition> variantSlots,@NonNull Map<VisualPortType,PortModelDefinition> ports) implements net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel. Quadrant из com.mojang.math. Compact ctor: requireNonNull body/rotationY, Map.copyOf(requireNonNull(variantSlots/ports)); сообщения "body cannot be null", "rotationY cannot be null", "variantSlots cannot be null", "ports cannot be null". Не проверяет существование ресурсов; пустые карты допустимы.
Public static final Identifier ID=Identifier.fromNamespaceAndPath(AstralSpace.MOD_ID,"machine_dynamic").
Private static final Codec<Map<VisualSlotId,VariantSlotDefinition>> VARIANT_SLOTS_CODEC=StrictCodecs.rejectPartial(Codec.unboundedMap(VisualSlotId.CODEC,VariantSlotDefinition.CODEC)); аналогичный PORTS_CODEC с VisualPortType.CODEC и PortModelDefinition.CODEC. Эти два кодека оставлены без изменений при исправлении.
Public static final MapCodec<Unbaked> CODEC: RecordCodecBuilder.mapCodec(instance -> instance.group(Identifier.CODEC.fieldOf("body").forGetter(Unbaked::body), Quadrant.CODEC.fieldOf("rotation_y").forGetter(Unbaked::rotationY), VARIANT_SLOTS_CODEC.optionalFieldOf("variant_slots",Map.of()).forGetter(Unbaked::variantSlots), PORTS_CODEC.optionalFieldOf("ports",Map.of()).forGetter(Unbaked::ports)).apply(instance,Unbaked::new)). В окончательном локальном варианте весь MapCodec обёрнут в StrictCodecs.rejectPartialMapCodec(...). Обязательность body и rotation_y (0/90/180/270) утверждена. variant_slots и ports необязательны, отсутствие = пустая карта; некорректное присутствующее поле = ошибка БЕЗ частичного Unbaked. Не использовать lenient или orElse для сокрытия ошибки.
Public @NonNull MapCodec<? extends CustomUnbakedBlockStateModel> codec(): return CODEC.
Public void resolveDependencies(ResolvableModel.@NonNull Resolver resolver): markDependency(this.body), затем для каждой VariantSlotDefinition из variantSlots.values() каждый Identifier из definition.variants().values(), затем для каждой PortModelDefinition из ports.values() markDependency(definition.model()). Не запекает, не перебирает стороны/пресеты.
Public @NonNull MachineBlockStateModel bake(@NonNull ModelBaker baker): requireNonNull(baker,"baker cannot be null"); ModelState modelState=BlockModelRotation.get(this.rotationY.rotationY); BlockModelPart body=SimpleModelWrapper.bake(baker,this.body,modelState); VariantModelComponent variants=VariantModelComponent.bake(baker,modelState,this.variantSlots); PortModelComponent ports=PortModelComponent.bake(baker,modelState,this.ports); return new MachineBlockStateModel(body,variants,ports). Один общий ModelState; локальная трансформация портов в компоненте. Javadoc record/compact ctor/ID/кодеков/методов принят; Javadoc итогового CODEC локально уточнён после обнаружения ошибки.
JSON контракт: type:"astralspace:machine_dynamic", body, rotation_y, optional variant_slots:{slotId:{default,variants}}, optional ports:{type:{model,sides}}. Кодек конкретного Unbaked не обрабатывает type сам — диспетчеризация loader. Регистрация общего ID и переход ресурсов пока не выполнены.

### Исправление частичного декодирования

14 декабря первый запуск MachineBlockStateModelTest: 28 tests completed, 7 failed (BUILD FAILED in 43s). Лог владельца подтверждает семь методов: shouldRejectInvalidSlotKeyWithoutPartialConfiguration, shouldRejectPartiallyDecodedNestedPortSides, shouldRejectPartiallyDecodedNestedVariants, shouldRejectInvalidPortDefinitionWithoutPartialConfiguration, shouldRejectUnknownPortTypeWithoutPartialConfiguration, shouldRejectMalformedOptionalMapsInsteadOfUsingDefaults, shouldRejectInvalidSlotDefinitionWithoutPartialConfiguration. Все падали в assertRejected, строка 470: resultOrPartial(...).isEmpty() ложно. Ошибка присутствовала, полного success не было, но был частичный Unbaked. Это ошибка production-контракта, а не повод ослабить тесты.
Сверены StrictCodecs из repo и публичный исходник DFU OptionalFieldCodec.decode: return parsed.map(Optional::of).setPartial(parsed.resultOrPartial()); при ошибке элемента без partial получается partial Optional.empty(), далее optionalFieldOf с default превращает его в пустую карту, RecordCodecBuilder может собрать частичный Unbaked. Внутренние строгие обёртки недостаточны на этой границе композиции.
В common/serialization/StrictCodecs.java локально добавлен public static <A> @NonNull MapCodec<A> rejectPartialMapCodec(@NonNull MapCodec<A> codec). Отдельное имя намеренно, иначе перегрузка rejectPartial(null) существующего теста станет неоднозначной. Старый rejectPartial(Codec<A>) не изменён. requireNonNull(codec,"codec cannot be null"); return codec.mapResult(new MapCodec.ResultFunction<>() {...}). Override public <T> DataResult<A> apply(DynamicOps<T> ops,MapLike<T> input,DataResult<A> result): if(result.isError()) return DataResult.error(result.error().orElseThrow()::message,result.lifecycle()); return result. Override public <T> RecordBuilder<T> coApply(DynamicOps<T> ops,A input,RecordBuilder<T> result): return result. Сохраняет сообщение, lifecycle, успешные результаты и поведение кодирования, включая ошибки/partial encoding. Удаляет только partial decoding. Javadoc метода представлен и принят; imports MapCodec/MapLike/RecordBuilder. Не заменять на Codec-only wrapper, поскольку loader требует MapCodec.
Unbaked.CODEC обёрнут в StrictCodecs.rejectPartialMapCodec вокруг RecordCodecBuilder.mapCodec целиком, внутренние строгие карты сохранены. Javadoc уточнён: частичные результаты незапечённого описания модели не допускаются, в том числе при ошибках необязательных полей. Владелец подтвердил «Все прошло» после повторного запуска 28 исходных тестов; тесты не ослаблялись. Исправление локальное, remote ещё старый.

### Тестирование

Сверено количество методов опубликованных тестов в 1f7f717 (11 PortModelKeyTest, 15 PortModelComponentTest, 28 MachineBlockStateModelTest). Предыдущие 82 подтверждены более ранними контрольными точками. Переданы ZIP astral-space-machine-model-tests.zip и astral-space-strict-map-codec-tests.zip; целостность проверялась при передаче.

| Тестовый класс | Методов | Результат по сообщению владельца |
|---|---:|---|
| VisualSlotIdTest | 11 | Прошли ранее |
| VisualVariantIdTest | 11 | Прошли ранее |
| VariantSlotDefinitionTest | 17 | Прошли ранее |
| VariantModelComponentTest | 11 | Прошли ранее |
| MachineSideCodecTest | 7 | Прошли ранее |
| VisualPortTypeCodecTest | 7 | Прошли ранее |
| PortModelDefinitionTest | 18 | Прошли ранее |
| PortModelKeyTest | 11 | Прошли ранее, теперь опубликованы |
| PortModelComponentTest | 15 | Прошли ранее, теперь опубликованы |
| MachineBlockStateModelTest | 28 | 21/28 первоначально, все 28 после локального исправления |
| Всего визуализация | 136 | Поэтапные успешные прогоны |
| StrictMapCodecTest | 11 | Прошли локально, ещё не опубликованы |
| Всего новых методов этих этапов | 147 | Не полный suite |

MachineBlockStateModelTest покрывает ID и codec (1), создание/immutable/null (6), корректные JSON (5), отклонение некорректных JSON и nested partial (10), encoding/round-trip (3), зависимости (2), null baker (1). Обе карты необязательны независимо, все rotation_y, обязательные поля, unknown/invalid entries, nested sides/variants; проверка error, отсутствия success и partial. Не проверяет реальный bake и runtime collectParts/createGeometryKey.
StrictMapCodecTest (src/test/java/ru/greatdragonx/astralspace/common/serialization/StrictMapCodecTest.java) — 11 методов: null codec, success decode, error without partial, reject partial, absent optional default, invalid optional, составной optional map regression (shouldRejectPartialConfigurationCreatedByOptionalMapField), success encode, error encode, partial encode, keys. Отдельный класс, существующий StrictCodecsTest (9 методов) не менялся; эти прежние 9 не добавлять к 147 как новые. Владелец подтвердил «Все прошло. Сделай чекпойнт и обнови промпт». Последний полный лог/команда и SHA локальных исправлений не предоставлены. Ассистент тесты не запускал. Не считать полную регрессию выполненной.

### Точная точка продолжения — интеграция Lava

1. Сверить актуальный HEAD и учесть локальный strict MapCodec fix; не просить повторно реализовывать принятые классы. Сначала общий клиентский loader. Проверено: src/main/java/ru/greatdragonx/astralspace/modules/energy/client/EnergyClientEvents.java, @EventBusSubscriber(modid=AstralSpace.MOD_ID,value=Dist.CLIENT), @SubscribeEvent public static void registerBlockStateModels(@NonNull RegisterBlockStateModels event) вызывает event.registerModel(LavaGeneratorBlockStateModel.Unbaked.ID,LavaGeneratorBlockStateModel.Unbaked.CODEC). RegisterBlockStateModels из net.neoforged.neoforge.client.event. Новый loader зарегистрировать на общем клиентском уровне, не в energy module; точный новый класс/пакет сначала согласовать после проверки общих client registrations. Использовать MachineBlockStateModel.Unbaked.ID и CODEC. Старую регистрацию не удалять до переноса JSON/потребителей.
2. Сверить LavaGeneratorBlockEntity.getModelData(), update paths и references. Существующий LavaGeneratorModelDataReader читает локальные LavaGeneratorBlockEntity.FRONT_STATE (fallback OFF) и VISUAL_PORTS (fallback empty list). Перенести проекцию на MachineModelProperties.VISUAL_VARIANTS (front -> устойчивые VisualVariantId) и VISUAL_PORTS. Сохранить конкретный enum LavaGeneratorFrontState, NBT, визуальные уведомления и runtime/баланс. Предлагаемые ID off/running/low_lava согласовать по фактическому enum; не выводить неявно name/ordinal. Не дублировать постоянный источник визуального состояния.
3. Перенести assets/astralspace/blockstates/lava_generator.json. Проверены прежние поля type:"astralspace:lava_generator_dynamic", body:"astralspace:block/lava_generator/body", front_off/front_running/front_low_lava (соответствующие модели под block/lava_generator/), energy_port:"astralspace:block/common/energy_port/model", fluid_port:"astralspace:block/common/fluid_port/model"; четыре facing north/east/south/west с rotation_y 0/90/180/270. В новом JSON сохранить те же body/variant model IDs, ориентации; variant_slots.front с default off, ports energy/fluid со сторонами back,left,right,top,bottom. Не включать FRONT для Lava, но общая инфраструктура поддерживает его. Проверить реальные ресурсные пути перед изменениями. Не менять серверный Lava.
4. Реальный клиент: сопоставить внешний вид всех ориентаций, OFF/RUNNING/LOW_LAVA, одиночные/двойные порты, изменения режимов, независимость geometry key от не влияющего на геометрию ModelData, fallback, reload, particle icon. Проверить корректность model data update/load и синхронизации. Если клиент пока блокирует незавершённый Coal, фиксировать ограничение, не утверждать успешную проверку. После переноса потребителей убрать старый Lava-specific loader/reader/model. Сначала Lava, затем Coal и GUI, cleanup, итоговые проверки.
5. Сохранить все 789 ID матрицы, включая 39 CG-G/M/N/V. Шесть временно отключённых legacy-файлов из 52c5f51 остаются на контроле; mapper-тест не считать пройденным. Открыты непустое запекание обоих компонентов, реальное смешанное размещение, FRONT и все ориентации, runtime keys, GUI и full int ContainerData (32768,40000,Integer.MAX_VALUE,-1), конкретный Coal lifecycle/NBT/capabilities/сеть, физические unload/reload/restart, clean build и полный GameTests. Предыдущие 181 GameTest относятся к Item-этапу. Не менять баланс, общие FE-алгоритмы, серверную архитектуру Lava, не удалять инфраструктуру, которую Lava ещё использует.

Владелец пишет production Java, ресурсы и добавляет тесты; ассистент проверяет actual API, объясняет точные расположения, сигнатуры, семантику и пошаговый алгоритм с небольшими фрагментами, английскими exception messages, русским Javadoc (включая compact ctor) с точным местом размещения, проводит ревью и готовит тесты. Не выдавать готовые production-классы без запроса и не ограничиваться общими описаниями. Соблюдать линтер, в репозитории ассистент меняет только docs/. Исторические контрольные точки сохраняются, постоянные документы обновлять после подтверждения реализации.

Текущий checkpoint меняет только три рабочих Markdown-файла, не Java, ресурсы, постоянную архитектурную документацию и матрицу.

## Уточнение решения — 2026-12-14, декоративное оформление сторон

Владелец согласовал применение декоративных решёток, сервисных люков, технологических и глухих панелей как части оформления механизмов. Сторона без активных портов не обязана быть пустой. Постоянная геометрия входит в body; сменные декоративные элементы — в существующие именованные variant_slots / VariantModelComponent, включая несколько независимых областей одного механизма. PortModelComponent остаётся независимым; декор может сосуществовать с портами и должен быть геометрически совместим с их разрешёнными размещениями. Декор не является ресурсным портом/хэтчем, не влияет на capabilities и не меняет ресурсные права.

Каноническая фиксация: [ADR 021](../../architecture/machines/decisions/AS-MACHINE-021.md), [декоративное оформление сторон](../../architecture/machines/core/visual-system.md#декоративное-оформление-сторон). Отдельный DecorativeModelComponent и новые Java-контракты не нужны. Автоматическое скрытие/замена декора при появлении портов, выбор оформления игроком и анимации оставлены за пределами текущего этапа. Предложенное распределение решёток и люков по сторонам Coal/Lava не является утверждённой геометрией; текущие ассеты сохраняем, редизайн отдельно.

Точка продолжения не меняется: общий loader astralspace:machine_dynamic, затем визуальная интеграция Lava. Предыдущий checkpoint 98c98bd сохраняет технические детали и результаты (136 + 11 тестовых методов). На момент уточнения HEAD до docs-коммита — 98c98bd355bfe60bc179668ee3ba19acb40170f1; статус локального strict MapCodec fix и его теста не изменился по данным ветки. Новых тестов не запускали; изменена только документация, не Java, JSON-ресурсы, текстуры или матрица.

## Контрольная точка — 2026-12-14, регистрация общего загрузчика

**Блок 6, визуальная интеграция.** После согласования декора (831dfad42ad2da1a4f89acd67bef5c547ec0e095) владелец представил локальный класс MachineModelRegistration. Функциональная часть соответствует согласованному API. Единственное замечание к представленному классу: отсутствует приватный пустой конструктор; добавить перед методом register(), чтобы исключить создание экземпляров утилитарной регистрации. Исправление ещё не подтверждено. Не считать регистрацию полностью завершённой, скомпилированной или проверенной в реальном клиенте.

### Состояние репозитория

HEAD перед текущим docs-коммитом: 831dfad42ad2da1a4f89acd67bef5c547ec0e095, tree 156527a59590f3c366b57b5721022cf2babed0c5, «docs: согласовать декоративное оформление механизмов». Проверено дерево и исходники: MachineModelRegistration.java и StrictMapCodecTest.java отсутствуют, StrictCodecs.java не содержит rejectPartialMapCodec, итоговый Unbaked.CODEC не обёрнут в него. Локальный strict fix и 11 тестов приняты ранее и прошли по сообщению владельца; не откатывать при синхронизации с remote. Интегрировать docs-коммит перед push без force-push, опубликовать исправление и регистрацию после проверки. Все десять основных визуальных классов опубликованы в 1f7f717; 136 + 11 = 147 новых методов по последовательным подтверждённым прогонам, не общий suite. В текущем шаге новых запусков не сообщалось.

### Представленная регистрация

Путь: src/main/java/ru/greatdragonx/astralspace/client/model/machine/MachineModelRegistration.java, пакет ru.greatdragonx.astralspace.client.model.machine. Класс public final MachineModelRegistration с @EventBusSubscriber(modid = AstralSpace.MOD_ID, value = Dist.CLIENT). Javadoc класса: «Регистрация общих клиентских моделей механизмов Astral Space», @see MachineBlockStateModel. Метод @SubscribeEvent public static void register(@NonNull RegisterBlockStateModels event) вызывает event.registerModel(MachineBlockStateModel.Unbaked.ID, MachineBlockStateModel.Unbaked.CODEC). Javadoc метода: «Регистрирует загрузчик общей динамической модели механизма», @param event событие регистрации моделей состояний блоков. Добавить private MachineModelRegistration() {} (Javadoc не нужен). Импорты: net.neoforged.api.distmarker.Dist, net.neoforged.bus.api.SubscribeEvent, net.neoforged.fml.common.EventBusSubscriber, net.neoforged.neoforge.client.event.RegisterBlockStateModels, org.jspecify.annotations.NonNull, ru.greatdragonx.astralspace.AstralSpace. Содержимое импортов не было представлено, компиляция не подтверждена.

Используется установленный в проекте шаблон MachinePreviewRegistration (client/gui/render/preview); регистрация только на физической клиентской стороне, не в energy module. ID astralspace:machine_dynamic уже определён в Unbaked. Метод регистрации связывает идентификатор и кодек, не запекает модель. Старый EnergyClientEvents.registerBlockStateModels по-прежнему регистрирует LavaGeneratorBlockStateModel.Unbaked.ID/CODEC (astralspace:lava_generator_dynamic). Оба loader могут существовать параллельно; старый не удалять до переноса JSON и потребителей. Отдельный unit-тест простой регистрации не запланирован, проверка в реальном клиенте при интеграции.

### Следующий функциональный шаг — ModelData Lava

Перед началом сверить актуальный HEAD и учесть локальный код владельца. Закрыть замечание к конструктору, не повторять реализацию уже принятых классов. Проверены реальные исходники на 831dfad:

- src/main/java/ru/greatdragonx/astralspace/modules/energy/blockentities/LavaGeneratorBlockEntity.java: строки 83–84 содержат public static final ModelProperty<LavaGeneratorFrontState> FRONT_STATE и ModelProperty<List<VisualPort>> VISUAL_PORTS. getModelData() (314–319) возвращает ModelData.builder().with(FRONT_STATE,this.getFrontState()).with(VISUAL_PORTS,this.createVisualPortsSnapshot()).build(). Перенести проекцию на MachineModelProperties.VISUAL_VARIANTS (Map<VisualSlotId,VisualVariantId>) и VISUAL_PORTS (List<VisualPort>). Точное место констант ID и helper/switch сначала согласовать; front -> off/running/low_lava — предложенные стабильные ID. Фактический enum LavaGeneratorFrontState в modules/energy/blocks/state/ содержит OFF,RUNNING,LOW_LAVA; не использовать неявный ordinal/name как новый визуальный контракт. Сохранить конкретный enum, NBT front_state, getter, runtime, баланс.
- createVisualPortsSnapshot() (947 и далее) private @NonNull @Unmodifiable List<VisualPort>, строит список из ENERGY_PORT_IDS/FLUID_PORT_IDS, пропускает DISABLED, ID с префиксом energy./fluid., логическая MachineSide. Не переписывать алгоритм, сохранить неизменяемость результата. Сверить окончание метода перед изменениями.
- onDataPacket(Connection,ValueInput) (384–404): сравнивает предыдущий/текущий frontState и Set.copyOf(createVisualPortsSnapshot()) до/после super.onDataPacket, при изменении requestModelDataUpdate() и клиентский level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS). handleUpdateTag(ValueInput) (407–410): super, requestModelDataUpdate(). Эти пути сохранять, если эквивалентность проекции подтверждена; не менять NBT или сетевой протокол без причины.
- Старый LavaGeneratorModelDataReader читает локальные ModelProperty по ссылке на поля LavaGeneratorBlockEntity. Нельзя просто удалить эти поля, пока старый reader/model остаётся в компилируемом коде. Перед изменениями найти все ссылки (включая тесты). Предпочтителен связанный переход ModelData и JSON с очисткой заменённых потребителей, либо явно временная совместимая проекция, если нужна промежуточная компилируемость; не оставлять два постоянных источника состояния. Выбор согласовать по реальным зависимостям.
- Затем blockstates/lava_generator.json на общий loader, те же body/фронтальные модели/FE+Fluid модели, все четыре rotation_y, пять сторон без FRONT. Старый loader/reader/model удалить после переноса потребителей и проверки ссылок. Проверки реального клиента, непустого bake, геометрии, обновлений и reload остаются открытыми.

Правила декора из ADR 021 и visual-system.md сохраняются: постоянный декор в body, сменный в variant_slots, независимые порты; совместимость геометрии с размещениями, без отдельного компонента, редизайна или автоматической замены декора сейчас. Текущая интеграция сохраняет существующие ассеты. После Lava — Coal, GUI, legacy cleanup, полный clean build/JUnit/GameTests и клиентская регрессия. Сохранить 789 ID матрицы. Владелец пишет production-код; ассистент даёт конкретные API/алгоритмы, английские exception messages, русский Javadoc, ревью и тесты. В repo меняет только docs/. Текущий коммит изменяет ровно три рабочих Markdown-файла.

## Контрольная точка — 2026-12-14, визуальная миграция Lava

**Блок 6.** Опубликованы b44b3893ef90b5b743a6cbebb5f55db7ecb6c629 («feat: завершение общей модели динамической отрисовки механизмов», MachineModelRegistration с private ctor, StrictCodecs, MachineBlockStateModel, StrictMapCodecTest) и 96c64c2e7d9ae69d6219594e28ba2cecda407e2a («feat: адаптация Lava Generator», tree 88e3364ff0deba7eae0ffea39a378a1cb3757219). На последнем проведено статическое ревью изменённых исходников, diff, JSON и дерева ресурсов. Функциональных замечаний по изменённому коду нет; успешность компиляции и runtime не подтверждена.

- LavaGeneratorBlockEntity: четыре private static final ID, front/off/running/low_lava, exhaustive switch, Map.of; createVisualVariantsSnapshot() и getModelData() с Javadoc; MachineModelProperties.VISUAL_VARIANTS и VISUAL_PORTS. Старые ModelProperty удалены. createVisualPortsSnapshot(), серверные режимы, NBT, баланс, onDataPacket/handleUpdateTag сохранены.
- blockstates/lava_generator.json: astralspace:machine_dynamic, body и три front-варианта с default off, energy/fluid по back/left/right/top/bottom, rotation_y 0/90/180/270. JSON прочитан, все шесть прямых модельных путей для каждой ориентации существуют в дереве. Геометрия и фактическое запекание ещё не проверены.
- Удалены LavaGeneratorBlockStateModel.java и LavaGeneratorModelDataReader.java, их регистрация и импорты в EnergyClientEvents; registerScreens сохранён. Поиск по 10 непосредственно связанным Java-файлам не выявил legacy-ссылок. Дополнительный расширенный обход прерван лимитом инструментов; необходим git grep по всему src у владельца, не утверждать полный аудит ссылок.
- LavaGeneratorMechanicsGameTests.modelDataReflectsFrontState: сохранены имя и ID, Objects.equals сравнивает всю карту с Map.of(front, off/running); существующие 33 регистрации класса сохранены. Изменения форматирования не являются функциональными изменениями.

### Подготовленные тесты (ещё не внедрены)

Файл astral-space-lava-model-data-tests.patch применяется к src/gameTest/java/ru/greatdragonx/astralspace/gametest/LavaGeneratorMechanicsGameTests.java на базе 96c64c2. Девять новых ID под существующим lava_generator/: model_data_reflects_low_lava, model_data_returns_to_off, model_data_default_ports, model_data_energy_mode_changes, model_data_fluid_mode_changes, model_data_independent_ports_on_same_side, model_data_snapshots_are_unmodifiable, model_data_snapshots_remain_independent, model_data_restored_from_nbt. Использованы реальные публичные методы BE, существующие placeGenerator/insertLava/ticks/detachedFromNbt, проверяются полные VisualPort (ID, type, logical side), точный размер и set equality без зависимости от порядка. INPUT -> SERVICE оставляет визуальный Fluid, DISABLED убирает его; независимые два типа на RIGHT/TOP, пустой список при отключении всех; OFF после 501 тика одной порции, LOW_LAVA на границе 1000 mB; неизменяемость и старые снимки, восстановление из NBT в новом экземпляре BE. 33 -> 42 регистрации этого класса после применения. Проверена структура патча и применение к воспроизведённым точным контекстам исходника; не полное применение в checkout, не компиляция и не запуск. Патч не внесён в репозиторий. Применяет и запускает владелец, затем сообщает результаты. Не обещать точное общее число GameTests по старому счётчику без нового запуска.

### Продолжение

1. Синхронизировать docs checkpoint без force-push, применить патч (git apply --check, git apply), проверить линтер и отсутствие legacy-ссылок по всему src. Прогнать ./gradlew test и ./gradlew runGameTestServer (Windows Wrapper допустим). Сохранить существующие проверки; не подменять отсутствие ошибок статическим ревью. Прежние 136 + 11 методов по последовательным локальным прогонам не являются полным suite.
2. Реальный клиент Lava: все FACING, три состояния, отсутствие/один/два порта на стороне, независимые типы, обновление конфигурации, синхронизация, particle icon, F3+T/F3+A, реальное непустое запекание и отсутствие missing model/геометрических дефектов. Server GameTests не проверяют клиентский renderer, а detachedFromNbt не доказывает физический unload/restart. Если незавершённый Coal блокирует клиент, фиксировать ограничение.
3. После проверки Lava — Coal ModelData/JSON/GUI, удаление заменённого legacy, полная регрессия и постоянная документация. Правила декора 831dfad сохраняются; не начинать редизайн. Сохранить 789 ID матрицы, все серверные контракты и баланс Lava. Текущий коммит изменяет только три рабочих Markdown-файла, не Java, JSON, тесты или матрицу.

## Контрольная точка — 2026-12-14, 190 GameTests

**Блок 6 — серверные интеграционные проверки визуальной проекции Lava приняты.**

Опубликован коммит [e26fff5 — test: обновление игровых тестов Lava Generator](https://github.com/Igor098/astral-space/commit/e26fff54d2c2e8af6a9504d6a0daf9aa9f6ed720), полный SHA e26fff54d2c2e8af6a9504d6a0daf9aa9f6ed720, tree 7b19702cc77f9d7fd497c8268def66800a0c8cac. HEAD перед этим docs-коммитом проверен через GitHub. В опубликованном LavaGeneratorMechanicsGameTests.java подтверждены 42 регистрации (33 прежних + 9 новых), сохранён model_data_reflects_front_state, присутствуют все девять ID из предыдущей контрольной точки. В menuEnergy16BitReassembly устранён deprecated-вызов makeMockServerPlayerInLevel(), используется makeMockPlayer(GameType.SURVIVAL); старый вызов в этом файле отсутствует. Production-код для тестирования не менялся в рамках текущего docs-коммита. Патч не требуется, тесты уже в ветке.

### Результат запуска

Владелец предоставил лог 2026-12-14:

```text
[17:57:40] [Server thread/INFO] [minecraft/GameTestServer]: ========= 190 GAME TESTS COMPLETE IN 1.721 s ======================
[17:57:40] [Server thread/INFO] [minecraft/GameTestServer]: All 190 required tests passed :)
[17:57:40] [Server thread/INFO] [minecraft/GameTestServer]: ====================================================
```

**190/190 обязательных GameTests пройдены, 1.721 s.** Результат подтверждён логом владельца, не независимым запуском ассистента. Это на девять сценариев больше предыдущего результата 181/181. Лог не содержит SHA запуска; e26fff5 — подтверждённая опубликованная ревизия тестового кода на момент фиксации. Полный clean build, отдельный прогон JUnit текущей ревизии, генерация Javadoc и полный git grep по src не подтверждены. Ранее подтверждённые 136 визуальных + 11 сериализационных тестовых методов не суммировать с GameTests как единый прогон.

### Следующий шаг — клиентская проверка Lava

- Проверить загрузку astralspace:machine_dynamic без ошибок codec/ресурсных зависимостей и missing model, непустое запекание корпуса, вариантов и портов.
- Все четыре FACING, off/running/low_lava и переходы между ними; отсутствие портов, одиночный и двойной порт на одной стороне, независимые Energy/Fluid, INPUT↔SERVICE без смены видимой геометрии, отключение порта, корректность логических сторон и размещения.
- Проверить обновления ModelData при изменении режима, load/update-пути, particle icon, отсутствие щелей и наложений, F3+A/F3+T, при возможности два клиента, перезаход и загрузку чанков. Geometry key проверять по реально выбранной геометрии, не требовать равенства разных моделей только по внешнему сходству.
- Server GameTests подтверждают серверную проекцию, но не реальное клиентское запекание, сетевое обновление или физический дисковый restart. Если незавершённый Coal блокирует запуск клиента, зафиксировать причину и отдельно согласовать порядок интеграции.

После успешной клиентской проверки Lava — Coal ModelData, JSON, GUI, legacy cleanup, полный clean build/JUnit/GameTests и клиентская регрессия. Сохранить 789 ID матрицы, баланс и серверную архитектуру Lava, ранее принятые контракты и правила декора из 831dfad. Не возвращаться к проектированию общей динамической модели. Ассистент меняет только docs/, production-код пишет владелец. Текущий коммит обновляет три рабочих Markdown-файла.

## Контрольная точка — 2026-12-14, клиентская проверка Lava

Владелец сообщил «Да, все четко». В интерактивном чек-листе отмечены 18 из 19 пунктов. Подтверждены запуск клиента без ошибок загрузчика модели, четыре ориентации, начальная конфигурация портов, одиночный Energy/Fluid, два порта на одной стороне, возврат одного порта в центр, отключение всех портов, пять логических сторон, INPUT↔SERVICE, варианты OFF/RUNNING/LOW_LAVA и динамическое обновление, F3+A, F3+T, частицы при разрушении, отсутствие ошибок модели в логах. Результат сообщён владельцем, без самостоятельного запуска ассистентом. Пункт «выход из мира и повторный вход» не отмечен; оставить открытым. F3+A не доказывает физическую выгрузку чанка или дисковый restart. Отдельная инструментальная проверка GeometryKey и многоклиентная синхронизация не подтверждены. Последний серверный прогон 190/190 за 1.721 s, без нового запуска. Клиентскую интеграцию Lava в объёме отмеченных проверок принимаем, переходим к Coal. Никаких изменений серверной архитектуры Lava или редизайна.

### Следующий шаг — Coal ModelData

На 62c722bacf208f387bf4861efbfba5337a0a6d3a проверены CoalGeneratorBlockEntity, CoalGeneratorFrontState, CoalGeneratorBlock. BE содержит локальные FRONT_STATE и VISUAL_PORTS (строки 123–124), getModelData() 352–357, createVisualPortsSnapshot() 813–845 (Energy и Item, disabled исключается, List.copyOf), onDataPacket() 402–421 сравнивает enum и Set<VisualPort>, handleUpdateTag() 385–388 запрашивает обновление, notifyVisualStateChanged() 866–875 отправляет Block.UPDATE_CLIENTS при серверном контексте. BlockState только FACING. Enum реализует StringRepresentable: OFF("off"), RUNNING_NORMAL("running_normal"), RUNNING_LOW_FUEL("running_low_fuel"). Предложение для следующего шага: явные четыре private static final ID, slot front, варианты off/running_normal/running_low_fuel, exhaustive switch в createVisualVariantsSnapshot() и Map.of; getModelData() на MachineModelProperties. Сохранить enum, NBT, menu, серверный runtime, существующую проекцию портов и обновления. Перед удалением локальных ModelProperty проверить все потребители, в том числе GameTests. Точные ресурсы Coal и готовность общей Item port модели проверить перед миграцией JSON; не утверждать готовность ассетов без проверки. Не изменять production-код ассистентом. Текущий коммит обновляет только рабочие документы.

## Контрольная точка — 2026-12-15, визуальная миграция Coal

**Блок 6 — визуальная проекция и ресурсы Coal приняты по статическому ревью; визуальный legacy очищен.**

Опубликованные коммиты:

- [8538b40](https://github.com/Igor098/astral-space/commit/8538b4050ae5c6328c08edc738bd9d5c0aeb1951) — feat: новые текстуры и отрисовка CoalGenerator.
- [81e8976](https://github.com/Igor098/astral-space/commit/81e8976b5fa9fd26179e7f0773806fea08e424f4) — fix: отрисовка CoalGenerator как предмета.
- [bfd332f](https://github.com/Igor098/astral-space/commit/bfd332fe227b1ff872c15f06bfe3042aa893d218) — fix: пути к текстурам.
- [77a4d07](https://github.com/Igor098/astral-space/commit/77a4d0718c1b356b82df6e4e27594dbf9104c05b) — feat: очистка устаревшего кода; HEAD перед checkpoint, tree f7e551bef38318167d4838e4e0664572075ad1d9. Владелец сообщил об очистке, опубликованная ревизия проверена.

### Принятая реализация

- CoalGeneratorBlockEntity: FRONT_SLOT_ID = front; FRONT_OFF_VARIANT_ID = off; FRONT_RUNNING_NORMAL_VARIANT_ID = running; FRONT_RUNNING_LOW_FUEL_VARIANT_ID = low_fuel. Последние два ID по выбору владельца приведены к схеме Lava; enum CoalGeneratorFrontState остаётся OFF/RUNNING_NORMAL/RUNNING_LOW_FUEL, его serializedName, NBT и ContainerData не меняются. createVisualVariantsSnapshot() использует exhaustive switch и Map.of, getModelData() передаёт общие MachineModelProperties.VISUAL_VARIANTS/VISUAL_PORTS; оба метода документированы. createVisualPortsSnapshot(), onDataPacket, handleUpdateTag, notifyVisualStateChanged, серверная логика не менялись при переносе.
- blockstates/coal_generator.json: astralspace:machine_dynamic, body = astralspace:block/coal_generator/body, variant_slots.front с default off и off/running/low_fuel; модели front_off/front_running/front_low_fuel непосредственно в models/block/coal_generator, без faces/. Energy и Item используют common/energy_port/model и common/item_port/model, пять логических сторон back/left/right/top/bottom. Четыре facing с rotation_y 0/90/180/270. Соответствие Java и JSON проверено на bfd332f.
- Владелец унифицировал корпус с Lava: body.json имеет ровно пять граней, common/machine/machine_body и particle, без north; front_*.json по одной северной грани, без cullface. PNG front_off/front_running/front_low_fuel существуют. Обе общие модели портов используют port.obj/port.mtl, собственные атласы; наличие ресурсов подтверждено, фактическое запекание Coal ещё не подтверждено. Item-модель items/coal_generator.json указывает на coal_generator/off (полная модель с minecraft:block/orientable, общей текстурой корпуса и front_off). Не удалять off.json. Старые base/running_normal/running_low_fuel и faces/, устаревшие индивидуальные текстуры корпуса удалены владельцем.
- На 77a4d07 проверено отсутствие локальных FRONT_STATE/VISUAL_PORTS ModelProperty и импорта ModelProperty в CoalGeneratorBlockEntity; общие свойства сохранены. coal_generator_old.json отсутствует в дереве. Остаются body.json, front_off.json, front_running.json, front_low_fuel.json, off.json. Полный поиск всех устаревших ссылок по src не подтверждён; git grep выполнить при регрессии. Не удалять DATA_FRONT_STATE, FRONT_STATE_KEY, рабочий enum, NBT или ресурсы item-модели.

### Следующий шаг — GUI Coal

На bfd332f CoalGeneratorScreen ещё использует GuiSideConfigTabOld, Map<PortMode, Identifier> ENERGY_PORT_TEXTURES, старые закомментированные обработчики настройки; getGeneratorStatus() проверяет stored >= capacity, а согласованное условие BUFFER_FULL — свободное место < 40 FE. Сверить текущий класс после cleanup с LavaGeneratorScreen, общими GuiSideConfigTab/GuiSideConfigData и реальными API CoalGeneratorMenu перед указаниями владельцу. Перенести preview и выбор сторон, независимые Energy (DISABLED/OUTPUT) и Item (DISABLED/INPUT/SERVICE), отправку SetMachinePortModePayload, обновление данных и обработчики GUI; сохранять сетевой контракт и инварианты. Не возвращаться к единой маске портов. Проверить состояние редстоуна и статус, расположение виджетов и ресурсы. Старые mapper/payload/handler/registration и отключённые тесты удалять только после проверки всех потребителей и замещения их обязанностей; не удалять общую инфраструктуру, которую использует Lava. Затем интеграционные тесты конкретного Coal (39 требований CG-G/CG-M/CG-N/CG-V), клиентская проверка, полный clean build/JUnit/GameTests и обновление постоянных документов. Ассистент меняет только docs/, production-код пишет владелец, русские Javadoc и английские exception messages.

Последний подтверждённый прогон остаётся 190/190 required GameTests за 1.721 s (Lava checkpoint), не новый прогон Coal. Клиентская проверка Lava принята по 18/19 пунктам; повторный вход, физические unload/restart, отдельная инструментальная проверка GeometryKey и многоклиентная синхронизация не подтверждены. Компиляция и тесты новой ревизии Coal не подтверждены. Сохранить 789 ID матрицы, все согласованные контракты, правила декоративного оформления, баланс и серверную архитектуру Lava. Текущий коммит изменяет только три рабочих Markdown-файла.

## Контрольная точка — 2026-12-15, миграция GUI Coal

**Блок 6 — GUI Coal реализован и принят по статическому ревью; переходим к аудиту оставшегося legacy (блок 7).**

Опубликованы:

- [bff8f7a](https://github.com/Igor098/astral-space/commit/bff8f7acd695789d64d5439547054898031b71e1) — feat: новые текстуры для передней части coal generator. Изменены только три PNG front_off/front_running/front_low_fuel в textures/block/coal_generator. Владелец утвердил OFF после просмотра в мире, затем завершил остальные варианты; идентификаторы, модели и серверный контракт не менялись. Полная клиентская проверка всех состояний Coal этим не подтверждается.
- [e0d43f1](https://github.com/Igor098/astral-space/commit/e0d43f1e6e70deee791210729a5a06fac18ef69f) — feat: миграция GUI Coal Generator. HEAD перед checkpoint, tree 5a69d4ffe1f4fb828bf203bd9091a3cf5ea3c1a8. Изменён только src/main/java/ru/greatdragonx/astralspace/modules/energy/client/screens/CoalGeneratorScreen.java. Проверены diff и актуальный исходник, функциональных замечаний к согласованной миграции нет.

### Принятая реализация GUI

- ENERGY_MODE_OPTIONS: disabled/output; ITEM_MODE_OPTIONS: disabled/input/service; GuiPortModeOption с существующими ключами gui.astralspace.port_mode.*. buildSideConfigData() создаёт HashMap<MachineSide,List<GuiPortEntry>>, обходит все стороны, добавляет независимо Energy и Item при ненулевом режиме, включая DISABLED, использует name().toLowerCase(Locale.ROOT), сохраняет пустые списки, возвращает GuiSideConfigData. Метод документирован. Источник состояния — CoalGeneratorMenu; снимок инициализируется в конструкторе и перестраивается после super.containerTick() перед tick вкладок. GUI не меняет авторитетную конфигурацию локально.
- GuiSideConfigTab вместо GuiSideConfigTabOld, конструктор с font, SIDE_CONFIG_ICON и callback (side,portType,modeId) -> ClientPacketDistributor.sendToServer(new SetMachinePortModePayload(...)). ENERGY_PORT_TEXTURES и импорт старого PortMode удалены. Группы вкладок сохраняются. getPreviewBlockState() возвращает EnergyBlocks.COAL_GENERATOR.get().defaultBlockState(), документирован; не передаёт ModelData BE и не использует facing установленного блока. renderBg() вызывает sideConfigTab.render(x,y,partialTick,graphics,title,previewBlockState,sideConfigData) после статистики до редстоуна; render() после super.render вызывает renderDropdownOverlay(graphics,mouseX,mouseY,x,y,height,sideConfigData). Старые закомментированные render/tooltip удалены. Размер базового GUI 176x166 и существующие фон/слоты/статистика/топливная индикация сохранены.
- mouseClicked: сначала handleDropdownClick, затем leftTabs/rightTabs, machineInfoTab, sideConfigTab, редстоун только при GLFW_MOUSE_BUTTON_LEFT, затем super; прекращение обработки при true. Удалён прежний общий ранний отказ для прочих кнопок. mouseScrolled: sideConfigTab, machineInfoTab, super. mouseDragged: machineInfoTab, sideConfigTab, super. mouseReleased: machineInfoTab, sideConfigTab(event,guiScale,getPreviewBlockState().getValue(CoalGeneratorBlock.FACING)), super. Старый getClickedPort/ToggleCoalGeneratorOutputPayload из экрана удалён. Поведение соответствует Lava; отдельная клиентская проверка ещё нужна.
- getGeneratorStatus(): REDSTONE_DISABLED в первую очередь; int freeSpace = menu.getEnergyCapacity() - menu.getEnergyStored(); BUFFER_FULL при freeSpace < CoalGeneratorBlockEntity.ENERGY_GENERATION_PER_TICK (40), включая полный буфер; далее существующий switch RUNNING_NORMAL -> RUNNING, RUNNING_LOW_FUEL -> LOW_FUEL, OFF -> RUNNING при burnTime > 0, иначе NO_FUEL. Старое stored >= capacity заменено, Javadoc добавлен. При 39960/40000 место для полного тика есть, при 39961 уже нет. Константы, серверный runtime, NBT, enum, меню и сетевые контракты в этом коммите не менялись.

### Следующий шаг — аудит и очистка оставшегося legacy

Начать с точного дерева и ссылок текущего HEAD. Исторический список временно отключённого кода (52c5f51): CoalGeneratorScreen (замещён и очищен), CoalGeneratorMenu (проверить закомментированные getEnergyOutputMask/getEnergySideConfiguration), CoalGeneratorEnergyOutputMapper.java, CoalGeneratorEnergyOutputMapperTest.java, EnergyNetworkRegistration.java, ToggleCoalGeneratorOutputHandler.java; дополнительно проверить ToggleCoalGeneratorOutputPayload.java, GuiSideConfigTabOld, старый PortMode/SideConfiguration и соответствующие GUI-ресурсы. Это кандидаты на аудит, не утверждённый список удаления. Проверить все потребители, ссылки на регистрацию, ассеты, локализации, тесты. Старые тесты не считать пройденными, удалять только полностью заменённые обязанности, сохранять стабильные ID матрицы. Общий SetMachinePortModePayload/handler/registration, общая настройка редстоуна, действующие компоненты Lava, общие FE coordinator/push и серверная инфраструктура остаются. Не удалять используемые классы по одному совпадению имени. Владелец пишет/удаляет production Java, ассистент предоставляет точный план, ревью, тестовые файлы и правит только docs/. После ревью cleanup — интеграционные тесты Coal по действующей матрице, полная клиентская проверка Coal (GUI: разные масштабы, preview, dropdown, независимость режимов, редстоун, статусы, инвентарь/топливо, полный int 32768/40000/Integer.MAX_VALUE/-1; модель: четыре ориентации, все фронтальные состояния, ноль/один/два порта на стороне, Energy+Item, INPUT↔SERVICE, частицы/reload), полная регрессия, актуализация канонических документов и PR. Не начинать новый дизайн механизмов/GUI или миграцию Lava-runtime в этой ветке.

### Подтверждённые результаты и ограничения

Последний сообщённый лог GameTestServer остаётся 190/190 обязательных за 1.721 s на этапе Lava; 136 визуальных + 11 сериализационных JUnit-методов ранее подтверждены по последовательным запускам, не полный текущий suite. Push e0d43f1 не является отдельным подтверждением compileJava/clean build или новой регрессии. Клиентский чек-лист Lava 18/19, повторный вход в мир и отдельные проверки физического unload/restart, GeometryKey, многоклиентной синхронизации остаются открытыми. Клиент Coal и интеграционные тесты новой ревизии ещё не закрыты. Сохранить 789 ID матрицы, включая 39 CG-G/CG-M/CG-N/CG-V; не считать их числом тестов. Только три рабочих Markdown-файла изменяются текущим checkpoint, production/ресурсы/матрица не меняются.

## Контрольная точка — 2026-12-15, очистка legacy Coal

**Блок 7 принят по статическому ревью опубликованного cleanup; следующий блок — 8, интеграционные проверки и документация.**

Владелец сообщил об очистке, в чек-листе отмечены все 13/13 пунктов. Опубликован [853f2c2 — feat: очистка старого неиспользуемого кода и ресурсов](https://github.com/Igor098/astral-space/commit/853f2c24206cd28dfd81f300dd4f16e57b8f3964), HEAD перед docs-коммитом, tree f36cdf07d978cd62251e04232345ff8dcd17c474. Проверены diff коммита, полное нетранкированное дерево и актуальный CoalGeneratorMenu. Изменены 15 файлов: 14 удалений и одна правка меню. Все согласованные кандидаты отсутствуют в дереве.

### Удалённое legacy

Пути Java относительно src/main/java/ru/greatdragonx/astralspace/:

- modules/energy/config/CoalGeneratorEnergyOutputMapper.java — закомментированный mapper прежней маски выходов, не восстанавливать.
- modules/energy/network/EnergyNetworkRegistration.java, ToggleCoalGeneratorOutputHandler.java, ToggleCoalGeneratorOutputPayload.java — старый сетевой контур, заменён общей настройкой портов.
- client/gui/tabs/GuiSideConfigTabOld.java — старая плоская схема.
- common/machine/PortMode.java, SideConfiguration.java, SidePortConfig.java — однотипная конфигурация одного порта на сторону, заменена ресурсными режимами и GuiSideConfigData.

Удалён src/test/java/ru/greatdragonx/astralspace/modules/energy/config/CoalGeneratorEnergyOutputMapperTest.java (ранее полностью закомментирован; не считать удаление потерей ранее запущенного теста или доказательством покрытия новой системы). Удалены три PNG из src/main/resources/assets/astralspace/textures/gui/common/side_config/: energy_port_disabled.png, energy_port_output.png, machine_center.png. В CoalGeneratorMenu удалены только закомментированные getEnergyOutputMask()/getEnergySideConfiguration(); действующие getEnergyPortMode/getItemPortMode/setPortMode/withGenerator сохранены. Дополнительно владелец удалил backup/CoalGeneratorBlockEntity.java и backup/EnergyDistributionManager.java, поэтому резервные копии перед PR повторно не очищать.

### Что сохранено намеренно

EnergyPushTransferOld, EnergyTransferCoordinator и соответствующие тесты существуют в текущем дереве: используются LavaGeneratorBlockEntity (серверная миграция Lava вне scope). MachineNetworkRegistration, SetMachinePortModeHandler/Payload и SetMachinePortModePayloadTest сохранены. Общие ресурсные режимы EnergyPortMode/FluidPortMode/ItemPortMode, текущие GUI, сетевой редстоун, Machine Core и FE-алгоритмы не заменять и не удалять. Не возвращаться к маске энергетических выходов. Никаких дополнительных production-изменений ассистентом.

### Следующий шаг

1. Подтянуть checkpoint, выполнить локальный поиск оставшихся legacy-ссылок по src (точные имена удалённых классов, старых методов и текстур), затем baseline: .\\gradlew.bat test и .\\gradlew.bat runGameTestServer. Последний подтверждённый результат 190/190 за 1.721 s относится к этапу Lava, не к текущему HEAD. Новый запуск и полный локальный grep пока не подтверждены; статическое ревью не заменяет компиляцию.
2. Сверить актуальный docs/architecture/machines/test-matrix.md, generators/coal-generator-mk1.md, production CoalGeneratorBlockEntity/Menu, сетевой контракт и существующие GameTest registrations/helpers. Составить таблицу покрытия 39 CG-G/CG-M/CG-N/CG-V; сохранить все 789 стабильных ID, не интерпретировать число требований как число методов. Подготовить реальные интеграционные GameTests Coal: начальная конфигурация, топливо/полный тик/редстоун/Push-Pull, независимые Energy/Item, capabilities, ориентация, отзыв старых обработчиков, NBT, ручной доступ и меню, общая визуальная проекция. Не дублировать без причины тесты общей инфраструктуры; проверить реальные машины, не только тестовые BE. Владелец добавляет тестовые файлы и запускает, ассистент предоставляет готовые файлы и ревью. Не ослаблять контракты ради зелёных тестов.
3. Реальный клиент Coal: все FACING/фронтальные варианты, ноль/один/два порта, независимые Energy+Item, INPUT↔SERVICE, preview, выпадающий список, масштаб GUI, редстоун, статусы, инвентарь, полный int (32768/40000/Integer.MAX_VALUE/-1), синхронизация, частицы/reload. Повторный вход Lava, физическая выгрузка и дисковый restart остаются отдельными проверками. Не подменять их detached NBT или F3+A. Полный clean build/JUnit/GameTests, результаты зафиксировать, актуализировать постоянную документацию по факту реализации с сохранением ID и ADR; затем финальная подготовка PR владельцу.

Ограничения: полный аудит ссылок после удаления по всем исходникам не выполнялся ассистентом, новых логов тестов нет; клиентскую проверку Coal не считать пройденной. Ранее 136 визуальных + 11 сериализационных JUnit-методов подтверждены по этапам, не текущая полная регрессия. В текущем checkpoint изменяются только три рабочих Markdown-файла, матрица/production/ресурсы не меняются.

## Контрольная точка — 2026-12-15, редизайн GUI Coal и общий атлас

**Дополнительная графическая задача после блока 7 реализована; статическое ревью принято с замечаниями к остаточной очистке. Следующий основной блок — 8.**

[0e7e043 — feat: обновление GUI Coal и унификация статусных иконок](https://github.com/Igor098/astral-space/commit/0e7e0434cb05a30d8d73dca62e4745adf0b1d564), tree 349ec7b68259cb42c5af134b86f0cd397c18253d. Проверены diff, исходники обоих экранов, статусы, меню, renderer, enum, локализации и дерево ресурсов. HEAD перед checkpoint. После b17c09b владелец также ограничил видимость withGenerator; в актуальном CoalGeneratorMenu метод private, реализация сохранена. Серверный runtime, NBT, сетевые/портовые контракты и модель блока не изменялись редизайном.

### Основной GUI Coal v3

- Единый формат Mk I по Lava, не по внешнему виду блока: 176×196 логических пикселей, shell/wells/energy_fill и анимационные слои 704×784. Fuel ResourceHandlerSlot (21,33), addInventoryExtendedSlots(9,107), addInventoryHotbarSlots(9,169), порядок слотов и quickMoveStack не изменены. Прежняя геометрия 176×166 заменена. GuiSideConfigTab, snapshot, сетевой callback и мышь сохранены.
- drawGuiLayer масштабирует полный слой 704×784 до 176×196. renderBg: WELLS → drawEnergyFill → drawCombustion → SHELL → drawBurningFlame → drawBurnTime/drawEnergyAmount/drawGeneratorStatus → боковые вкладки. Энергетическое окно x=[135,160), y=[27,71), 44 px, высота по stored/capacity, умножение long, scissor снизу вверх. Камера сгорания показывает полный прозрачный кадр при frontState != OFF; 16 кадров animated/combustion_00…15.png, 4 тика на кадр, floorMod по gameTime, цикл 64 тика. При остановке производства топка холодная, остаток цикла сохраняется. Пламя burn_fill.png 56×56 отображается 14×14 в (22,54), scissor по burnTime/burnDuration; пустой силуэт входит в wells. Отдельный burn_empty не нужен.
- Время MM:SS с округлением вверх до секунды ((max(0,burnTime)+19L)/20); центр (30,80), верхний предел масштаба 0.52f. Энергия в k с округлением, центр (147,80), 0.54f. Точные значения в tooltip. Заголовок центрируется через GuiTextRenderer, максимум 0.65f, y=6, локальные координаты. Статусная панель 62 px, иконка 6, gap 2, STATUS_ICON_Y=79, STATUS_TEXT_Y=80.0f, общий renderer. Логика getGeneratorStatus (redstone, free<40, фронт и остаток цикла) сохранена.
- PNG-заголовки подтверждены непосредственно по GitHub: common/status_icons.png 256×256 RGBA8; shell, wells, energy_fill и крайние кадры 00/15 704×784 RGBA8; burn_fill 56×56 RGBA8. Все 16 файлов присутствуют в дереве. Попиксельное сравнение опубликованного атласа и всех кадров с графическим оригиналом в этом ревью не проводилось.

### Общий атлас и локализация

Согласованный контракт внесён в [visual-system.md](../../architecture/machines/core/visual-system.md#общий-атлас-статусных-иконок-gui). GuiStatusIcon (client/gui/components) хранит явные u/v, GuiStatusIconRenderer (client/gui/render) хранит путь, размер атласа и размер ячейки; draw(graphics,icon,x,y,size), проверки graphics/icon nonnull и size>0, координаты назначения не ограничены. CoalGeneratorGuiStatus/LavaGeneratorGuiStatus сохраняют семантику, цвет, перевод и ссылку на общую иконку. Общие ENERGY_GENERATION, ENERGY_BUFFER_FULL, REDSTONE_DISABLED; Coal SOLID_FUEL_LOW/EMPTY, Lava LIQUID_FUEL_LOW/EMPTY. Индивидуальные status_icons.png удалены. Общие gui.astralspace.tooltip.energy/lava/burn_time добавлены в ru_ru/en_us; оба экрана используют новые ключи. Ключи старых подсказок ещё присутствуют.

### Замечания к опубликованному коду — исправить до baseline

1. GuiStatusIconRenderer final, но приватный конструктор отсутствует: добавить private GuiStatusIconRenderer() {} для исключения создания экземпляров.
2. LavaGeneratorScreen: удалить оставшийся неиспользуемый STATUS_ICON_SOURCE_SIZE = 32.
3. После проверки ссылок удалить gui.astralspace.lava_generator.lava.tooltip и gui.astralspace.lava_generator.energy.tooltip из обеих локализаций (в актуальном LavaScreen уже заменены). Не удалять используемые ключи.
4. После проверки ссылок удалить неиспользуемые textures/gui/coal_generator.png и textures/gui/coal_generator/combustion_fill.png; прежние flame_empty/full и индивидуальные атласы уже отсутствуют. Не затрагивать ресурсы Lava или общие ресурсы по аналогии без проверки.

### Дальше и границы доказательств

Владелец показал работающий Coal GUI на промежуточном этапе, уточнил размеры текста и сообщил о выполнении унификации/пуше. Полный новый клиентский checklist (оба генератора, все пять статусов, независимые порты, preview, tooltip, разные GUI scale, топливо, полный int и физический reload) отдельно не подтверждён. Ассистент не запускал сборку или Minecraft. Последний подтверждённый лог 190/190 required GameTests за 1.721 s на этапе Lava; 136 визуальных +11 сериализационных JUnit-методов — предыдущие поэтапные проверки. После устранения четырёх замечаний прогнать .\\gradlew.bat test и .\\gradlew.bat runGameTestServer, сверить 39 CG-G/CG-M/CG-N/CG-V с фактическим покрытием, подготовить недостающие интеграционные тесты конкретного Coal, выполнить реальную клиентскую проверку и clean build. Сохранить 789 ID матрицы. Затем актуализировать постоянную документацию по факту проверок и подготовить PR. Не начинать новый редизайн, миграцию Lava runtime или повторную разработку согласованного атласа. Текущий docs-коммит содержит только три рабочих файла и целевой раздел общего визуального контракта; production, ресурсы и матрица не меняются.

## Контрольная точка — 2026-12-15, завершение редизайна GUI

**Все четыре замечания предыдущего ревью закрыты по опубликованному коду; production-миграция и дополнительная графическая задача приняты по статическому ревью. Следующий блок — 8, тестирование и документация.**

[0b92adc — refactor: удаление неиспользуемых ресурсов и небольшие фиксы](https://github.com/Igor098/astral-space/commit/0b92adcbeb5479f101aa8c9073adf6bf6c541eb4), HEAD перед checkpoint, tree e0166036e9f54ada699ebbf9ad521d38d9862410. Проверены опубликованный diff, полный нетранкированный список файлов, актуальный GuiStatusIconRenderer, LavaGeneratorScreen, en_us/ru_ru. Изменены шесть файлов:

- GuiStatusIconRenderer: добавлен private GuiStatusIconRenderer() {}. Контракт draw, проверки и размеры атласа неизменны.
- LavaGeneratorScreen: удалена STATUS_ICON_SOURCE_SIZE; общая отрисовка и координаты панели сохранены.
- en_us.json и ru_ru.json: удалены gui.astralspace.lava_generator.lava.tooltip и gui.astralspace.lava_generator.energy.tooltip; три общих ключа gui.astralspace.tooltip.energy/lava/burn_time присутствуют.
- Удалены textures/gui/coal_generator.png и textures/gui/coal_generator/combustion_fill.png. В дереве также отсутствуют индивидуальные статусные атласы Coal/Lava. Общий атлас и все действующие слои/кадры сохраняются.

Прежние четыре замечания из контрольной точки 28aa2cc закрыты. Не возвращаться к редизайну, повторной миграции GUI или созданию отдельных атласов. Постоянный контракт уже записан в docs/architecture/machines/core/visual-system.md#общий-атлас-статусных-иконок-gui. Дополнительные production-изменения ассистентом не выполнялись.

### Точка продолжения

1. Подтянуть checkpoint. Проверить локальный поиск оставшихся legacy-ссылок (включая старые свойства Coal, классы и текстуры, getIconU/getIconV, прежние tooltip-ключи) и выполнить .\\gradlew.bat test, .\\gradlew.bat runGameTestServer. Не удалять действующий EnergyPushTransferOld/EnergyTransferCoordinator и тесты Lava. Последний подтверждённый лог 190/190 за 1.721 s относится к Lava; новый baseline не подтверждён.
2. Сверить актуальные требования в docs/architecture/machines/test-matrix.md, спецификацию Coal, production исходники и существующие тесты/регистрации. Подготовить карту покрытия всех 39 CG-G/CG-M/CG-N/CG-V с сохранением 789 ID; не подменять число требований числом методов. При пробелах подготовить готовые интеграционные тесты реального Coal, не дублировать без причины проверенную общую инфраструктуру. Владелец пишет production, ассистент готовит тесты и docs; не менять контракты ради зелёного запуска.
3. Проверить реальный клиент (новый Coal GUI v3, общие иконки обоих генераторов, все статусы, ресурсные порты/preview/GUI scale/tooltip/слоты, ModelData, четыре FACING, reload, полный int 32768/40000/Integer.MAX_VALUE/-1), физический unload и дисковый restart отдельно. Зафиксировать результаты, выполнить полный clean build/JUnit/GameTests, актуализировать постоянную документацию по факту проверок, подготовить PR.

Ограничения: полное локальное сканирование ссылок, новый тестовый прогон, clean build, полная клиентская регрессия после GUI v3 не подтверждены. Предыдущий клиентский Lava 18/19 не подтверждает новую версию; повторный вход, физические unload/restart, отдельная проверка GeometryKey и многоклиентная синхронизация остаются открыты. Владелец демонстрировал промежуточный работающий GUI Coal, но это не полноценная клиентская проверка. Текущий checkpoint изменяет только три рабочих Markdown-файла, не production, ресурсы, матрицу или постоянные контракты.

## Контрольная точка — 2026-12-15, baseline после редизайна GUI

Владелец сообщил о только что выполненном прогоне после исправлений 0b92adc и docs-checkpoint [eb52d4b](https://github.com/Igor098/astral-space/commit/eb52d4ba39717bc4995dea00757659c321707f69): «Все unit-тесты проходят. Все 190 GAME TESTS тоже проходят. Только что прогнал».

**Базовая регрессия принята: все unit-тесты зелёные; 190/190 GameTests прошли.** Это новый результат после миграции и редизайна Coal, не повтор прежнего результата Lava. Удалённый HEAD на момент фиксации — eb52d4ba39717bc4995dea00757659c321707f69; production-ревизия — 0b92adcbeb5479f101aa8c9073adf6bf6c541eb4. Точный локальный SHA, команды, число unit-тестов, длительность и полный лог нового прогона не предоставлены; результат фиксируется по сообщению владельца, ассистент тесты не запускал. Не переносить 1.721 s из исторического лога Lava на новый прогон.

Следующий шаг блока 8: сверить 39 требований CG-G/CG-M/CG-N/CG-V с фактическими production-классами, существующими unit/GameTests и регистрациями; составить карту покрытия и подготовить недостающие тесты конкретного Coal. Не выводить покрытие из общего числа 190 и не дублировать общую инфраструктуру без причины. Сохранить 789 ID матрицы. Production-код пишет владелец, ассистент готовит тесты и docs. Не менять согласованные контракты ради тестов.

Остаются отдельные проверки: полный поиск остаточных ссылок, клиентская регрессия Coal/Lava после GUI v3, реальная синхронизация полного int, физический unload/restart, многоклиентная синхронизация, GeometryKey; итоговый clean build и полный прогон после добавления новых тестов; актуализация постоянной документации и PR. Новый baseline не доказывает прохождение этих сценариев. Текущий коммит изменяет только три рабочих Markdown-файла.

## Контрольная точка — 2026-12-15, реорганизация GameTest

[199cdd3 — refactor: реорганизация структуры GameTests](https://github.com/Igor098/astral-space/commit/199cdd38fcaaf0d96b73090e016493cc714857b5), tree b4ec3b4b5e012774c91ec63f9b04c9d3172f6182. Владелец подтвердил повторный запуск: 190/190 GameTests, ошибок нет. Время/полный лог не предоставлены. Предыдущий подтверждённый unit-baseline сохраняется; отдельный повторный unit-прогон после переноса не заявлен.

Принята организация пакетов под ru.greatdragonx.astralspace.gametest:
- common.machine: AbstractMachineRuntimeGameTests; common.energy: AbstractEnergyMachineIntegrationGameTests; common.integration: EnergyItemIntegrationGameTests.
- common.energy.generator: семь AbstractGenerator*GameTests, их локальные GameTestGeneratorBlock/Entity/Registry, GameTestRecordingEnergySink, GameTestRemotePortGenerator, GameTestTransferReceiver, GeneratorGameTestRegistration. Локальные fixtures сохраняют package-private доступ.
- modules.energy.lava: два Lava-набора и LavaGameTestRegistration; modules.energy.coal: пустой CoalGameTestRegistration. support.energy: публичный GameTestEnergySink с публичными registerCapabilities и place, регистрируется один раз из AstralSpaceGameTestMod.
- Корневая точка входа делегирует регистрацию; перенос и изменения видимости/импортов не требуют изменения логики проверок. Ресурсы, production и матрица не менялись. Coal-наборы ещё не добавлены. Идентификаторы прежних тестов и ресурсных регистраций сохранены по diff; полный список исполненных ID из локального лога не предоставлен.

Планировочный аудит 39 CG-требований (10 G, 8 M, 12 N, 9 V): CG-N-01/02/06 непосредственно покрыты общими кодеками, CG-N-03 — codec покрыт, интеграция потребителей отдельно. Общие тесты FuelCycle, ItemPortHandler (включая пять логических портов Coal), EnergyItemIntegration и AbstractGenerator не заменяют проверки реального Coal. Подготовленный первый набор CoalGeneratorIntegrationGameTests содержит семь сценариев: default_configuration, five_item_ports_share_fuel_slot, fuel_slot_effective_capacity, rejects_non_fuel_and_remainders, item_modes_on_held_handler, independent_energy_and_item, fuel_insert_rollback_and_first_tick. Следующий коммит — блок 8.1: разместить класс в gametest.modules.energy.coal, заполнить CoalGameTestRegistration.register двумя вызовами регистрации TEST_FUNCTIONS и registerGameTests. Не дублировать регистрацию в корневом классе. Ожидается 197 GameTests; пока новый набор не запускался. После этого блоки 8.2–8.6 по плану. Не считать планировочный аудит окончательным покрытием, не менять 789 ID и production-контракты. Остальные клиентские и итоговые проверки открыты.

## Контрольная точка — 2026-12-15, автоматизированные тесты Coal

[8ba2792 — test: комплексное тестирование Coal Generator MkI](https://github.com/Igor098/astral-space/commit/8ba2792834f0fbbcc4b3101b5630d6890038a6d2). Опубликованы пять новых классов и изменена их групповая регистрация в CoalGameTestRegistration. Все шесть изменённых путей относятся к src/gameTest/java/ru/greatdragonx/astralspace/gametest/modules/energy/coal; production и постоянные документы не изменены. Проверены опубликованный состав коммита, регистрации и утверждения тестовых сценариев. По согласованию с владельцем блоки 8.1–8.4 объединены в один коммит, промежуточные локальные прогоны сохранены как контрольные результаты.

| Блок | Класс | Новых | Обязательные GameTests |
|---|---|---:|---|
| 8.1 | CoalGeneratorIntegrationGameTests | 7 | 197/197, 2.560 s |
| 8.2 | CoalGeneratorProductionGameTests | 13 | 210/210, 2.181 s |
| 8.3 | CoalGeneratorLifecycleGameTests | 6 | 221/221, 2.265 s (совместно с ModelData) |
| 8.3 | CoalGeneratorModelDataGameTests | 5 | тот же прогон |
| 8.4 | CoalGeneratorMenuGameTests | 10 | 231/231, 2.963 s |

Итого 190 ранее существовавших + 41 новый обязательный GameTest. Владелец после push подтвердил успешные test и javadoc. Ассистент сборку и игру не запускал; число unit-тестов, полный вывод test/javadoc и итоговый clean build не предоставлены. Регистрация пяти наборов подтверждена статически; все имена сценариев внутри наборов различны. Блоки 8.1–8.4 приняты в границах фактически проверенных сценариев, не как полное закрытие 39 требований.

### Карта покрытия и остатки

| ID | Подтверждённая область / ограничение |
|---|---|
| CG-G-01/02 | default_configuration, five_item_ports_share_fuel_slot, fuel_slot_effective_capacity, производственные тесты; отсутствие второго процесса также проверяется статически |
| CG-G-03/04 | rejects_non_fuel_and_remainders, effective capacity/components, первый тик; положительная длительность >32767, фильтр без level и изменение пригодности сохранённого топлива отдельно не доказаны |
| CG-G-05 | fuel_insert_rollback_and_first_tick, exact_cycle_and_restart и общие FuelCycle tests; rollback непосредственно списания топлива и точные dirty callbacks реального Coal не наблюдались |
| CG-G-06 | full_buffer_no_new_fuel, free_space_39_and_40, redstone_pause_and_resume, first/second push, shared output budget, automatic_block_ticker |
| CG-G-07/08 | пять портов, held handler, независимые ресурсы, four_facings, disabled_rotation, replace_owner; физическая выгрузка чанка отдельно |
| CG-G-09/10 | nbt_round_trip_and_resume, invalid_cycle_nbt; восстановление установленной новой BE и продолжение цикла, отсутствие старых NBT-полей; не дисковый restart |
| CG-M-01/02/04/05/06 | layout_and_independent_copy, manual_insert_take, manual_swap_and_filter, оба shift-теста; эффективный предел компонента проверен через capability, отдельная проверка ручной вставки стека с нестандартным максимумом остаётся |
| CG-M-03/07 | обычное частичное/полное извлечение и реальные GUI операции; извлечение топлива, ставшего непригодным, и точные dirty/rollback callbacks не подтверждены |
| CG-M-08 | независимая копия, компоненты, начальный снимок слотов; реальная синхронизация слотов клиентом отдельно |
| CG-N-01/02/06 | существующие unit-кодеки; общий SetMachinePortModePayload заменил прежнее конкретное имя |
| CG-N-03/04 | menu_data_projection, menu_client_full_int_values, существующие кодеки и 190 базовых GameTests; Lava consumer регрессия в реальном клиенте отдельно |
| CG-N-05 | открыто: ContainerSynchronizer и SimpleContainerData проверены, не фактический сетевой канал; обязательны 32768, 40000, Integer.MAX_VALUE и -1 при открытии и обновлении |
| CG-N-07/08/09/10 | прямой вызов общих handlers в GameTest, действующее/неподходящее меню, дистанция, удаление, closed runtime, допустимые/запрещённые запросы и повтор; реальный сетевой поток и клиентское подтверждение отдельно, отсутствие лишних callbacks не доказано счётчиком |
| CG-N-11/12 | menu_update_tag_and_packet проверяет содержимое, detached_projection — ModelData без открытого runtime; клиентские handleUpdateTag/onDataPacket, уведомления при изменении/совпадении не подтверждены |
| CG-V-01/03 | front_threshold_8000_and_7999, front_projection, pause/resume; счётчик dirty/visual notification не проверен |
| CG-V-02 | long формула сверена статически; переполнение int и изменение пригодности ресурса отдельными тестами не воспроизведены |
| CG-V-04 | invalid_front_nbt и round-trip; точная тишина восстановления не измерялась |
| CG-V-05/06/08/09 | открыты реальные GUI статусы, шкалы/прогресс на границах, вкладка портов и preview |
| CG-V-07 | все пять сторон, независимые порты, immutable/independent snapshots, detached_projection; клиентское запекание и доставка отдельно |

Не изменять 789 ID постоянной матрицы. Данная карта — рабочий аудит, а не новая спецификация. Не считать все строки полностью закрытыми только по количеству зелёных тестов. При необходимости дополнительных тестов сначала согласовать доступный способ проверки, без Reflection, Mockito, тестовых швов в production или изменения контрактов ради покрытия.

### Следующий шаг

8.5 — реальный клиент Coal/Lava: GUI v3, все статусы и приоритеты, общий атлас, шкалы и tooltip, слоты, независимые порты и preview, четыре ориентации, динамические модели, подтверждённые режимы, реальная передача полного int на открытии и обновлении (CG-N-05 — обязательный критерий), многоклиентная синхронизация, GeometryKey. Физические unload/reload и дисковый restart зафиксировать отдельно. Непроверенные граничные сценарии выше не терять; решение по способу их проверки до финального принятия. Затем 8.6: полный clean build, GameTests, актуализация постоянных документов по факту проверок; 9: финальный checkpoint, cleanup, описание PR и merge владельцем. Не начинать миграцию Lava runtime или редизайн.

## Контрольная точка — 2026-12-15, фактическая клиентская проверка Coal

Владелец сообщил о ранее выполненной проверке в Minecraft: анимации работают, статусы меняются, генерация и передача FE работают, предметы принимаются и выдаются через SERVICE, полная энергетическая шкала и tooltip отображаются, порты изменяются в реальном времени, после перезапуска состояние на месте. Эти сценарии принимаются по наблюдению владельца; не требуется повторять их целиком ради формального чек-листа. Ассистент клиент не запускал. Конкретный SHA локального прогона, тип запуска (одиночная игра/отдельный сервер), точные значения tooltip, состав проверенных статусов и полей после restart не предоставлены.

Блок 8.5 продвинут: основное игровое поведение, GUI Coal и пользовательское наблюдение сохранения после перезапуска подтверждены. Не считать этим доказанными все комбинации, физическую выгрузку чанка отдельно от перезапуска, каждый NBT-атрибут, все варианты динамической геометрии, повторную регрессию Lava после общего атласа или полный int-контракт. Отображение полной шкалы является положительным наблюдением для 40000 FE, но без точного числового значения и проверки начального/последующего сетевого обновления не закрывает CG-N-05. Сосредоточить остаточную проверку на точных значениях 32768, 40000, Integer.MAX_VALUE и -1 (не подменять передачу данных SimpleContainerData), Lava после общих изменений, отдельно не проверенных критических сценариях. Не запускать повторный большой checklist без необходимости. Остальные непроверенные условия карты покрытия сохраняются. После согласования остаточных проверок — 8.6, clean build/GameTests и постоянные документы.

### Уточнение владельца

Владелец отдельно подтвердил: в tooltip полного буфера отображается именно 40 000 FE; разъёмы модели блока динамически меняются при настройке портов; Lava Generator проверялся после последних изменений. Основная клиентская регрессия Coal/Lava принята по наблюдениям владельца, без утверждения полного покрытия всех комбинаций. Значение 40000 получило фактическое клиентское подтверждение; это не доказывает все четыре значения CG-N-05 на открытии и обновлении. Остаточный целевой сценарий: на отдельном тестовом Coal без соседей установить redstone_control_mode=WHEN_POWERED при отсутствии сигнала, через /data merge block задать energy.stored_energy (LongTag) и generation_process.fuel_cycle.remaining_ticks/total_ticks (IntTag), проверить точные tooltip на открытии и после изменения (второй игрок/серверная консоль, либо клиентский debugger). FRONT=-1 проверить на клиентском ContainerData/menu getter; отсутствие разъёма само по себе не доказывает числовой код. Не менять production ради теста, использовать отдельный тестовый мир/блок. Физическая выгрузка и многоклиентность не подтверждены. Остаточные пробелы матрицы сохранены, не считать этап полностью закрытым.

### Результат граничного прогона и два обнаруженных дефекта

Владелец подтвердил ожидаемые значения предложенного клиентского сценария с NBT (32768 FE, 40000 capacity, remaining_ticks/total_ticks = 2147483647, блокировка редстоуном); проверка при открытии меню принята по сообщению владельца. Отдельная проверка последующего изменения по сети и числового FRONT=-1 пока не подтверждена.

До финального принятия необходимо исправить два обнаруженных владельцем дефекта реального Coal:
1. При изменении режимов портов соседние блоки не получают world neighbor notification. В прежней реализации FE переключался через setBlock(..., Block.UPDATE_ALL), в новой оба callback конфигурации вызывают только notifyVisualStateChanged (sendBlockUpdated с UPDATE_CLIENTS). Energy/Item участники уже выполняют markDirty и согласование capabilities до callback владельца. Предлагаемое исправление — отдельная реакция Coal на фактическое изменение портов, с явным ServerLevel.updateNeighborsAt после согласования; не привязывать к изменению frontState, не дублировать capability invalidation, не возвращать портовые свойства в BlockState. Проверить реальные соседние механизмы; если они обновляют геометрию исключительно через shape update, уточнить требуемый вид уведомления по их поведению.
2. При разрушении Coal содержимое топливного слота пропадает. В CoalGeneratorBlockEntity отсутствует preRemoveSideEffects, а хранилище не является vanilla Container. Предлагается штатный BlockEntity.preRemoveSideEffects(BlockPos, BlockState) для серверного выпадения и очистки физического топливного слота, независимо от режимов портов; не выполнять выпадение в setRemoved/onChunkUnloaded, не возвращать уже оплаченное топливо. Проверить пустой/непустой слот, компоненты и количество, все Item-порты DISABLED, повторное удаление/поворот/reload без дублирования.

Это функциональные замечания, не повод повторять всю миграцию или менять общие runtime-контракты. Production исправляет владелец, затем целевые регрессионные GameTests и общий прогон. Блок 8.5 остаётся открытым, 8.6 не начинать до исправлений. Постоянные документы и ID матрицы пока не изменены.

### Уточнение после исправлений в игре

Владелец подтвердил работоспособность двух предложенных исправлений (уведомление при смене режимов и выпадение содержимого при разрушении). На момент сообщения production-коммит ещё не опубликован; окончательное ревью и регрессия после исправлений впереди. Обнаружен третий дефект: после повторной установки Coal рядом с существующими трубами они визуально не подключаются до переключения порта. Вероятная причина — первоначальная проверка соседом до открытия общего runtime; по исходникам оба участника закрывают внешний доступ до OPEN, onLoad публикует capability invalidations, но не neighbor update. Точный момент запроса стороннего мода не наблюдался. Предлагается локально в Coal одноразовое уведомление соседей при первом штатном серверном тике экземпляра с открытым runtime, перед унаследованным производственным тиком, без изменения Machine Core и без повторного открытия/инвалидации capabilities. Флаг экземпляра не сохраняется в NBT; проверяется актуальность BE в мире. Не использовать периодические neighbor updates. Проверить повторную установку рядом с трубами, активные и отключённые грани, обычную загрузку и отсутствие повторных уведомлений. Решение пока не реализовано и не подтверждено; 8.5 остаётся открытым.

## Контрольная точка — 2026-12-16, общая публикация ресурсных изменений

После подтверждения первых двух исправлений Coal в игре и обнаружения проблемы первоначального подключения труб согласовано развивать общую публикацию ресурсных событий Machine Core. Предыдущий вариант с флагом первого тика Coal и вариант с обязательным переопределением onMachineRuntimeOpened в каждом механизме отклонены. Не добавлять индивидуальные обходы в тикеры.

Согласована модель двух независимых наборов мировых позиций: инвалидация capabilities и уведомление соседей. Появление/исчезновение доступного порта, изменение его мировой точки или внешней грани требуют обоих видов публикации; изменение допустимых операций при сохранённой физической привязке (например INPUT→SERVICE) требует neighbor update без дополнительной capability invalidation. Замена endpoint при неизменных условиях подключения требует инвалидации; неизменный режим, тихая загрузка NBT, изменения количества ресурса и rollback не требуют ресурсных уведомлений. Штатное закрытие при выгрузке — без neighbor updates. Для остальных причин закрытия и аварийной очистки точная политика ещё согласуется. Физически недоступные порты без изменения внешних условий не создают уведомлений соседей. Публикация привязана к мировым позициям портов, а не только к BE-владельцу. Согласование предшествует публикации; инвалидации предшествуют neighbor updates. Безопасность момента onLoad, границы загруженных чанков, реентерабельность и политика исключений уведомлений ещё не утверждены. Не считать наличие API доказательством исправления труб.

Этап A принят: [7ed7010 — накопитель изменений ресурсной инфраструктуры](https://github.com/Igor098/astral-space/commit/7ed70108606df30112640c4ba140a8090a525d18). Ровно два файла: common/machine/lifecycle/MachineResourceChanges.java и одноимённый JUnit-класс в src/test/java. Проверены опубликованные исходники. final class, два независимых ObjectLinkedOpenHashSet<BlockPos>(4), Objects.requireNonNull с английским сообщением, immutable при добавлении, @NonNull @Unmodifiable снимки с защитной копией и порядком вставки, isEmpty, русский Javadoc, явные this, временный непотокобезопасный накопитель, без доступа к миру и сериализации. Владелец подтвердил все тесты; 11 новых тестовых методов MRC01–MRC11 проверяют контракт накопителя, включая рост коллекций, порядок, mutable позиции, неизменяемость итератора и независимость снимков/экземпляров. Ассистент тесты не запускал. Отдельный javadoc и GameTests после этого коммита не подтверждены. ID MRC пока рабочие, постоянная матрица 789 ID не менялась.

Следующий шаг B: согласовать адаптацию MachineRuntimeContext (замена Consumer<Set<BlockPos>> capabilityInvalidator на Consumer<MachineResourceChanges> resourceChangesPublisher) и MachineRuntimeParticipant (передача накопителя вместо Consumer<BlockPos>). C: Energy и Item runtime; D: общая публикация. B–D составляют взаимозависимые правки и не должны публиковаться с нарушением компилируемости; возможная разбивка требует явно согласованной совместимости. E: убрать ручные neighbor updates Coal после общей реализации, сохранив визуальные callbacks и отдельное выпадение предметов. F: целевые unit/GameTests и реальная проверка труб; затем завершить 8.5–8.6. Production-код пишет владелец, ассистент предоставляет точные контракты, алгоритмы, рекомендации по Javadoc, тесты и ревью; готовые реализации production только по запросу. Сверяться с действующим стилем и каноническими требованиями.

### Промежуточный этап B–C.1 — Energy Runtime

В [487473f](https://github.com/Igor098/astral-space/commit/487473f221326564b8d10d0ad65b3f4dca3d15d6) опубликованы ровно три согласованных класса: MachineRuntimeContext, MachineRuntimeParticipant, EnergyRuntimeParticipant. Контекст и интерфейс приняты по ревью. Energy Runtime: алгоритмы приняты по исходникам; остаются небольшие уточнения Javadoc класса и первой перегрузки synchronizeExposedEnergyPorts (не требует OPEN), удаление пробелов на пустой строке. collectEnergyPortChanges регистрирует обе категории для изменившихся мировых точек, дополнительная позиция endpoint — только capability; при фактической смене режима актуальная предоставляемая точка добавляется в neighborChanges, публикация непустого накопителя однократная и до специализированного callback. Порядок подготовки, отзыв привязок, очистка и сериализация сохранены. Промежуточная некомпилируемость feature-ветки явно допущена до адаптации Item Runtime, Machine Core и потребителей API, включая тестовые fixtures. Тесты после изменения API пока не запускались/не подтверждены. В main не вливать. Следующий шаг C.2 — симметричная адаптация ItemRuntimeParticipant, без введения общей generic-топологии и без изменения предметных маршрутов или операций. Production-код пишет владелец, ассистент предоставляет алгоритмы, Javadoc, ревью и тесты.

### Промежуточный этап C.2 — Item Runtime

В [f38fdef](https://github.com/Igor098/astral-space/commit/f38fdefe1347cc0ba39eb18143e49cabb16f9c84) опубликована адаптация ItemRuntimeParticipant и правки Javadoc EnergyRuntimeParticipant. Проверены diff и актуальные исходники обоих участников. Item Runtime принят по ревью: сбор обеих категорий изменений для изменившихся мировых точек, дополнительная capability-only позиция при замене endpoint, neighbor-only при смене режима с сохранением предоставления (в частности INPUT↔SERVICE), непустая однократная публикация после сохранения снимка до callback, сохранение lifecycle/cleanup и предметных контрактов. Устаревших обращений к capabilityInvalidator, старым сборщикам и collectChanged*PortPositions в обоих участниках нет. В Energy Javadoc остаются две небольшие правки: убрать лишний отдельный <p> после абзаца о контроллерах передачи в описании класса; перенести добавленный абзац «Не требует открытого общего runtime...» из revokeMovedEnergyEndpointBindings в двухаргументную synchronizeExposedEnergyPorts, заменив её абзац о самостоятельной публикации. Production-логика Energy не изменена данным коммитом. Исправить вместе со следующими правками. Компилируемость всей feature-ветки и тесты после изменения API пока не подтверждены. Следующий этап D — согласовать политику публикации в AbstractMachineBlockEntity для успешного открытия, поворота, штатного удаления/выгрузки, аварийного закрытия и обычных событий; отдельно проверить момент интеграции BE в мир, реентерабельность, безопасность незагруженных чанков и ошибки neighbor updates. До согласования не менять lifecycle-контракт. Не вливать в main.

### Этап D — централизованная публикация Machine Core

Правки Energy Javadoc из предыдущего checkpoint полностью устранены в 7da5752e7f3151869ec4ea9d02fa775175a685ab. В [d02ab9d](https://github.com/Igor098/astral-space/commit/d02ab9d8d5890142d3c59f2bccd5aecad7fc254a) опубликован AbstractMachineBlockEntity, принят по ревью diff и актуального исходника. Согласованная политика: при успешных onLoad и изменении ориентации инвалидация выполняется после подготовки всех участников и восстановления внешнего допуска внутри lifecycle-защиты; neighbor updates — после finally, вне защиты. При повторном onLoad, неизменной ориентации, клиентском lifecycle дополнительных публикаций нет. При штатном setRemoved/onChunkUnloaded и аварийном закрытии — только инвалидация, включая объединённые позиции подготовки/закрытия; при ошибке подготовки/согласования/инвалидации сохраняются прежние гарантии аварийной очистки, suppressed и запрет reopen после неуспешной очистки. Ошибка neighbor update не инициирует автоматический rollback/закрытие успешного runtime. Обычные события через context.resourceChangesPublisher используют publishResourceChanges: сначала invalidateCapabilities, затем notifyNeighbors только при успешной инвалидации. notifyNeighbors использует штатный ServerLevel.updateNeighborsAt(pos,serverLevel.getBlockState(pos).getBlock()), проверяет открытость runtime и идентичность владельца перед каждой позицией, пропускает незагруженные исходные позиции, накапливает ошибки; при потере владельца/закрытии прекращает обход с сохранением накопленных ошибок. По согласованию не вводить ручной обход шести соседей, очереди, специальные флаги, отдельные hooks. Требование отсутствия принудительной загрузки чанков сохраняется; поведение стандартного API на границе чанков, доступность владельца в момент onLoad и реальное подключение сторонних труб пока не подтверждены. При необходимости решать подтверждённую проблему отдельно. Для будущих multiblock политика удаления контроллера при сохранении внешних портов требует отдельного уточнения. Каноническую документацию актуализировать после верификации.

Следующий этап E: опубликованный CoalGeneratorBlockEntity уже содержит preRemoveSideEffects с очисткой/дропом остатка топлива (сохранить, добавить регрессию) и временный notifyPortConfigurationChanged, вызываемый из обоих callbacks дополнительно к notifyVisualStateChanged. Удалить временный метод и оба его вызова; визуальные callbacks оставить, актуализировать Javadoc при необходимости. Проверить компиляцию production, адаптировать тестовых потребителей старого API и расширить регрессии. Тесты после изменения общего API пока не подтверждены. Не вливать в main.

### Этап E — Coal Generator и восстановление компиляции

В [a3e9db8](https://github.com/Igor098/astral-space/commit/a3e9db844cd6057f73708f420679edda28afa548) опубликовано удаление временного notifyPortConfigurationChanged и обоих его вызовов. callbacks Coal сохраняют только notifyVisualStateChanged; preRemoveSideEffects и дроп остатка топлива сохранены. Изменён только CoalGeneratorBlockEntity, ревью принято. Владелец подтвердил успешный compileJava. Unit/GameTests и javadoc после нового API ещё не подтверждены.

Этап F.1: по ревью актуальных тестовых исходников обнаружены пять unit-классов (MachineRuntimeContextTest, AbstractMachineBlockEntityTest, EnergyRuntimeParticipantTest, ItemRuntimeParticipantTest, ItemRuntimeParticipantPersistenceTest) и два GameTest-класса (AbstractMachineRuntimeGameTests, AbstractEnergyMachineIntegrationGameTests), использующие старые сигнатуры/публикацию. Список проверить компиляцией тестов, исходники остальных тестов не менять без необходимости. Прежние capability assertions сохранять, отдельные neighbor assertions добавлять без подмены значения invalidations. Три старых unit-теста искусственно выбрасывают ошибки из Consumer<BlockPos> при close (два Energy, один Item); после замены на final MachineResourceChanges такая точка инъекции исключений исчезла. Также два Item-теста наблюдают закрытый gate внутри прежнего collector callback. Не удалять/ослаблять их молча, не добавлять production seam, mock/reflection без согласования. Согласовать перенос проверок на доступные точки наблюдения и сохранение проверок аварийной очистки на уровне координатора (существующие MC06/MC07 и прочие сценарии), сохранить идентификаторы матрицы. Затем ассистент предоставляет адаптированные тесты файлами, владелец запускает. Отдельно регрессии уведомлений, дропа и ручная проверка.

### Этап F.1 — адаптация существующих тестов завершена

В [6e370fa](https://github.com/Igor098/astral-space/commit/6e370fa5a58bce54771bf1d6444b9b041bda564b) опубликованы ровно семь согласованных тестовых классов, production не затронут. По ревью актуальных исходников и сравнению с a3e9db8: в пяти изменённых unit-классах сохранены 118 тестовых методов (2 + 23 + 36 + 39 + 18); регистрации двух GameTest-классов сохранены, старых обращений capabilityInvalidator/Consumer<BlockPos>/lifecyclePositions::add нет. По согласованию владельца тесты переписаны без искусственных seams, Mockito и reflection. Три сценария старого бросающего Consumer заменены проверками полной очистки/накопления изменений и реальных ошибок transfer sync (RuntimeException и Error) в Energy и отзыва всех Item bindings. Проверки suppressed и self-suppression остаются в Machine Core GameTests. Item gate проверяется через существующий callback физической доступности. Unit fixtures отдельно наблюдают capability/neighbor changes; это не подтверждает фактическую доставку vanilla neighbor updates. Идентификаторы матрицы сохраняются.

Владелец 2026-12-16 подтвердил успешный compileJava ранее, теперь test, compileGameTestJava, runGameTestServer и javadoc. Лог 18:55:13: All 231 required tests passed, 2.316 s. Этап F.1 закрыт. Следующий F.2: регрессионные GameTests реальных neighbor updates, отдельно общая инфраструктура Machine Core и Coal Generator (в том числе дроп остатка топлива). Использовать зарегистрированные тестовые блоки/BE и реальные серверные callbacks, без production hooks. Для сценариев открытия проверять фактическую установку владельца, отличать обычные vanilla уведомления при установке/удалении от централизованной публикации. Проверить порядок invalidation -> neighbors, общий OPEN gate, дедупликацию по мировым позициям, независимость категорий, no-op/закрытие/аварийный путь, удаление владельца во время обхода и ошибку neighbor update после успешного lifecycle. Не утверждать отсутствие загрузки соседних чанков без экспериментальной проверки. Реальное подключение сторонних труб и ручная проверка ещё не подтверждены.

### Этап F.2.1 — регрессии Machine Core завершены

В [e17a646](https://github.com/Igor098/astral-space/commit/e17a6460471291bf77a60186b93dd1fef57381ec) опубликованы MC24–MC34 в существующем AbstractMachineRuntimeGameTests. Diff проверен: production не затронут, MC01–MC23 сохранены. Зарегистрированный NeighborObserverBlock фиксирует реальные vanilla neighborChanged, фильтрует источники STONE/DIRT, отделяя их от обычных уведомлений тестового механизма; состояние наблюдателя экземплярное. MC24 проверяет автоматический onLoad установленного владельца по отдельному мировому источнику, ровно одно уведомление после открытия всех участников и доступности владельца. MC25–MC34 проверяют порядок и независимость категорий, дедупликацию и immutable позиции, rotation и снятие guard, no-op, штатное/аварийное закрытие, ошибки инвалидации, сохранение OPEN после ошибки neighbor callback (проверка цепочки причин и продолжения обхода), прекращение обхода после удаления владельца и отсутствие публикации от detached экземпляра. Владелец подтвердил 2026-12-16 19:04:59: All 242 required tests passed, 3.207 s. Этап F.2.1 закрыт. MC24 подтверждает конкретный сценарий автоматической установки, но не реальное подключение сторонних труб и не физическую выгрузку/загрузку чанков. Unit и javadoc были зелёными на F.1; повторный запуск после MC24–34 не заявлен.

Следующий F.2.2 — Coal Generator. Существующие replace_owner, nbt_round_trip_and_resume, port-mode/identity и production tests не повторять; replace_owner не проверяет фактические ItemEntity. Проверить реальные neighbor callbacks от Coal при установке (отделить vanilla placement от runtime публикации), FE disable/enable, Item INPUT/SERVICE и disable/enable, отсутствие публикации при no-op и обычных изменениях ресурсов/фронта, дроп остатка топлива с компонентами независимо от режимов портов, отсутствие возврата оплаченного топлива, отсутствие повторного дропа, сохранение топлива при close/reopen callback без физической выгрузки. При необходимости вынести observer в общий test-only support без изменения проверяемых контрактов MC24–MC34; не добавлять production seams. Точный набор и регистрации согласовать с владельцем. После регрессий — ручная проверка труб, отдельная проверка границы чанков при необходимости и актуализация canonical docs.

### Этап F.2.2 — регрессии Coal Generator завершены

В [08f03bf](https://github.com/Igor098/astral-space/commit/08f03bfe454d3a4b97087655614f9868d555b1a5) опубликованы 11 новых GameTests класса CoalGeneratorResourceChangesGameTests, его регистрация и вынос общего GameTestNeighborObserverBlock в support/world. Изменены только пять файлов gameTest, production не затронут. Проверены diff и актуальные исходники: прежние registry ID наблюдателя и фильтрация STONE/DIRT в MC24–MC34 сохранены, общая регистрация выполняется один раз. Coal-тесты проверяют установку без UPDATE_NEIGHBORS с контрольной установкой обычного блока, готовность обеих capabilities при одном уведомлении, порядок cap -> neighbor для изменения экспозиции FE/Item, только neighbor для INPUT/SERVICE, no-op/запрещённые режимы, отсутствие публикации при rollback/commit ресурсов и смене front, дроп именованного остатка независимо от режима портов, отсутствие возврата оплаченного топлива и повторного дропа, сохранение топлива при close/reopen callbacks. Дроп проверяется по сумме ItemEntity и компонентам, не по числу сущностей. Физическая выгрузка чанка не имитируется. Владелец подтвердил 2026-12-16 19:19:46: All 253 required tests passed, 4.383 s. F.2.2 принят. Повторный test/javadoc после новых регрессий ещё не подтверждён.

Ручная проверка: трубы EnergizedPower подключаются; FastPipes визуально не подключаются. Причина пока не установлена. Согласовано не менять production без доказанного нарушения контракта Astral Space. Владелец проверяет четыре сценария FastPipes: установка трубы к работающему Coal, установка Coal к трубе, смена режима порта, перезаход в мир; отдельно проверить фактическую передачу FE при отсутствии визуального соединения. По возможности сравнить с аналогичным источником FE другого мода. Результаты зафиксировать после получения. GameTests подтверждают доставку vanilla neighborChanged и готовность capabilities в проверенных сценариях, но не гарантируют совместимость с каждым сторонним модом. Не считать дефект FastPipes доказанным. Далее ручная проверка, актуализация canonical docs и подготовка ветки к слиянию.

### Ручная проверка FastPipes — уточнение

Владелец проверил: установка FastPipes рядом с работающим/неработающим Coal успешна; установка Coal рядом с существующей FastPipes не обновляет визуальное соединение; переключение порта Coal и перезаход в мир визуальное соединение не восстанавливают. Фактическая передача FE при отсутствии визуального соединения пока не проверена/не сообщена.

Проверен публичный исходный код FastPipes в ветке 1.21.11 (https://github.com/bigenergy/fastpipes/tree/8c87d36829bc910d3e3b379f70179b7d441decc3), точное соответствие установленному jar не подтверждено. PipeBlock.java:105–115 neighborChanged непосредственно вызывает scanGraph для существующей сети, не пересчитывает BlockState через getState; 368–389 getStateForPlacement и серверный updateShape вызывают getState; клиентский updateShape возвращает старое состояние. getState (404 и далее) вычисляет INV_*; EnergyPipeBlock.hasInvConnection запрашивает Energy.BLOCK у соседа. Это объясняет возможное расхождение между пересканированием транспортной сети и отображением, но не доказывает конкретный дефект jar или отсутствие пересчёта в других путях. Следующий диагностический шаг: проверить передачу FE в визуально неподключённой конфигурации и отдельно инициировать обычное shape update соседним блоком, не переустанавливая трубу; при необходимости сравнить с другим FE-источником. Production Astral Space пока не менять, FastPipes-специфичный обход не добавлять. 253/253 GameTests и работа EnergizedPower подтверждены ранее.

### Ручная проверка FastPipes — локализация визуальной проблемы

Владелец подтвердил два дополнительных эксперимента: предметы передаются при визуально отсутствующем соединении; установка сундука восстанавливает визуальное соединение. Это подтверждает работоспособность предметного транспорта в проверенной конфигурации и зависимость визуализации от дополнительного обновления соседнего блока. Не переносить результат на фактическую передачу FE без отдельной проверки. Дополнительно проверен ItemPipeBlock.java:77–101 в публичной ветке FastPipes 1.21.11, commit 8c87d36829bc910d3e3b379f70179b7d441decc3: hasInvConnection учитывает disconnect/attachment и запрашивает Item.BLOCK у соседа; комментарии 81–86 описывают временную реализацию отображения attachments вследствие незавершённой адаптации модели к 1.21.11. В сочетании с PipeBlock.neighborChanged (scanGraph) и updateShape (getState) наблюдения поддерживают гипотезу устаревшего визуального BlockState, не доказывая точную первопричину в установленном jar. Классификация: известная визуальная проблема совместимости FastPipes, не блокирующая миграцию Coal; production workaround не требуется по имеющимся результатам. Повторный test/javadoc после F.2.2 ещё не заявлен. Перед финальным завершением ручной проверки подтвердить исправления дропа и подключения в текущей сборке, если не подтверждены ранее, затем актуализировать каноническую документацию и матрицу покрытия.

## Итоговая контрольная точка — 2026-12-17

**Production-миграция Coal и итоговая регрессия завершены. Документация актуализирована; остаются ревью этой контрольной точки, отдельная очистка рабочих материалов, описание PR и слияние владельцем.**

В [0f30aa3](https://github.com/Igor098/astral-space/commit/0f30aa3c87e3b972faa1090645324b3028262062) исправлены две строки Javadoc MachinePortDataCodec.encodeEnergy(): INPUT=1, OUTPUT=2. Diff сверён, тело метода и остальные исходники не менялись. Владелец подтвердил успешное выполнение `./gradlew clean build javadoc runGameTestServer` после исправления. Новый численный лог, длительность и полный счётчик JUnit не представлены; точный локальный SHA запуска отдельно не зафиксирован. Последний численно подтверждённый серверный результат — 253/253 (4.383 s, 08f03bf); состав тестов после этой ревизии не менялся. Ассистент Gradle и Minecraft не запускал.

### Завершённые работы

- Coal переведён на общие Machine Core, EnergyRuntimeParticipant, ItemRuntimeParticipant, AbstractGeneratorBlockEntity и FuelCycleGenerationProcess; действующий баланс 40 000 FE / 40 FE/t / 80 FE/t.
- Реализованы отдельные ресурсные режимы, NBT, меню, общие сетевые запросы, общая динамическая модель и GUI v3. Lava использует общую сеть и визуализацию, но сохраняет собственную серверную реализацию.
- Централизованная публикация MachineResourceChanges с независимыми capability/neighbor категориями, порядком и обработкой ошибок. Coal возвращает неиспользованный остаток топлива при разрушении; оплаченный цикл не возвращается.
- Регрессия: 190 исходных + 41 Coal + 11 Machine Core + 11 Coal resource changes/drop = 253 обязательных GameTests. Итоговый clean build, javadoc и runGameTestServer подтверждены.
- Постоянные документы синхронизированы с реализацией; завершённые подсистемы не ссылаются на конкретных владельцев и временные источники заимствований, общие ADR отделены от интеграций. План отражает текущие и будущие задачи, реестр — открытые решения, манифест — краткие поставки и источники.

### Финальный аудит документации

Ревизия [9a186c7](https://github.com/Igor098/astral-space/commit/9a186c72ad4e8f094ff38d791f7e337cf8e8c51c): проверены 66 постоянных Markdown-файлов (без docs/_work), 1457 относительных inline-ссылок и 269 обращений к якорям по дереву Git, заголовкам и явным id; отсутствующих целей в этой области не обнаружено. Проверка статическая, внешние URL и браузерный рендер не проверялись. Все 30 AS-MACHINE ADR присутствуют; даты пяти изменённых ADR совпадают с исходными, остальные не менялись. 789 уникальных ID требований (39 CG) совпадают по составу и порядку с 08f03bf. На ревизии аудита серия после 08f03bf затронула 34 Markdown-файла, без изменений production, тестов, ресурсов, лицензий и сборки. Последующее исправление Javadoc подтверждено отдельно. Финальные редакционные изменения статуса регрессии не изменяют требования.

### Сохранённые ограничения

- Полный CG-N-05 не закрыт: начальная реальная проекция 32768 FE, 40000 FE и Integer.MAX_VALUE проверена; последующее сетевое обновление полного int и передача сырого -1 отдельно не доказаны.
- Физическая выгрузка/загрузка чанков, полный дисковый round-trip каждого атрибута, многоклиентность, точные dirty/visual callbacks, крайние значения FuelValues и прочие остатки карты 39 CG-требований сохраняются в матрице. Успешная сборка не является доказательством этих сценариев.
- FastPipes: визуальное соединение может не обновиться при установке генератора рядом с трубой; предметы передаются, дополнительное обновление соседнего блока восстанавливает изображение. Точная первопричина и FE-передача в этой конфигурации не подтверждены. Специальный обход не согласован; совместимость EnergizedPower подтверждена в проверенных сценариях.
- Не начинать повторную миграцию Coal, редизайн или пересогласование реализованных контрактов.

### Точка продолжения

1. Ревью итогового checkpoint. Закрепить его неизменяемой ревизией в манифесте и проверить ссылки на рабочий каталог перед отдельным cleanup. Не удалять рабочие материалы до принятия.
2. Подготовить PR в Markdown и провести финальное ревью ветки; слияние выполняет владелец.
3. После слияния начать отдельную ветку Fluid-runtime. Сначала сверить действующие Fluid-компоненты и целевой контракт, согласовать точный API, тестовые требования и последовательность небольших компилируемых коммитов. Затем реализовать самостоятельный участник, физические привязки и публикацию, после чего мигрировать серверный контур Lava. Не удалять EnergyTransferCoordinator/EnergyPushTransferOld до переноса потребителей.
4. Production пишет владелец; ассистент готовит конкретные шаги, Javadoc, тесты, ревью и docs. Сохранить действующий стиль кода, независимость подсистем, русскоязычный Javadoc и стабильные идентификаторы матрицы. Не вводить Mockito, reflection или production test seams без согласования.

Каноническая точка продолжения: [план](../../architecture/machines/implementation-plan.md#следующее-направление--fluid-runtime-и-lava), [открытые вопросы](../../architecture/machines/open-questions.md#fluid-runtime-и-серверная-миграция-lava), [Fluid](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime), [матрица](../../architecture/machines/test-matrix.md).

### Дополнение к итоговой контрольной точке — плавность анимации топки

В [dbb4f6f](https://github.com/Igor098/astral-space/commit/dbb4f6fab0d14e8e45c82a6e306730cf897a7b7e) изменена только константа COMBUSTION_FRAME_TICKS в CoalGeneratorScreen: 4 → 1. Сохранены 16 существующих текстур, выбор кадра по gameTime и условие frontState != OFF. При 20 TPS частота выросла с 5 до 20 кадров/с, цикл сократился с 3,2 до 0,8 с. Владелец подтвердил улучшение в игре. Lava, текстуры, серверный runtime, API и тесты не изменены. Дополнительная интерполяция не требуется. [Спецификация Coal](../../architecture/machines/generators/coal-generator-mk1.md#gui-статусы-и-3d-превью) и матрица актуализированы. Первый итоговый clean build/javadoc/GameTests от 2026-12-17 относится к ревизии до этой правки. 2026-12-17 владелец подтвердил успешную повторную полную регрессию (`./gradlew clean build javadoc runGameTestServer`) после изменения анимации и актуализации документации в [882f575](https://github.com/Igor098/astral-space/commit/882f575d7bd6101ff4bd8809b0104e3548e56593). Последний численно подтверждённый результат остаётся 253/253 (4.383 s, 08f03bf); новый численный лог, длительность, общий счётчик JUnit и точный локальный SHA запуска отдельно не представлены. GitHub Actions Build на 882f575 также успешен. Ассистент Gradle и Minecraft не запускал. Повторная регрессия завершена; после ревью окончательного checkpoint закрепить его ревизию в манифесте, выполнить отдельный cleanup и подготовить PR.
