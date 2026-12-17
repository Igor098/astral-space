# Fluid Runtime — рабочий план

**Статус:** F.1 и F.2 приняты, следующий блок F.3; точные API последующих блоков уточняются перед реализацией. Не альтернативная спецификация.

## Результат аудита существующих типов

Сверены все 14 production-типов common.fluid, выборочные Item-аналоги, сборка Fluid и NBT в Lava, состав тестовых файлов и FluidPortConfigurationTest. Полный аудит всех тестов и исходника NeoForge deserialize пока не выполнен. Контракт: [Fluid](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime).

| Область | Решение |
|---|---|
| FluidPortId, FluidTankId, FluidPortMode, FluidTankRole, FluidTankDefinition | Сохранить; BIDIRECTIONAL — роль бака, не режим порта |
| FluidPortPolicy, FixedFluidPortPolicy, ConfigurableFluidPortPolicy | Семантика совпадает с Item; не переписывать |
| FluidPortConfiguration | Адресный Consumer<FluidPortId> после записи, no-op и тихий restoreModes — реализовано в F.1 |
| FluidPortRule, FluidPortRules, FluidPortPolicyFactory | Реализовано в F.1: FIXED ровно один режим, CONFIGURABLE минимум два; обязательность DISABLED остаётся задачей сборки runtime |
| FluidPortRoute | Сохранить списки и порядок |
| FluidPortRouting/Validator | Реализовано в F.2: rules, соответствие ID, уникальность внутри списка, полнота/пустота маршрута по разрешённому режиму. Роли и допустимость повторов между списками сохранены |
| FluidPortHandler | Сохранить стабильные индексы, живую policy, тот же TransactionContext, чтения независимо от режима; проверить регрессии |
| MachineFluidStorage | Уточнить фиксированный размер и тихое восстановление fluid_storage.stacks на основании NeoForge API; не копировать Item-специфичные методы |
| FluidPortPoint, FluidPortTopology, FluidEndpointHandler | Добавить по Item, использовать WorldPortPoint, не вводить generic |
| FluidRuntimeParticipant | Самостоятельная сборка, lifecycle, bindings/snapshot, тихий NBT, общая публикация; не менять контракты Energy/Item |

## Предлагаемая последовательность компилируемых блоков

1. **Правила, конфигурация и фабрика — выполнено (F.1).** Новые FluidPortRule/Rules/PolicyFactory, адресный callback конфигурации, существующий Lava callback адаптировать лямбдой без смены поведения; тесты новых классов по Item, адаптировать FluidPortConfigurationTest и остальные вызовы конструктора (поиск по всему src). Проверить точный ID, порядок записи/callback, no-op, restore, FIXED/CONFIGURABLE, защитные копии и ошибки. Не вводить обязательность DISABLED раньше соответствующей границы runtime.
2. **Маршрутизация — выполнено (F.2).** Сверить API ItemPortRouting; правила и маршруты должны иметь одинаковые ID, допустимые активные режимы — непустой маршрут, запрещённые — пустой. Сохранить жидкостные роли. Адаптировать действующего Lava и тестовые fixtures в том же компилируемом блоке. Режимы Lava: INPUT/SERVICE/DISABLED, RIGHT по умолчанию INPUT; баланс и runtime прежние.
3. **Хранилище и логические handlers.** Проверить NeoForge deserialize, фиксированный размер, фильтрацию/ёмкость и тихую загрузку; проверить сохранение формата и транзакционные регрессии, определить конкретную реализацию до написания кода.
4. **Физические точки, топология, endpoint.** Геометрия и отзыв по Item; ResourceHandler<FluidResource>, FluidResource.EMPTY, повторное разрешение/временная недоступность, окончательный отзыв, тесты. 
5. **FluidRuntimeParticipant.** Согласовать точный API, сборку, состояния и NBT; интегрировать MachineResourceChanges, проверить композицию с Energy/Item. Unit и реальные GameTests, матрица новых требований и сохранение прежних ID. Точные пакеты/регистрации и границы коммитов уточнить после предыдущих блоков.
6. **Регрессия и документация.** Сохранить 253 обязательных baseline GameTests, добавить новые сценарии без дублей; полная сборка/Javadoc, актуализация по факту. Серверная миграция Lava — последующий блок; точное разделение веток уточняется отдельно. Старый FE/Fluid код не удалять до переноса потребителей.

## Следующий блок — F.3

Проверить фактическое наследование FluidStacksResourceHandler в NeoForge 21.11.45: codec, VALUE_IO_KEY, тип stacks, setStacks и отсутствие уведомлений при восстановлении. Сохранить фиксированное число резервуаров, формат fluid_storage.stacks, защитные копии, строгое декодирование без частичного принятия и no-op с предупреждением при несовместимых данных; не вводить автоматическое обрезание, фильтрацию при загрузке или резервирование NBT. Согласовать точный код после проверки исходников зависимости. Сопоставить тесты MachineFluidStorage и логического FluidPortHandler, сохранить все действующие сценарии и транзакционную семантику. Разделить тихую десериализацию содержимого и обработку внешней NBT-секции владельцем (последняя относится к интеграции runtime/Lava).
