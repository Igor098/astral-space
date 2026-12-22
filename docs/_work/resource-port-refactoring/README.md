# Общая инфраструктура ресурсных портов — рабочий checkpoint

**Ветка:** `feature/resource-port-refactoring`.  
**База:** [a13e7cb](https://github.com/Igor098/astral-space/commit/a13e7cbee6788ca894401ede4bc6975b86132a60), Fluid System слит в main.  
**Статус:** R1–R10: реализация, ревью, статический аудит и контрольная полная регрессия завершены; 265/265 обязательных GameTests (3.448 s), BUILD SUCCESSFUL (2m 4s). Готово к фиксации итогового checkpoint в манифесте, cleanup и PR.

## Цель и границы

Устранить подтверждённое дублирование Energy, Item и Fluid за счёт общих типизированных компонентов портов. Общие классы используются непосредственно, без специализированных обёрток. Участники остаются самостоятельными; зависимости направлены от ресурсных подсистем к `common.machine.port`, не обратно.

Не вводить универсальную generic-реализацию runtime, новые функциональные базы, Gas API или общую маршрутизацию и хранилища. Не менять форматы содержимого ресурсов, сетевые коды, баланс, момент публикации изменений, транзакционные контракты и окончательный отзыв привязки. Согласованное исключение R8 — версионированная секция режимов без миграции промежуточных форматов. Серверную миграцию Lava вести отдельно после завершения рефакторинга; действующих потребителей адаптировать к заменяемым API только в необходимом для компиляции объёме.

## Канонические источники

- [Общая инфраструктура ресурсных портов](../../architecture/machines/core/resource-port-system.md) — канонический API и реализованные/целевые контракты.
- [AS-MACHINE-029](../../architecture/machines/decisions/AS-MACHINE-029.md), [AS-MACHINE-030](../../architecture/machines/decisions/AS-MACHINE-030.md).
- [Machine Core](../../architecture/machines/core/machine-lifecycle.md), [Energy](../../architecture/machines/resources/energy/energy-port-system.md), [Item](../../architecture/machines/resources/item/item-port-system.md), [Fluid](../../architecture/machines/resources/fluid-system.md).
- [Сохранение и сеть](../../architecture/machines/core/persistence-and-networking.md), [план внедрения](../../architecture/machines/implementation-plan.md), [матрица тестирования](../../architecture/machines/test-matrix.md).

## Порядок работы

Владелец пишет production Java, запускает проверки и принимает решения. Ассистент готовит шаги, ревью, Javadoc, тесты и документацию; в репозитории изменяет только docs/. Коммиты — небольшие тематические блоки, а не отдельный коммит на каждый документ; следующий шаг после проверки предыдущего. Русскоязычный Javadoc, действующий формат документации, ID требований и базовая регрессия сохраняются.

[Рабочий план](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
