# Прогресс A.7–A.10

**База:** main `d4dd363f17efd130c4faab2f258a61b0b04a990f`, PR #13 слит. A.1–A.6 завершены на уровне проектирования. A.7 и A.8.1–A.8.2 согласованы и просмотрены; A.9.1 согласован, ревью впереди.

| Уровень | Прогресс |
|---|---:|
| Этап 9 | 20/20 |
| Этап 10 | 0/11 |
| Аудит 10.1 | 6/10 |
| Проектирование 10.1.6.A | 8/10 |
| Item-компоненты | 18/18 |
| A.5 | 6/6 |
| A.6 | 3/3 |
| A.7–A.10 | 2/4 |
| A.8 | 2/2 |
| A.9 | 1/2 |
| Дополнительная инфраструктура | 3/3 (2 Item + общий WorldPortPoint) |

| Блок | Статус |
|---|---|
| A.7 — ItemPortHandler | Согласовано владельцем («окей. Тогда так и сделаем, как в fluid»); [контракт](../../architecture/machines/resources/item/item-port-system.md#itemporthandler), [предложение и кандидаты](proposals/A7-item-port-handler.md); [451085d](https://github.com/Igor098/astral-space/commit/451085dadf39191ecf3b9a6a67f422033d51bc17), просмотрен владельцем («посмотрел») |
| A.8.1 — ItemEndpointHandler | Согласовано владельцем («то есть почти также как в energy? Если да, то ок»); [контракт](../../architecture/machines/resources/item/item-port-system.md#itemendpointhandler), [кандидаты](proposals/A8.1-item-endpoint-handler.md); [6e0abb8](https://github.com/Igor098/astral-space/commit/6e0abb85d47fb7e6100ea81a6e36188c3cb11b32), просмотрен; исправление FE-ссылки [3884360](https://github.com/Igor098/astral-space/commit/388436018a90a189947e5fae3c9fde4b7c455b06) просмотрено |
| A.8.2 — Item-runtime/владелец | Согласовано владельцем («С таким уточнением с контрактом согласен»), [контракт](../../architecture/machines/resources/item/item-port-system.md#сборка-владельца-и-item-runtime), [предложение и кандидаты](proposals/A8.2-item-runtime.md); [0111ee1](https://github.com/Igor098/astral-space/commit/0111ee12d7cc92e161f64de78808b0f0baa27440), просмотрен владельцем («посмотрел») |
| A.9.1 — NBT/восстановление | Согласовано владельцем («именно» после упрощения политики ошибок); [контракт](../../architecture/machines/core/persistence-and-networking.md#сохранение-предметного-контура), [предложение и кандидаты](proposals/A9.1-item-persistence.md); этот коммит, ревью ожидается |
| A.9.2 — Coal/GUI/сеть | Впереди |
| A.10.1 — Матрица | Впереди |
| A.10.2 — Итоговый аудит | Впереди |

## Следующее действие

Предоставить A.9.1 на ревью. Затем обсудить A.9.2 — топливный процесс Coal, меню, сеть, front_state и load/update-пути. Ревью A.9.1 фиксировать вместе со следующим согласованным контрактом. A.9 — 1/2, 10.1.6.A — 8/10, A.7–A.10 — 2/4; счётчики реализации и тестов не меняются.

Java, ресурсы, сборка и матрица не менялись; тесты не запускались.
