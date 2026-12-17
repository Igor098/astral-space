# Fluid Runtime — рабочий план

**Статус:** проект плана по статическому аудиту; точные API последующих блоков уточняются перед реализацией. Не альтернативная спецификация.

## Результат аудита существующих типов

Сверены все 14 production-типов common.fluid, выборочные Item-аналоги, сборка Fluid и NBT в Lava, состав тестовых файлов и FluidPortConfigurationTest. Полный аудит всех тестов и исходника NeoForge deserialize пока не выполнен. Контракт: [Fluid](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime).

| Область | Решение |
|---|---|
| FluidPortId, FluidTankId, FluidPortMode, FluidTankRole, FluidTankDefinition | Сохранить; BIDIRECTIONAL — роль бака, не режим порта |
| FluidPortPolicy, FixedFluidPortPolicy, ConfigurableFluidPortPolicy | Семантика совпадает с Item; не переписывать |
| FluidPortConfiguration | Consumer<FluidPortId> после записи; no-op и тихий restoreModes сохранить |
| FluidPortRule, FluidPortRules, FluidPortPolicyFactory | Добавить по Item-аналогам; FIXED ровно один режим, CONFIGURABLE минимум два; обязательность DISABLED при сборке runtime по ItemRuntimeParticipant, не менять прямые политики |
| FluidPortRoute | Сохранить списки и порядок |
| FluidPortRouting/Validator | Добавить rules, соответствие ID, уникальность внутри списка, полноту/пустоту маршрута по разрешённому режиму. INPUT: INPUT/BIDIRECTIONAL; OUTPUT: OUTPUT/BIDIRECTIONAL; SERVICE: только INPUT. Между списками повтор допустим |
| FluidPortHandler | Сохранить стабильные индексы, живую policy, тот же TransactionContext, чтения независимо от режима; проверить регрессии |
| MachineFluidStorage | Уточнить фиксированный размер и тихое восстановление fluid_storage.stacks на основании NeoForge API; не копировать Item-специфичные методы |
| FluidPortPoint, FluidPortTopology, FluidEndpointHandler | Добавить по Item, использовать WorldPortPoint, не вводить generic |
| FluidRuntimeParticipant | Самостоятельная сборка, lifecycle, bindings/snapshot, тихий NBT, общая публикация; не менять контракты Energy/Item |

## Предлагаемая последовательность компилируемых блоков

1. **Правила, конфигурация и фабрика.** Новые FluidPortRule/Rules/PolicyFactory, адресный callback конфигурации, существующий Lava callback адаптировать лямбдой без смены поведения; тесты новых классов по Item, адаптировать FluidPortConfigurationTest и остальные вызовы конструктора (поиск по всему src). Проверить точный ID, порядок записи/callback, no-op, restore, FIXED/CONFIGURABLE, защитные копии и ошибки. Не вводить обязательность DISABLED раньше соответствующей границы runtime.
2. **Маршрутизация.** Сверить API ItemPortRouting; правила и маршруты должны иметь одинаковые ID, допустимые активные режимы — непустой маршрут, запрещённые — пустой. Сохранить жидкостные роли. Адаптировать действующего Lava и тестовые fixtures в том же компилируемом блоке. Режимы Lava: INPUT/SERVICE/DISABLED, RIGHT по умолчанию INPUT; баланс и runtime прежние.
3. **Хранилище и логические handlers.** Проверить NeoForge deserialize, фиксированный размер, фильтрацию/ёмкость и тихую загрузку; проверить сохранение формата и транзакционные регрессии, определить конкретную реализацию до написания кода.
4. **Физические точки, топология, endpoint.** Геометрия и отзыв по Item; ResourceHandler<FluidResource>, FluidResource.EMPTY, повторное разрешение/временная недоступность, окончательный отзыв, тесты. 
5. **FluidRuntimeParticipant.** Согласовать точный API, сборку, состояния и NBT; интегрировать MachineResourceChanges, проверить композицию с Energy/Item. Unit и реальные GameTests, матрица новых требований и сохранение прежних ID. Точные пакеты/регистрации и границы коммитов уточнить после предыдущих блоков.
6. **Регрессия и документация.** Сохранить 253 обязательных baseline GameTests, добавить новые сценарии без дублей; полная сборка/Javadoc, актуализация по факту. Серверная миграция Lava — последующий блок; точное разделение веток уточняется отдельно. Старый FE/Fluid код не удалять до переноса потребителей.

## Первый блок — конкретная точка входа

Ориентиры: ItemPortRule, ItemPortRules, ItemPortPolicyFactory, ItemPortConfiguration и их тесты. Перенести модель в common.fluid.port с Fluid-типами, без generic и новых режимов. Для FIXED Result.configuration == null; CONFIGURABLE создаёт одну конфигурацию и политику, читающую её живое состояние. Не требовать доступности при смене режима в конфигурации. Проверка обязательного DISABLED остаётся на уровне runtime (в Item это проверяется отдельно в ItemRuntimeParticipant, не фабрикой). Lava пока продолжает прежний onPortConfigurationChanged() через portId -> this.onPortConfigurationChanged().

Предлагаемый коммит владельца: `feat: добавить правила и фабрику политик жидкостных портов`. Перед ним unit-тесты и проверка сборки; затем ревью и запись фактических результатов. Никаких production-изменений ассистентом.
