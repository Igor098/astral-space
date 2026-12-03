# Прогресс A.7–A.10

**База:** main `d4dd363f17efd130c4faab2f258a61b0b04a990f`, PR #13 слит. A.1–A.6 завершены на уровне проектирования. A.7 и A.8.1–A.8.2 согласованы и просмотрены; A.9.1 согласован и просмотрен; уточнение композиции просмотрено, A.9.2 просмотрен; A.10.1 сведён и просмотрен; A.10.2 выполнен, ревью впереди.

| Уровень | Прогресс |
|---|---:|
| Этап 9 | 20/20 |
| Этап 10 | 0/11 |
| Аудит 10.1 | 6/10 |
| Проектирование 10.1.6.A | 10/10 |
| Item-компоненты | 18/18 |
| A.5 | 6/6 |
| A.6 | 3/3 |
| A.7–A.10 | 4/4 |
| A.8 | 2/2 |
| A.9 | 2/2 |
| A.10 | 2/2 |
| Дополнительная инфраструктура Item и общий контекст | 5/5 (3 Item + 2 общих; FE-участник отдельно, Fluid — будущая миграция) |

| Блок | Статус |
|---|---|
| A.7 — ItemPortHandler | Согласовано владельцем («окей. Тогда так и сделаем, как в fluid»); [контракт](../../architecture/machines/resources/item/item-port-system.md#itemporthandler), [предложение и кандидаты](proposals/A7-item-port-handler.md); [451085d](https://github.com/Igor098/astral-space/commit/451085dadf39191ecf3b9a6a67f422033d51bc17), просмотрен владельцем («посмотрел») |
| A.8.1 — ItemEndpointHandler | Согласовано владельцем («то есть почти также как в energy? Если да, то ок»); [контракт](../../architecture/machines/resources/item/item-port-system.md#itemendpointhandler), [кандидаты](proposals/A8.1-item-endpoint-handler.md); [6e0abb8](https://github.com/Igor098/astral-space/commit/6e0abb85d47fb7e6100ea81a6e36188c3cb11b32), просмотрен; исправление FE-ссылки [3884360](https://github.com/Igor098/astral-space/commit/388436018a90a189947e5fae3c9fde4b7c455b06) просмотрено |
| A.8.2 — Item-runtime/владелец | Согласовано владельцем («С таким уточнением с контрактом согласен»), [контракт](../../architecture/machines/resources/item/item-port-system.md#сборка-владельца-и-item-runtime), [предложение и кандидаты](proposals/A8.2-item-runtime.md); [0111ee1](https://github.com/Igor098/astral-space/commit/0111ee12d7cc92e161f64de78808b0f0baa27440), просмотрен владельцем («посмотрел») |
| A.9.1 — NBT/восстановление | Согласовано владельцем («именно» после упрощения политики ошибок); [контракт](../../architecture/machines/core/persistence-and-networking.md#сохранение-предметного-контура), [предложение и кандидаты](proposals/A9.1-item-persistence.md); [355404f](https://github.com/Igor098/astral-space/commit/355404fbc45d93bc8687383f408c26b6ca37e6df), просмотрен владельцем («посмотрел») |
| Уточнение композиции A.3/A.8.2/A.9.1 | Согласовано: самостоятельные FE/Item-участники, общий контекст, целевой Fluid при миграции Lava; [контракт и кандидаты](proposals/resource-runtime-composition.md); [331f427](https://github.com/Igor098/astral-space/commit/331f42725d26addbf86e519aee04d007a0d2a512), просмотрен владельцем («посмотрел») |
| A.9.2 — Coal/GUI/сеть | Согласовано: топливо, меню, Set payload, единые коды, полный int (21 поле), обычное превью; [контракт](../../architecture/machines/generators/coal-generator-mk1.md), [кандидаты](proposals/A9.2-coal-integration.md); [a019bf4](https://github.com/Igor098/astral-space/commit/a019bf4018d1f1cb06fa17253e8a8f82d413876b), просмотрен владельцем («посмотрел») |
| A.10.1 — Матрица | Подход согласован владельцем («Да. Только сделай так, чтобы новые тесты не отличались по оформлению в документации»); [матрица](../../architecture/machines/test-matrix.md), 228 новых ID, 15 групп, 561 прежняя строка сохранена; [сводка](proposals/A10.1-test-matrix.md); [0a63c03](https://github.com/Igor098/astral-space/commit/0a63c03ff87f98dc22ac525499fdeefe1311d622), просмотрен владельцем («посмотрел») |
| A.10.2 — Итоговый аудит | Выполнен: контракты, матрица, ссылки, счётчики и границы; [сводка](proposals/A10.2-final-audit.md), этот коммит, ревью ожидается |

## Следующее действие

Предоставить A.10.2 на ревью. После принятия закрепить неизменяемую ревизию checkpoint в манифесте, выполнить отдельный cleanup и открыть PR; слияние выполняет владелец. A.9 — 2/2, A.10 — 2/2, 10.1.6.A — 10/10, A.7–A.10 — 4/4; счётчики реализации и тестов не меняются. Fluid не включать в текущую реализацию Coal.

Java, ресурсы и сборка не менялись; матрица дополнена проектными требованиями, тесты не запускались.
