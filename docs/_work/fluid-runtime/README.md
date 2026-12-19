# Fluid Runtime — рабочий checkpoint

**Ветка:** `feature/fluid-runtime`.  
**База:** [a9013ac](https://github.com/Igor098/astral-space/commit/a9013acec43d9f217a75e9341b5c53d1d19442b0), миграция Coal слита в main.  
**Статус:** F.1–F.5 реализованы; [e172769](https://github.com/Igor098/astral-space/commit/e17276933493f48ed8660134ebf8cbec84e22b5b), 265/265 GameTests, CI Build успешен. Постоянная документация актуализирована, формат матрицы принят, статический аудит завершён. Готов итоговый checkpoint; далее манифест, cleanup и PR.

## Цель и границы

Адаптировать существующий Fluid-контур к самостоятельному MachineRuntimeParticipant, сохранив собственные жидкостные правила. Не перепроектировать реализованные Energy, Item и Machine Core. Серверная миграция Lava — отдельное последующее направление, не часть этой поставки.

Не вводить generic runtime, активный импорт/экспорт, жидкостные сети, Gas API, новые функциональные базы и миграцию старых миров заранее. Не удалять используемые Lava legacy-компоненты.

## Канонические источники

- [Fluid-система и runtime](../../architecture/machines/resources/fluid-system.md#fluidruntimeparticipant).
- [Фактическое покрытие и ограничения](../../architecture/machines/test-matrix.md#фактическое-покрытие-fluid-системы).
- [Machine Core](../../architecture/machines/core/machine-lifecycle.md), [публикация ресурсных изменений](../../architecture/machines/core/machine-lifecycle.md#machineresourcechanges).
- [План внедрения](../../architecture/machines/implementation-plan.md), [открытые вопросы](../../architecture/machines/open-questions.md#fluid-runtime-и-серверная-миграция-lava), [матрица](../../architecture/machines/test-matrix.md).
- [Lava Generator Mk I](../../architecture/machines/generators/lava-generator-mk1.md), [генераторная база](../../architecture/machines/generators/generator-system.md).

## Порядок работы

Владелец пишет production Java, добавляет тесты, запускает проверки и принимает решения. Ассистент готовит конкретные шаги, Javadoc, тесты, ревью и документацию; в репозитории изменяет только docs/. Один тематический коммит — один компилируемый блок, следующий после ревью предыдущего.

Инвентаризация, согласование, компилируемые блоки и регрессия завершены. До слияния закрепить итоговый checkpoint в манифесте и выполнить cleanup после принятия. Сохранять русскоязычный Javadoc и существующие ID требований; не добавлять Mockito, reflection или production test seams без согласования.

[Рабочий план](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
