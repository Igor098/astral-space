# Lava Generator Mk I — рабочий checkpoint

**Ветка:** `feature/lava-generator-server-migration`.  
**База:** [dd2bfc2](https://github.com/Igor098/astral-space/commit/dd2bfc2f192bcc384078699eab1a1e95443007d7), общая инфраструктура ресурсных портов слита в main ([PR #19](https://github.com/Igor098/astral-space/pull/19)).  
**Статус:** подготовка аудита и согласования последовательности серверной миграции. Реализация ещё не начата.

## Цель и границы

Перевести действующий Lava Generator Mk I на общую генераторную архитектуру, EnergyRuntimeParticipant и FluidRuntimeParticipant, сохранив баланс, жидкостные режимы, функциональность меню и общую визуальную модель. Не перепроектировать реализованные ресурсные подсистемы и не менять принятые контракты без отдельного согласования.

Не вводить собственные трубы, активную автоматизацию жидкостей, производственные камеры, Gas или новые универсальные абстракции. Не начинать разработку FE-потребителей и накопителей. Legacy-компоненты удалять только после проверки всех потребителей. Обратная совместимость со старыми неопубликованными сохранениями не требуется.

## Канонические источники

- [Lava Generator Mk I](../../architecture/machines/generators/lava-generator-mk1.md), [генераторная подсистема](../../architecture/machines/generators/generator-system.md).
- [Machine Core](../../architecture/machines/core/machine-lifecycle.md), [Energy](../../architecture/machines/resources/energy/energy-system.md), [Fluid](../../architecture/machines/resources/fluid-system.md).
- [Общая инфраструктура ресурсных портов](../../architecture/machines/core/resource-port-system.md).
- [Сохранение и сеть](../../architecture/machines/core/persistence-and-networking.md), [визуальная система](../../architecture/machines/core/visual-system.md).
- [План внедрения](../../architecture/machines/implementation-plan.md), [открытые вопросы](../../architecture/machines/open-questions.md), [матрица тестирования](../../architecture/machines/test-matrix.md).

## Порядок работы

Владелец пишет production Java, запускает проверки и принимает решения. Ассистент готовит конкретные шаги, ревью, Javadoc, тесты и документацию, в репозитории изменяет только docs/. Один тематический коммит — один компилируемый блок; следующий после проверки предыдущего.

Сначала инвентаризация зависимостей Lava, общей генераторной базы и существующих GameTests; затем согласование точного плана миграции. Сверять каждый блок с действующими требованиями, стилем Java-кода и русскоязычного Javadoc. Сохранять существующие ID требований и базовую регрессию. Постоянную документацию актуализировать по принятым архитектурным контрактам и формату матрицы, не переносить в неё историю рабочих этапов и формулировки об авторстве согласований.

[Рабочий план](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)

