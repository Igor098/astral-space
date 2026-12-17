# Fluid Runtime — рабочий checkpoint

**Ветка:** `feature/fluid-runtime`.  
**База:** [a9013ac](https://github.com/Igor098/astral-space/commit/a9013acec43d9f217a75e9341b5c53d1d19442b0), миграция Coal слита в main.  
**Статус:** аудит исходных Fluid-типов проведён; предложен рабочий план, первый блок — правила, конфигурация и фабрика. Реализация не начата.

## Цель и границы

Адаптировать существующий Fluid-контур к самостоятельному MachineRuntimeParticipant, сохранив собственные жидкостные правила. Не перепроектировать реализованные Energy, Item и Machine Core. Серверный перенос Lava следует после готовности Fluid-runtime; точное разделение этапов реализации и интеграции уточняется при согласовании плана.

Не вводить generic runtime, активный импорт/экспорт, жидкостные сети, Gas API, новые функциональные базы и миграцию старых миров заранее. Не удалять используемые Lava legacy-компоненты.

## Канонические источники

- [Fluid-система и целевой runtime](../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime).
- [Item-runtime и физические привязки](../../architecture/machines/resources/item/item-port-system.md).
- [Machine Core](../../architecture/machines/core/machine-lifecycle.md), [публикация ресурсных изменений](../../architecture/machines/core/machine-lifecycle.md#machineresourcechanges).
- [План внедрения](../../architecture/machines/implementation-plan.md), [открытые вопросы](../../architecture/machines/open-questions.md#fluid-runtime-и-серверная-миграция-lava), [матрица](../../architecture/machines/test-matrix.md).
- [Lava Generator Mk I](../../architecture/machines/generators/lava-generator-mk1.md), [генераторная база](../../architecture/machines/generators/generator-system.md).
- [Принятый Coal-checkpoint](https://github.com/Igor098/astral-space/tree/dda7b4f48ba890bd8469c469e0d734b1d94733db/docs/_work/coal-generator-migration) — история, не альтернативная спецификация.

## Порядок работы

Владелец пишет production Java, добавляет тесты, запускает проверки и принимает решения. Ассистент готовит конкретные шаги, Javadoc, тесты, ревью и документацию; в репозитории изменяет только docs/. Один тематический коммит — один компилируемый блок, следующий после ревью предыдущего.

Сначала инвентаризация текущего Fluid, сопоставление с Item и согласование API/инвариантов. Затем план компилируемых этапов и матрица регрессий, только после принятия — реализация. Сохранять русскоязычный Javadoc и существующие ID требований; не добавлять Mockito, reflection или production test seams без согласования.

[Рабочий план](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
