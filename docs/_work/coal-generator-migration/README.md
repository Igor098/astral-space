# Coal Generator Mk I — рабочий checkpoint

**Ветка:** `feature/coal-generator-migration`.
**База:** [e4f4ea0](https://github.com/Igor098/astral-space/commit/e4f4ea0672e45e87d1f027e12816df230d7786aa), PR [#16](https://github.com/Igor098/astral-space/pull/16) слит.
**Статус:** миграция продолжается. Все десять основных классов общей динамической визуализации реализованы и опубликованы в [1f7f717](https://github.com/Igor098/astral-space/commit/1f7f7179a62b45ffa5a4adfc5d00f261ee16253e). При первом запуске MachineBlockStateModelTest выявлены 7 ошибок частичного декодирования; локальное исправление StrictCodecs.rejectPartialMapCodec и Unbaked.CODEC принято по ревью, владелец подтвердил успешный повторный прогон всех 28 методов и 11 новых методов StrictMapCodecTest. Всего 136 методов визуализации + 11 новых методов сериализации = 147 методов по последовательным запускам. Исправление и StrictMapCodecTest пока не опубликованы; remote содержит прежний CODEC. Полная регрессия и реальное запекание не подтверждены. Следующий шаг — интеграция общей визуализации Lava: общая клиентская регистрация loader, проекция ModelData и blockstates. См. [контрольную точку](PROGRESS.md#контрольная-точка--2026-12-14-общая-динамическая-модель-и-строгий-mapcodec).

## Цель и границы

Перенести конкретный Coal Generator Mk I на реализованные Machine Core, Energy и Item, общую генераторную базу и топливную Strategy, затем адаптировать NBT, меню, сеть и динамическую визуализацию. Серверный эталон — новая общая архитектура; клиентский — действующий Lava Generator. Не проектировать заново согласованные контракты.

В эту ветку не входят адаптация Fluid-runtime, серверная миграция Lava, активная Item-автоматизация, транспорт, Consumer/Storage, новые общие ресурсные абстракции и миграция старых миров. Согласованные исключения: перенос Lava на общий сетевой контур настройки портов и общую динамическую визуализацию (визуальная проекция BE, клиентские модели, регистрация, ресурсы и тесты), без миграции его серверной архитектуры, изменения баланса и ресурсного runtime. Сохранить баланс Lava и общие FE-алгоритмы. Старую инфраструктуру, которую использует Lava, не удалять.

Согласованное уточнение 2026-12-14: декоративные решётки, люки и панели поддерживаются существующими `body` и `variant_slots`, независимо от портов. См. [правила декоративного оформления](../../architecture/machines/core/visual-system.md#декоративное-оформление-сторон). Новые Java-компоненты и редизайн генераторов не входят в текущий этап; точка продолжения не меняется.

## Канонические источники

- [Правила документации](../../architecture/machines/README.md#правила-ведения-документации), [план внедрения](../../architecture/machines/implementation-plan.md), [открытые вопросы](../../architecture/machines/open-questions.md), [матрица](../../architecture/machines/test-matrix.md).
- [Игровой дизайн](../../design/astral_space_game_design_v0_2.md), [спецификация Coal](../../architecture/machines/generators/coal-generator-mk1.md), [генераторная база](../../architecture/machines/generators/generator-system.md).
- [Machine Core](../../architecture/machines/core/machine-lifecycle.md), [ADR 029](../../architecture/machines/decisions/AS-MACHINE-029.md), [ADR 030](../../architecture/machines/decisions/AS-MACHINE-030.md).
- [Energy](../../architecture/machines/resources/energy/energy-system.md), [FE-порты](../../architecture/machines/resources/energy/energy-port-system.md), [FE-выдача](../../architecture/machines/resources/energy/energy-output-system.md), [Item-порты](../../architecture/machines/resources/item/item-port-system.md), [Item-хранилище](../../architecture/machines/resources/item/item-storage-system.md).
- [Persistence и сеть](../../architecture/machines/core/persistence-and-networking.md), [визуализация](../../architecture/machines/core/visual-system.md), [редстоун](../../architecture/machines/core/redstone-system.md).

Предыдущий завершённый [Item-checkpoint](https://github.com/Igor098/astral-space/tree/c32bd86a983c92fede7cf635ea8ba78b36371c7c/docs/_work/item-system) — источник истории и результатов, не альтернативная спецификация.

## Порядок работы

Владелец пишет и коммитит production Java, добавляет тестовые файлы, запускает проверки и принимает решения. Ассистент готовит порядок работы, ревью, тесты, Javadoc и документацию; в репозитории изменяет только docs/. Один тематический коммит — одна связанная задача, следующий после ревью предыдущего. Границы компилируемых изменений определяются зависимостями; не дробить на отдельные методы и не оставлять нерабочую промежуточную машину. Существенные противоречия вынести на отдельное согласование.

Checkpoint фиксирует ход работ, ревью и результаты. Постоянные документы актуализировать только по факту реализации; сохранить действующие контракты, ID матрицы и даты ADR. После итогового принятия закрепить ревизию checkpoint, выполнить отдельный cleanup, подготовить описание PR в Markdown. Слияние выполняет владелец.

[Рабочий план](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
