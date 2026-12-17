# Fluid Runtime — рабочий план

**Статус:** F.1 принят, следующий блок F.2; точные API последующих блоков уточняются перед реализацией. Не альтернативная спецификация.

## Результат аудита существующих типов

Сверены все 14 production-типов common.fluid, выборочные Item-аналоги, сборка Fluid и NBT в Lava, состав тестовых файлов и FluidPortConfigurationTest. Полный аудит всех тестов и исходника NeoForge deserialize пока не выполнен. Контракт: [Fluid](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime).

| Область | Решение |
|---|---|
| FluidPortId, FluidTankId, FluidPortMode, FluidTankRole, FluidTankDefinition | Сохранить; BIDIRECTIONAL — роль бака, не режим порта |
| FluidPortPolicy, FixedFluidPortPolicy, ConfigurableFluidPortPolicy | Семантика совпадает с Item; не переписывать |
| FluidPortConfiguration | Адресный Consumer<FluidPortId> после записи, no-op и тихий restoreModes — реализовано в F.1 |
| FluidPortRule, FluidPortRules, FluidPortPolicyFactory | Реализовано в F.1: FIXED ровно один режим, CONFIGURABLE минимум два; обязательность DISABLED остаётся задачей сборки runtime |
| FluidPortRoute | Сохранить списки и порядок |
| FluidPortRouting/Validator | Добавить rules, соответствие ID, уникальность внутри списка, полноту/пустоту маршрута по разрешённому режиму. INPUT: INPUT/BIDIRECTIONAL; OUTPUT: OUTPUT/BIDIRECTIONAL; SERVICE: только INPUT. Между списками повтор допустим |
| FluidPortHandler | Сохранить стабильные индексы, живую policy, тот же TransactionContext, чтения независимо от режима; проверить регрессии |
| MachineFluidStorage | Уточнить фиксированный размер и тихое восстановление fluid_storage.stacks на основании NeoForge API; не копировать Item-специфичные методы |
| FluidPortPoint, FluidPortTopology, FluidEndpointHandler | Добавить по Item, использовать WorldPortPoint, не вводить generic |
| FluidRuntimeParticipant | Самостоятельная сборка, lifecycle, bindings/snapshot, тихий NBT, общая публикация; не менять контракты Energy/Item |

## Предлагаемая последовательность компилируемых блоков

1. **Правила, конфигурация и фабрика — выполнено (F.1).** Новые FluidPortRule/Rules/PolicyFactory, адресный callback конфигурации, существующий Lava callback адаптировать лямбдой без смены поведения; тесты новых классов по Item, адаптировать FluidPortConfigurationTest и остальные вызовы конструктора (поиск по всему src). Проверить точный ID, порядок записи/callback, no-op, restore, FIXED/CONFIGURABLE, защитные копии и ошибки. Не вводить обязательность DISABLED раньше соответствующей границы runtime.
2. **Маршрутизация.** Сверить API ItemPortRouting; правила и маршруты должны иметь одинаковые ID, допустимые активные режимы — непустой маршрут, запрещённые — пустой. Сохранить жидкостные роли. Адаптировать действующего Lava и тестовые fixtures в том же компилируемом блоке. Режимы Lava: INPUT/SERVICE/DISABLED, RIGHT по умолчанию INPUT; баланс и runtime прежние.
3. **Хранилище и логические handlers.** Проверить NeoForge deserialize, фиксированный размер, фильтрацию/ёмкость и тихую загрузку; проверить сохранение формата и транзакционные регрессии, определить конкретную реализацию до написания кода.
4. **Физические точки, топология, endpoint.** Геометрия и отзыв по Item; ResourceHandler<FluidResource>, FluidResource.EMPTY, повторное разрешение/временная недоступность, окончательный отзыв, тесты. 
5. **FluidRuntimeParticipant.** Согласовать точный API, сборку, состояния и NBT; интегрировать MachineResourceChanges, проверить композицию с Energy/Item. Unit и реальные GameTests, матрица новых требований и сохранение прежних ID. Точные пакеты/регистрации и границы коммитов уточнить после предыдущих блоков.
6. **Регрессия и документация.** Сохранить 253 обязательных baseline GameTests, добавить новые сценарии без дублей; полная сборка/Javadoc, актуализация по факту. Серверная миграция Lava — последующий блок; точное разделение веток уточняется отдельно. Старый FE/Fluid код не удалять до переноса потребителей.

## Следующий блок — F.2

Добавить FluidPortRules третьим параметром FluidPortRouting и FluidPortRoutingValidator.validate; старую двухаргументную форму не сохранять. Валидатор проверяет равенство наборов ID, обязательность непустого маршрута для разрешённого активного режима и пустого для запрещённого, отсутствие повторов внутри каждого списка и существующие роли. FluidPortRoute остаётся простым неизменяемым описанием; совпадение ID между списками допустимо. Топология не относится к F.2.

Для действующего Lava предложено создать один статический FLUID_PORT_RULES до FLUID_PORT_ROUTING; использовать эти правила для проверки маршрутов, начальных и разрешённых режимов, убрать отдельный createAllowedFluidModes после замены всех вызовов. Сохранить пять ID, RIGHT по умолчанию INPUT, остальные DISABLED, разрешённые INPUT/SERVICE/DISABLED, существующие обработчики, callback и баланс. Возможность использования фабрики владельцем отдельно не требует изменения серверного runtime. Тестовые fixtures адаптировать к обязательным правилам с сохранением прежних проверок. Точные правки и тесты согласуются при ревью блока.
