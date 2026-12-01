# Трассируемость A.6

| ID | Источник и требование | Покрытие / статус |
|---|---|---|
| R01 | [AS-MACHINE-030](../../architecture/machines/decisions/AS-MACHINE-030.md), [предметная архитектура](../../architecture/machines/resources/item/item-system.md#маршруты): самостоятельная маршрутизация, INPUT/OUTPUT/SERVICE, INPUT и SERVICE могут ссылаться на один входной слот | A.6.1–A.6.2; API открыт |
| R02 | [Хранилище](../../architecture/machines/resources/item/item-storage-system.md): ItemSlotId/Role/Definition, стабильные внутренние индексы и уникальность определений | A.6.2; без изменения A.5 |
| R03 | [Item-порты](../../architecture/machines/resources/item/item-port-system.md): правила и допустимые режимы; DISABLED обязателен у CONFIGURABLE-владельца, не в низкоуровневых правилах | A.6.2; согласованность маршрутов/режимов определить отдельно; не менять A.4 |
| R04 | [FluidPortRoute](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRoute.java), [FluidPortRouting](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRouting.java), [FluidPortRoutingValidator](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortRoutingValidator.java) | Статическая сверка исходников на базе PR #12: List.copyOf, Map.copyOf, поиск по ID, временная карта определений, роли; различия Item обсуждаются |
| R05 | [FluidPortHandler](https://github.com/Igor098/astral-space/blob/2e6fc0a0ff1951fcbe1f4c6be73e5cd4deba8d21/src/main/java/ru/greatdragonx/astralspace/common/fluid/port/FluidPortHandler.java), [предметная архитектура](../../architecture/machines/resources/item/item-system.md#обработчики) | Внешние индексы и чтения остаются A.7; маршруты не выполняют операции |
| R06 | [Coal](../../architecture/machines/generators/coal-generator-mk1.md), [маршруты](../../architecture/machines/resources/item/item-system.md#маршруты) | Пять Item-портов, INPUT/SERVICE к одному топливному слоту, OUTPUT отсутствует; конкретная интеграция A.9 |
| R07 | [План](../../architecture/machines/implementation-plan.md#1016a--предметная-подсистема), [открытые вопросы](../../architecture/machines/open-questions.md#предметная-подсистема-a5a10) | A.6–A.10 сохранены; A.7–A.10 не закрывать редакционно |
| R08 | [Матрица](../../architecture/machines/test-matrix.md) | 561 существующий ID сохранить; кандидаты A.6 — в рабочих предложениях, финальные ID в A.10 |

Все ссылки на Java-источники привязаны к неизменяемой ревизии. Статическая сверка не подтверждает результаты тестов.
