# Рабочий checkpoint A.7–A.10 — завершение проектирования предметной подсистемы

База: main [d4dd363](https://github.com/Igor098/astral-space/commit/d4dd363f17efd130c4faab2f258a61b0b04a990f), [PR #13](https://github.com/Igor098/astral-space/pull/13) слит. Ветка `docs/item-system-a7-a10`. Один рабочий каталог и один итоговый PR для всех оставшихся этапов предметной подсистемы. Только документация; production-реализацию в этой серии не начинать.

## Порядок работы

- [План](DESIGN-PLAN.md), [прогресс](PROGRESS.md), [трассируемость](TRACEABILITY.md).
- Согласовывать целостные контракты и взаимосвязанные решения, не дробить на отдельные поля/методы. Детально разбирать действительно спорные места, особенно потерю данных, транзакции и жизненный цикл.
- Сначала предложение и обсуждение в чате, затем явное согласование, один тематический коммит, ревью владельца. Вместе с новым согласованным контрактом обновлять канонические документы, рабочие предложения, прогресс, трассируемость и кандидаты проверок; фиксировать предыдущее ревью в том же коммите.
- Не пересматривать A.1–A.6 без обнаруженного противоречия и отдельного согласования. Не проводить повторную структурную унификацию. Технические заголовки без рабочих кодов; сохранять даты и постоянные ID ADR, стабильные тестовые ID и ссылки.
- В A.10 объединить кандидатов A.5–A.9 в единую матрицу, исключив дублирование 561 существующего ID. Проектные требования не выдавать за результаты исполнения.
- После финального аудита и ревью закрепить неизменяемую ревизию checkpoint в манифесте, удалить рабочий каталог отдельным коммитом и открыть PR. Слияние выполняет владелец.

## Канонические источники

- [Постоянный план](../../architecture/machines/implementation-plan.md#1016a--предметная-подсистема), [открытые вопросы](../../architecture/machines/open-questions.md#предметная-подсистема-a5a10).
- [Item-архитектура](../../architecture/machines/resources/item/item-system.md), [Item-порты и маршрутизация](../../architecture/machines/resources/item/item-port-system.md), [хранилище](../../architecture/machines/resources/item/item-storage-system.md).
- [Lifecycle](../../architecture/machines/core/machine-lifecycle.md), [сохранение и сеть](../../architecture/machines/core/persistence-and-networking.md), [FE-порты](../../architecture/machines/resources/energy/energy-port-system.md), [Coal](../../architecture/machines/generators/coal-generator-mk1.md), [ADR 030](../../architecture/machines/decisions/AS-MACHINE-030.md).
- [Матрица](../../architecture/machines/test-matrix.md), [манифест](../../architecture/machines/DOCUMENTATION-MANIFEST.md).
- [Финальный checkpoint A.5](https://github.com/Igor098/astral-space/tree/219ed64b0d615b1750075c94a1438b9a0e79e96b/docs/_work/a5-item-storage), [кандидаты A.5](https://github.com/Igor098/astral-space/tree/76b40b938487c46660b958bcf4f067555b9fd688/docs/_work/a5-item-storage/proposals).
- [Финальный checkpoint A.6](https://github.com/Igor098/astral-space/tree/4b51c1d56f7ec37b48d3e1903b3841bfd098cf1f/docs/_work/a6-item-routing), [кандидаты A.6](https://github.com/Igor098/astral-space/tree/72acfeb1a36982d85f9c5cdbeeb3ecfeff2e54a2/docs/_work/a6-item-routing/proposals).

Рабочая разбивка ниже не является утверждением новых технических решений.
