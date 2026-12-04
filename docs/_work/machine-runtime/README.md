# Machine Runtime — рабочий checkpoint

**Ветка:** `feature/machine-runtime`. **База:** [bbab3b5](https://github.com/Igor098/astral-space/commit/bbab3b53172f86efa36be09f9bad5a95364b72ff), PR #14 слит. Проектирование 10.1.6.A завершено (10/10); реализация начинается с общей инфраструктуры.

Цель ветки — реализовать общий lifecycle и адаптировать существующие FE/генераторную базы через самостоятельный EnergyRuntimeParticipant. Предметная подсистема, интеграция Coal и миграция Lava — последующие блоки, не расширять текущую ветку заранее.

Источники истины: [lifecycle](../../architecture/machines/core/machine-lifecycle.md), [архитектура](../../architecture/machines/core/machine-architecture.md), [FE-база](../../architecture/machines/resources/energy/energy-system.md), [FE-порты](../../architecture/machines/resources/energy/energy-port-system.md), [генератор](../../architecture/machines/generators/generator-system.md), [NBT](../../architecture/machines/core/persistence-and-networking.md), [матрица](../../architecture/machines/test-matrix.md), [постоянный план](../../architecture/machines/implementation-plan.md). Не дублировать API в checkpoint.

Владелец пишет production-код, запускает тесты и принимает решения, самостоятельно добавляет и коммитит Java-файлы. Ассистент помогает с порядком, ревью, тестами (отдельными файлами или в чате), Javadoc и документацией; в репозитории создаёт, изменяет и коммитит только файлы в docs/. Возвращаться к проектированию только при обнаружении существенного противоречия. Обновлять checkpoint после крупных завершённых блоков, а не каждого метода/коммита. После принятия ветки сохранить историю в Git и удалить временный каталог.

[Порядок реализации](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
