# Прогресс

База: `3baaed25df267ea6067478accf1860a938a5450f`. PR #15 слит. Machine Core и FE-runtime реализованы; последняя точная регрессия до документационного cleanup — 168/168 GameTest, 2.311 s (2026-12-05), clean build пройден. Источник: [матрица](../../architecture/machines/test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05). Проектирование 10.1.6.A — 10/10; исторические счётчики этапов не пересчитывать.

| Блок | Статус |
|---|---|
| 1.1. ItemPortId и ItemPortMode | Завершён |
| 1.2. ItemPortRule и ItemPortRules | Завершён |
| 1.3. Политики и конфигурация | Завершён |
| 1.4. ItemPortPolicyFactory | Завершён |
| 2.1. Определения слотов | Завершён |
| 2.2. MachineItemStorage | Завершён |
| 3. Routing | Завершён |
| 4. ItemPortHandler | Завершён |
| 5. Топология | Завершён |
| 6. ItemEndpointHandler | Завершён |
| 7. ItemRuntimeParticipant | Завершён |
| 8. Persistence | Следующий шаг |
| 9. Energy + Item Integration | Ожидает |
| 10. Аудит, регрессия и документация | Ожидает |

## Начальный checkpoint — 2026-12-05

Ветка выделена для полной самостоятельной Item-подсистемы. Core, Storage, Routing и Runtime больше не разделяются на отдельные ветки; миграции конкретных генераторов остаются за пределами ветки. Согласованные API и матрица не менялись. Новая Java-реализация и тесты ещё не добавлены, отдельный прогон для этой ветки не выполнялся.

Первый тематический production-коммит: ItemPortId и ItemPortMode в common/item/port. Канонический [контракт](../../architecture/machines/resources/item/item-port-system.md#itemportid-и-itemportmode); группы ID (12) и MODE (7). После публикации — статическое ревью, тесты, затем правила портов.

MR-G предыдущей ветки использует ProbeParticipant, не production Item. Реальная композиция Energy+Item, IRP-22/29, ITOP-02, MCTX-08 остаётся задачей интеграционного блока. Реальная клиентская интеграция, удалённые хэтчи и физическая выгрузка/дисковый reload не считаются автоматически проверенными.

## Checkpoint Item Core — 2026-12-05

Блок 1 (1.1–1.4) завершён: реализованы и статически проверены все девять компонентов `common/item/port`. Согласованные контракты A.4 и ADR 030 сохранены. Ревизия с реализацией и всеми тестами: [0e01412](https://github.com/Igor098/astral-space/commit/0e01412bb2f24394bceb6ca5bad529bc65d8510f).

| Блок | Production-коммит | Группы матрицы | Требований | Методов JUnit |
|---|---|---|---:|---:|
| 1.1 | [d18a1ff](https://github.com/Igor098/astral-space/commit/d18a1fffc51396eeef11773b4401ed3c3e1b0a2c) | ID, MODE | 19 | 17 |
| 1.2 | [9a949d8](https://github.com/Igor098/astral-space/commit/9a949d810f31cc63400bd27eae35e0ea4948b79e) | RULE, RULES | 47 | 46 |
| 1.3 | [713d0da](https://github.com/Igor098/astral-space/commit/713d0da0b07898d861b01fb7409ff9b6c7f9ee96) | POLICY, CONFIG, FIXED, CPOL | 99 | 72 |
| 1.4 | [83be824](https://github.com/Igor098/astral-space/commit/83be824748220b0f5f58bd3a362faaf604fc87ae) | FACTORY | 31 | 28 |
| Итого | | A.4.7 | 196 | 163 |

Все девять тестовых классов присутствуют в удалённой ветке; 163 метода с `@Test` пересчитаны по указанной ревизии. Успешный локальный прогон всех тестов подтверждён владельцем после завершения фабрики. Сценарии A.4.7 сопоставлены с тестами; 196 требований не являются числом тестовых методов. Точный лог, длительность и общее количество тестов полной регрессии не предоставлены. Новый GameTest-прогон и полный clean build отдельно не подтверждены; обязательная итоговая регрессия ветки остаётся в блоке 10.

В коммите 1.3 также унифицировано форматирование четырёх существующих Fluid-классов без изменения их поведения. Миграция Fluid-runtime не выполнялась. Постоянные спецификации и матрица на этом checkpoint не изменены; актуализация остаётся в блоке 10.

### Переход к 2.1. Определения слотов

Реализовать одним тематическим production-коммитом `ItemSlotId`, `ItemSlotRole`, `ItemSlotDefinition` в `common/item/storage`. Источник: [контракт хранилища](../../architecture/machines/resources/item/item-storage-system.md). Аналоги: FluidTankId, FluidTankRole, FluidTankDefinition и ItemPortId. Роли только INPUT/OUTPUT, вместимость — положительный int, предикат acceptedItem сохраняется без вызова. Проверки ISID (6), ISROLE (1), ISDEF (7): всего 14 требований. Затем 2.2 — MachineItemStorage. Следующий крупный checkpoint — после завершения Item Storage.

## Checkpoint Item Storage — 2026-12-05

Блок 2 (2.1–2.2) завершён. Реализованы определения слотов, MachineItemStorage и строгая обёртка кодека. Ревизия с реализацией, исправлением и тестами: [5016b1b](https://github.com/Igor098/astral-space/commit/5016b1bd34eea367a15bd089f5037a3a053649cd).

| Компонент | Production-коммит | Тестовый коммит | Методов JUnit |
|---|---|---|---:|
| ItemSlotId, ItemSlotRole, ItemSlotDefinition | [40a7d89](https://github.com/Igor098/astral-space/commit/40a7d89fb90d9e9a2332733aec5ccd49ac095a47) | [2ab553e](https://github.com/Igor098/astral-space/commit/2ab553e27a54e2b6dda95ad638bda14d01793de4) | 21 |
| MachineItemStorageTest | [eba29e4](https://github.com/Igor098/astral-space/commit/eba29e44e31be0d3a4b37c8b63194548a1d5ef7f) | [e6c9bf3](https://github.com/Igor098/astral-space/commit/e6c9bf3dd4dd6c6efbd0bbaee709ac73423b4940) | 47 |
| MachineItemStoragePersistenceTest | eba29e4, 3ce2a09 | e6c9bf3 | 11 |
| StrictCodecsTest | [3ce2a09](https://github.com/Igor098/astral-space/commit/3ce2a09b70b0978957a2b04045d76bc3dac83175) | [5016b1b](https://github.com/Igor098/astral-space/commit/5016b1bd34eea367a15bd089f5037a3a053649cd) | 9 |
| Итого блок 2 и вспомогательный компонент | | | 88 |

По удалённым исходникам пересчитаны методы с @Test: 21 для определений, 58 для хранилища и восстановления, 9 для StrictCodecs; параметризованных тестов в этих шести классах нет. Вместе с Item Core — 242 метода предметной подсистемы и 9 общих тестов StrictCodecs, итого 251 метод. Это не число всей регрессии проекта.

Группы матрицы: ISID (6), ISROLE (1), ISDEF (7), IST (56) — всего 70 требований; применимые сценарии INBT-01–06 и часть INBT-08 проверяются отдельно. Тексты WARN не перехватываются тестами; владение непосредственно декодированными стаками проверено статически (копирование каждого стака), независимость восстановленных хранилищ проверяется тестами. Полный INBT-07–15, включая оставшуюся часть INBT-08 и интеграцию владельца, остаётся последующим блокам; не считать их закрытыми только по тестам storage.

**Исправление частичного декодирования.** Первичный прогон MachineItemStoragePersistenceTest выявил ошибку shouldRejectPartialDecodeEvenIfRemainingValidEntriesMatchExpectedSize: ValueInput.read с обычным списочным кодеком принял частичный результат, размер которого совпал с ожидаемым, заменив исходный ресурс с компонентом и количеством 7 ресурсом без компонента и количеством 12. В [3ce2a09](https://github.com/Igor098/astral-space/commit/3ce2a09b70b0978957a2b04045d76bc3dac83175) введён общий технический компонент common/serialization/StrictCodecs.rejectPartial(Codec<A>): mapResult удаляет частичный результат ошибки декодирования, сохраняя сообщение и lifecycle; кодирование не изменяет. MachineItemStorage читает через обёртку унаследованного кодека, не использует deprecated lookup(), сохраняет прежний формат NBT и согласованный API. Регрессионный тест не ослаблялся. После исправления успешный локальный прогон подтверждён владельцем; после добавления Javadoc и тестов StrictCodecs также получено подтверждение успешного результата и публикации. Точные команды последнего прогона, полный лог, длительность и число выполненных тестов не предоставлены. Полный clean build и новый GameTest-прогон отдельно не подтверждены.

В 40a7d89 и eba29e4 присутствует унификация форматирования существующих Fluid-классов, в том числе аннотация NonNull параметра callback; алгоритмы Fluid не изменены. StrictCodecs — согласованное техническое дополнение для исполнения существующего контракта, не изменение формата или публичного API хранилища. Постоянные спецификации и матрица не изменены; актуализировать в блоке 10, включая строгое декодирование и фактическое покрытие.

### Переход к 3. Routing

Реализовать ItemPortRoute, ItemPortRouting и ItemPortRoutingValidator по [согласованному контракту](../../architecture/machines/resources/item/item-port-system.md#itemportroute), сверив действующие Fluid-аналоги. Проверки IRT (23). Затем ItemPortHandler. Следующий крупный checkpoint — после завершения самостоятельного блока маршрутизации и логического обработчика.

## Checkpoint Item Routing и ItemPortHandler — 2026-12-05

Блоки 3–4 завершены. Реализованы ItemPortRoute, ItemPortRouting, ItemPortRoutingValidator и ItemPortHandler согласно ADR 030. Ревизия с реализацией и тестами: [329841b](https://github.com/Igor098/astral-space/commit/329841b8ad46b2acee7799c1b74475f269972a08).

| Блок | Production-коммит | Тестовый коммит | Группа матрицы | Требований | Методов JUnit |
|---|---|---|---|---:|---:|
| 3 | [8956e35](https://github.com/Igor098/astral-space/commit/8956e35898b7c2e7c52246c0dc84e6b9252526ce) | [b3cea53](https://github.com/Igor098/astral-space/commit/b3cea53ae717e92b6f7b95ce815b99b50f53167f) | IRT | 23 | 49 |
| 4 | [94600f0](https://github.com/Igor098/astral-space/commit/94600f0c9d28273457f559b1da7095886b0c0267) | [329841b](https://github.com/Igor098/astral-space/commit/329841b8ad46b2acee7799c1b74475f269972a08) | IPH | 24 | 25 |
| Итого | | | | 47 | 74 |

По опубликованным исходникам пересчитаны методы @Test: ItemPortRouteTest — 11, ItemPortRoutingTest — 11, ItemPortRoutingValidatorTest — 27, ItemPortHandlerTest — 25. Успешные локальные прогоны подтверждены владельцем после каждого блока. Всего с предыдущими checkpoint — 316 методов предметной подсистемы и 9 общих тестов StrictCodecs, итого 325 методов, не число тестов всей регрессии проекта. Точные команды и полный лог последнего прогона, длительность и число выполненных тестов не предоставлены. Новый GameTest и clean build отдельно не подтверждены.

Маршрутизация сохраняет неизменяемые списки и проверенную карту; валидатор проверяет соответствие определениям слотов и всем разрешённым режимам, но не динамические права или топологию. ItemPortHandler формирует стабильное объединение слотов INPUT/OUTPUT/SERVICE, разрешает индексы по ID, делегирует чтения напрямую, проверяет доступность и запрашивает режим один раз на положительную индексную операцию. Агрегатные методы унаследованы от ResourceHandler. Тесты используют реальное хранилище, политики и транзакции NeoForge; передача исходного TransactionContext подтверждается статическим ревью и наблюдаемым транзакционным поведением, без перехвата вызовов делегата. Отсутствие прямых чтений содержимого в конструкторе и отсутствие зависимостей от физической топологии проверяются также статически. Сценарии IRT-22 и IPH-24 моделируют согласованную конфигурацию Coal, не являются интеграционными тестами production Coal Generator. Его миграция остаётся за пределами ветки.

В production-коммитах 8956e35 и 94600f0 присутствуют только изменения форматирования FluidPortRoute, FluidPortRouting и FluidPortHandler помимо новых Item-классов. Поведение Fluid не изменено; унификация его runtime остаётся отдельной задачей. Постоянные спецификации и матрица не менялись.

### Переход к 5. Топология

Реализовать ItemPortPoint и ItemPortTopology на основе действующей энергетической топологии и общего WorldPortPoint по согласованному контракту Item. Проверки ITOP (10); интеграционные сценарии с реальным участником и владельцем остаются последующим блокам. Затем блок 6 — ItemEndpointHandler.

## Checkpoint Item Topology и ItemEndpointHandler — 2026-12-07

Блоки 5–6 завершены: ItemPortPoint, ItemPortTopology и ItemEndpointHandler реализованы согласно согласованному контракту. Используется общий WorldPortPoint из common.machine. Ревизия с реализацией и тестами: [081f7c9](https://github.com/Igor098/astral-space/commit/081f7c9eb6db9cf2c290862e015db714612769b9).

| Блок | Production-коммит | Тестовый коммит | Группа матрицы | Требований | Новых методов JUnit |
|---|---|---|---|---:|---:|
| 5 | [ff44644](https://github.com/Igor098/astral-space/commit/ff44644afe27ef844a04e4011eaeba6a0388f4b6) | [05e54ba](https://github.com/Igor098/astral-space/commit/05e54ba35d58f3a9d14832110627e0f6e8029268) | ITOP | 10 | 33 |
| 6 | [e39cc65](https://github.com/Igor098/astral-space/commit/e39cc651ae6ea2ecc4bf20d3f536168bb00605b3) | [081f7c9](https://github.com/Igor098/astral-space/commit/081f7c9eb6db9cf2c290862e015db714612769b9) | IEH | 10 | 23 |
| Итого | | | | 20 | 56 |

По опубликованным исходникам пересчитаны методы @Test: ItemPortPointTest — 10, ItemPortTopologyTest — 23, ItemEndpointHandlerTest — 23. Успешные локальные прогоны подтверждены владельцем после каждого блока. Всего с предыдущими checkpoint — 372 метода предметной подсистемы и 9 общих тестов StrictCodecs, итого 381 метод. Это не число всей регрессии проекта. Точные команды, полный лог, длительность и число выполненных тестов последнего прогона не предоставлены. Новый GameTest и clean build отдельно не подтверждены.

ITOP-03–09 представлены новыми тестами, включая 24 комбинации направлений, защитное копирование, прямой/обратный поиск и независимость преобразований от предыдущих origin/facing. ITOP-01 представлен существующим WorldPortPointTest, ITOP-10 — существующими Energy-тестами и регрессией потребителей, которую необходимо подтвердить при завершении ветки. ITOP-02 частично представлен проверкой совпадающей геометрии и независимых идентификаторов Energy и Item; независимость настроек и реальных контуров остаётся блоку 9.

IEH-01–10 представлены тестами физической обёртки. RecordingHandler позволяет проверять точные аргументы, идентичность TransactionContext, отсутствие делегирования при отказе, повторную проверку validity в агрегатных операциях и проброс исключений. Транзакционные сценарии используют реальный ItemPortHandler и MachineItemStorage. Необратимый отзыв конкретной физической привязки, сопоставление её с владельцем и актуальной топологией относятся к ItemRuntimeParticipant, а не к самостоятельной обёртке. Реальные capability-кеши и композиция с FE остаются интеграционному блоку.

Production-коммиты блоков 5–6 содержат только новые Item-классы. Постоянные спецификации, матрица и Energy/Fluid не изменены.

### Следующий шаг — 7. ItemRuntimeParticipant

Реализовать самостоятельный участник жизненного цикла в common.item.runtime по [согласованному контракту](../../architecture/machines/resources/item/item-port-system.md#сборка-владельца-и-item-runtime), сверяя действующие EnergyRuntimeParticipant, MachineRuntimeContext и MachineRuntimeParticipant. Сборка зависимостей, prepared/ready, логические обработчики, физические привязки, snapshot предоставления и collector событий; проверки IRP (29) с учётом последующих Persistence и Integration. Не переносить обязанности владельца Coal, не вводить bindOperations или generic runtime. Persistence — блок 8; реальная композиция Energy + Item — блок 9.

## Checkpoint ItemRuntimeParticipant — 2026-12-08

Блок 7 завершён в части самостоятельного runtime без Persistence и реальной интеграции владельца. Production-коммит: [7e4de94](https://github.com/Igor098/astral-space/commit/7e4de9472982ca051e6d48601193384d36fd6e98). Тестовый коммит: [7168852](https://github.com/Igor098/astral-space/commit/7168852c98227109a00a7db1adf716d6ab13576d). ItemRuntimeParticipantTest содержит 39 методов @Test; успешный локальный прогон подтверждён владельцем. Всего с предыдущими checkpoint — 411 методов предметной подсистемы и 9 общих тестов StrictCodecs, итого 420 методов, не число полной регрессии. Завершены 11 из 14 строк плана. Точный лог, длительность и число тестов полного прогона не предоставлены. Новый GameTest и clean build отдельно не подтверждены.

Самостоятельный участник собирает storage, routing, policy/configuration и постоянные логические обработчики; разделяет prepared и ready, управляет физическими привязками и отдельным snapshot предоставления. Проверены сценарии IRP-01–20 и IRP-23–27 на уровне самостоятельного участника с управляемым MachineRuntimeContext: выдача и действительность удерживаемых ссылок, смена режима и доступности, явная замена, поворот, закрытие с накоплением исключений, транзакции, порядок callbacks и ошибки согласования/публикации. Внутренние инварианты сборки и отсутствие зависимостей от FE также проверены статически. Реальная регистрация и внешний gate владельца, capability cache, отсутствие force-load в конкретных предикатах, композиция двух контуров и регрессия общего lifecycle не считаются закрытыми этими тестами. IRP-21/22/28/29 и интеграционные части IRP-04/06/11/18/20 остаются блоку 9 и итоговой регрессии; не считать все 29 требований полностью закрытыми. В production-коммите также добавлен квалификатор this перед существующим вызовом isEnergyPortExposed в EnergyRuntimeParticipant; поведение FE не изменено. Постоянные спецификации и матрица не менялись.

### Переход к 8. Persistence

Добавить ITEM_STORAGE_KEY, ITEM_PORTS_KEY, публичные save(ValueOutput) и load(ValueInput), приватные saveItemStorage/loadItemStorage/saveItemPorts/loadItemPorts в ItemRuntimeParticipant по [согласованному формату](../../architecture/machines/core/persistence-and-networking.md#сохранение-предметного-контура), сверяя действующие saveEnergyPorts/loadEnergyPorts и их вспомогательные методы. CONFIGURABLE сохраняет snapshot по ID и name(); FIXED и пустая конфигурация не пишут секцию. Загрузка формирует полную карту defaults заново, читает raw Tag через ExtraCodecs.NBT, строго различает отсутствие и повреждение секции/записи, восстанавливает одним тихим restoreModes. Существующую merge-семантику restoreModes не менять. MachineItemStorage.serialize/deserialize уже реализованы и проверены в блоке 2. Участник владеет общим item_storage и делегирует содержимое хранилищу; выбор ключа не является обязанностью Coal. Подключение save/load участника к saveAdditional/loadAdditional Coal остаётся миграции владельца. Проверить применимые INBT, не закрывать сценарии реального владельца преждевременно. Затем блок 9 — Energy + Item Integration.

### Уточнение NBT-контракта — 2026-12-08

Согласовано единообразие с Energy: публичные save/load всего Item-контура, общий item_storage вместо ранее запланированного fuel_inventory, item_ports без изменения формата. Порядок: содержимое, затем режимы. Правила обработки отсутствующих/повреждённых данных и тихого восстановления не изменены. Уточнены ADR 030, тематические контракты, матрица (ID и число требований сохранены) и рабочий план. Production Java, FE/Fluid, старый действующий формат Coal и его миграция не затронуты.
