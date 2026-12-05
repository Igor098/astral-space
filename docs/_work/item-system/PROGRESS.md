# Прогресс

База: `3baaed25df267ea6067478accf1860a938a5450f`. PR #15 слит. Machine Core и FE-runtime реализованы; последняя точная регрессия до документационного cleanup — 168/168 GameTest, 2.311 s (2026-12-05), clean build пройден. Источник: [матрица](../../architecture/machines/test-matrix.md#фактическое-покрытие-machine-runtime-и-fe-2026-12-05). Проектирование 10.1.6.A — 10/10; исторические счётчики этапов не пересчитывать.

| Блок | Статус |
|---|---|
| 1.1. ItemPortId и ItemPortMode | Следующий шаг |
| 1.2. ItemPortRule и ItemPortRules | Ожидает |
| 1.3. Политики и конфигурация | Ожидает |
| 1.4. ItemPortPolicyFactory | Ожидает |
| 2.1. Определения слотов | Ожидает |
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
