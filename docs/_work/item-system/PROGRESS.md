# Прогресс

База: `3baaed25df267ea6067478accf1860a938a5450f`. PR #15 слит. Machine Core и FE-runtime реализованы; последняя точная регрессия до документационного cleanup — 168/168 GameTest, 2.311 s (2026-12-05), clean build пройден. Источник: [матрица](../../architecture/machines/test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05). Проектирование 10.1.6.A — 10/10; исторические счётчики этапов не пересчитывать.

| Блок | Статус |
|---|---|
| 1.1. ItemPortId и ItemPortMode | Завершён |
| 1.2. ItemPortRule и ItemPortRules | Завершён |
| 1.3. Политики и конфигурация | Завершён |
| 1.4. ItemPortPolicyFactory | Завершён |
| 2.1. Определения слотов | Следующий шаг |
| 2.2. MachineItemStorage | Ожидает |
| 3. Routing | Ожидает |
| 4. ItemPortHandler | Ожидает |
| 5. Топология | Ожидает |
| 6. ItemEndpointHandler | Ожидает |
| 7. ItemRuntimeParticipant | Ожидает |
| 8. Persistence | Ожидает |
| 9. Energy + Item Integration | Ожидает |
| 10. Аудит, регрессия и документация | Ожидает |

## Начальный checkpoint — 2026-12-05

Ветка выделена для полной самостоятельной Item-подсистемы. Core, Storage, Routing и Runtime больше не разделяются на отдельные ветки; миграции конкретных генераторов остаются за пределами ветки. Согласованные API и матрица не менялись. Новая Java-реализация и тесты ещё не добавлены, отдельный прогон для этой ветки не выполнялся.

Первый тематический production-коммит: ItemPortId и ItemPortMode в common/item/port. Канонический [контракт](../../architecture/machines/resources/item/item-port-system.md#itemportid-и-itemportmode); группы ID (12) и MODE (7). После публикации — статическое ревью, тесты, затем правила портов.

MR-G предыдущей ветки использует ProbeParticipant, не production Item. Реальная композиция Energy+Item, IRP-22/29, ITOP-02, MCTX-08 остаётся задачей интеграционного блока. Реальная клиентская интеграция, удалённые хэтчи и физическая выгрузка/дисковый reload не считаются автоматически проверенными.

## Checkpoint Item Core — 2026-12-05

Блок 1 (1.1–1.4) завершён: реализованы и статически проверены все девять компонентов `common/item/port`. Согласованные контракты A.4 и ADR 030 сохранены. Ревизия с реализацией и всеми тестами: [0e01412](https://github.com/Igor098/astral-space/commit/0e01412bb2f24394bceb6ca5bad529bc65d8510f).

| Блок | Production-коммит | Группы матрицы | Требований | Методов JUnit |
|---|---|---|---:|---:|
| 1.1 | [d18a1ff](https://github.com/Igor098/astral-space/commit/d18a1fffc51396eeef11773b4401ed3c3e1b0a2c) | ID, MODE | 19 | 17 |
| 1.2 | [9a949d8](https://github.com/Igor098/astral-space/commit/9a949d810f31cc63400bd27eae35e0ea4948b79e) | RULE, RULES | 47 | 46 |
| 1.3 | [713d0da](https://github.com/Igor098/astral-space/commit/713d0da0b07898d861b01fb7409ff9b6c7f9ee96) | POLICY, CONFIG, FIXED, CPOL | 99 | 72 |
| 1.4 | [83be824](https://github.com/Igor098/astral-space/commit/83be824748220b0f5f58bd3a362faaf604fc87ae) | FACTORY | 31 | 28 |
| Итого | | A.4.7 | 196 | 163 |

Все девять тестовых классов присутствуют в удалённой ветке; 163 метода с `@Test` пересчитаны по указанной ревизии. Успешный локальный прогон всех тестов подтверждён владельцем после завершения фабрики. Сценарии A.4.7 сопоставлены с тестами; 196 требований не являются числом тестовых методов. Точный лог, длительность и общее количество тестов полной регрессии не предоставлены. Новый GameTest-прогон и полный clean build отдельно не подтверждены; обязательная итоговая регрессия ветки остаётся в блоке 10.

В коммите 1.3 также унифицировано форматирование четырёх существующих Fluid-классов без изменения их поведения. Миграция Fluid-runtime не выполнялась. Постоянные спецификации и матрица на этом checkpoint не изменены; актуализация остаётся в блоке 10.

### Следующий шаг — 2.1. Определения слотов

Реализовать одним тематическим production-коммитом `ItemSlotId`, `ItemSlotRole`, `ItemSlotDefinition` в `common/item/storage`. Источник: [контракт хранилища](../../architecture/machines/resources/item/item-storage-system.md). Аналоги: FluidTankId, FluidTankRole, FluidTankDefinition и ItemPortId. Роли только INPUT/OUTPUT, вместимость — положительный int, предикат acceptedItem сохраняется без вызова. Проверки ISID (6), ISROLE (1), ISDEF (7): всего 14 требований. Затем 2.2 — MachineItemStorage. Следующий крупный checkpoint — после завершения Item Storage.

