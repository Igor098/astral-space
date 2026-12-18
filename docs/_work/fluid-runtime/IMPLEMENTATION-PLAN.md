# Fluid Runtime — рабочий план

**Статус:** F.1–F.3 приняты, следующий блок F.4; точные API последующих блоков уточняются перед реализацией. Не альтернативная спецификация.

## Результат аудита существующих типов

Сверены все 14 production-типов common.fluid, выборочные Item-аналоги, сборка Fluid и NBT в Lava, состав тестовых файлов и FluidPortConfigurationTest. В F.3 дополнительно сверены фрагменты исходника NeoForge FluidStacksResourceHandler/StacksResourceHandler, предоставленные владельцем, и контрактные тесты хранения. Полный аудит всех тестов не выполнялся. Контракт: [Fluid](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime).

| Область | Решение |
|---|---|
| FluidPortId, FluidTankId, FluidPortMode, FluidTankRole, FluidTankDefinition | Сохранить; BIDIRECTIONAL — роль бака, не режим порта |
| FluidPortPolicy, FixedFluidPortPolicy, ConfigurableFluidPortPolicy | Семантика совпадает с Item; не переписывать |
| FluidPortConfiguration | Адресный Consumer<FluidPortId> после записи, no-op и тихий restoreModes — реализовано в F.1 |
| FluidPortRule, FluidPortRules, FluidPortPolicyFactory | Реализовано в F.1: FIXED ровно один режим, CONFIGURABLE минимум два; обязательность DISABLED остаётся задачей сборки runtime |
| FluidPortRoute | Сохранить списки и порядок |
| FluidPortRouting/Validator | Реализовано в F.2: rules, соответствие ID, уникальность внутри списка, полнота/пустота маршрута по разрешённому режиму. Роли и допустимость повторов между списками сохранены |
| FluidPortHandler | Сохранены стабильные индексы, живая policy, тот же TransactionContext, чтения независимо от режима; 48 прежних тестов не изменены |
| MachineFluidStorage | Реализовано в F.3: фиксированный размер, защитные снимки, строгое тихое восстановление fluid_storage.stacks без фильтрации, обрезания или резервирования |
| FluidPortPoint, FluidPortTopology, FluidEndpointHandler | Добавить по Item, использовать WorldPortPoint, не вводить generic |
| FluidRuntimeParticipant | Самостоятельная сборка, lifecycle, bindings/snapshot, тихий NBT, общая публикация; не менять контракты Energy/Item |

## Предлагаемая последовательность компилируемых блоков

1. **Правила, конфигурация и фабрика — выполнено (F.1).** Новые FluidPortRule/Rules/PolicyFactory, адресный callback конфигурации, существующий Lava callback адаптировать лямбдой без смены поведения; тесты новых классов по Item, адаптировать FluidPortConfigurationTest и остальные вызовы конструктора (поиск по всему src). Проверить точный ID, порядок записи/callback, no-op, restore, FIXED/CONFIGURABLE, защитные копии и ошибки. Не вводить обязательность DISABLED раньше соответствующей границы runtime.
2. **Маршрутизация — выполнено (F.2).** Сверить API ItemPortRouting; правила и маршруты должны иметь одинаковые ID, допустимые активные режимы — непустой маршрут, запрещённые — пустой. Сохранить жидкостные роли. Адаптировать действующего Lava и тестовые fixtures в том же компилируемом блоке. Режимы Lava: INPUT/SERVICE/DISABLED, RIGHT по умолчанию INPUT; баланс и runtime прежние.
3. **Хранилище и логические handlers — выполнено (F.3).** MachineFluidStorage final, фиксированный размер, независимый copyToList, isValid с проверкой индекса и непустого ресурса, строгое тихое deserialize с применением только корректного списка заданного размера. Формат и транзакционный контракт сохранены; 19 новых тестов, логический handler без изменений.
4. **Физические точки, топология, endpoint (F.4).** Геометрия и отзыв по Item; ResourceHandler<FluidResource>, FluidResource.EMPTY, повторное разрешение/временная недоступность, окончательный отзыв, тесты. 
5. **FluidRuntimeParticipant.** Согласовать точный API, сборку, состояния и NBT; интегрировать MachineResourceChanges, проверить композицию с Energy/Item. Unit и реальные GameTests, матрица новых требований и сохранение прежних ID. Точные пакеты/регистрации и границы коммитов уточнить после предыдущих блоков.
6. **Регрессия и документация.** Сохранить 253 обязательных baseline GameTests, добавить новые сценарии без дублей; полная сборка/Javadoc, актуализация по факту. Серверная миграция Lava — последующий блок; точное разделение веток уточняется отдельно. Старый FE/Fluid код не удалять до переноса потребителей.

## Следующий блок — F.4

Сверить актуальные геометрические контракты WorldPortPoint и физической топологии, затем согласовать FluidPortPoint, FluidPortTopology и FluidEndpointHandler. Определить представление локальных/мировых точек, уникальность и разрешение привязок, временную недоступность и окончательный отзыв, нейтральные результаты физически недоступного handler, живую policy и делегирование без открытия новых транзакций. Сначала согласовать точные сигнатуры и инварианты, затем production Java и отдельные тесты. FluidRuntimeParticipant, NBT владельца и интеграцию Lava не начинать в F.4.
