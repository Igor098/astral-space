# Item System — рабочий checkpoint

**Ветка:** `feature/item-system`. **База:** [3baaed2](https://github.com/Igor098/astral-space/commit/3baaed25df267ea6067478accf1860a938a5450f), PR #15 слит. Проектирование 10.1.6.A завершено (10/10); Machine Core и FE-runtime реализованы.

Цель ветки — реализовать всю самостоятельную Item-подсистему: Core, Storage, Routing, логические и физические handlers, топологию, runtime, NBT и интеграцию реальных Energy/Item участников под общим координатором. Все блоки входят в одну ветку и один будущий PR. Миграция конкретных Coal/Lava, их GUI, сеть, визуальные ресурсы и Fluid-runtime не входят в эту ветку. Тестовые машины не подменяют проверку production-генераторов.

Источники истины: [Item-порты](../../architecture/machines/resources/item/item-port-system.md), [хранилище](../../architecture/machines/resources/item/item-storage-system.md), [Item-архитектура](../../architecture/machines/resources/item/item-system.md), [lifecycle](../../architecture/machines/core/machine-lifecycle.md), [NBT](../../architecture/machines/core/persistence-and-networking.md#сохранение-предметного-контура), [ADR 030](../../architecture/machines/decisions/AS-MACHINE-030.md), [матрица](../../architecture/machines/test-matrix.md), [постоянный план](../../architecture/machines/implementation-plan.md). Не дублировать API в checkpoint и не менять согласованные контракты по аналогии с FE/Fluid.

Владелец пишет и коммитит production-код, добавляет тестовые Java-файлы, запускает проверки и принимает решения. Ассистент помогает с порядком, ревью, тестами (отдельными файлами или в чате), Javadoc и документацией; в репозитории создаёт, изменяет и коммитит только docs/. Тематические коммиты и ревью сохраняются; checkpoint обновляется после крупных блоков. Не добавлять общие ресурсные абстракции или менять production ради тестируемости. При существенном противоречии остановиться для согласования.

При завершении ветки актуализировать постоянные спецификации только в части реализованного, убрать устаревшие технические описания, сохранить исходное состояние ещё не мигрированных машин, ID матрицы и даты ADR. Постоянная документация без персональных реплик и истории ревью; результаты, источники и ограничения — в матрице. Закрепить финальную ревизию checkpoint и удалить его отдельным cleanup-коммитом после принятия.

[Порядок реализации](IMPLEMENTATION-PLAN.md) · [Прогресс](PROGRESS.md)
