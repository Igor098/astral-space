# Уточнение композиции ресурсных участников

**Статус:** согласовано владельцем 2026-12-02. Коммит [331f427](https://github.com/Igor098/astral-space/commit/331f42725d26addbf86e519aee04d007a0d2a512) просмотрен владельцем («посмотрел»). Иерархия наследования сохраняется: FE-база владеет EnergyRuntimeParticipant для наследников; конкретный Coal — ItemRuntimeParticipant; Fluid при миграции Lava. Согласовано применение самостоятельных классов вместо повторяемых вложенных участников, общий MachineRuntimeContext, API Item/FE и целевое направление Fluid. Gas только направление, без пустых классов. Не вводить общий generic runtime.

Канонические контракты: [контекст](../../../architecture/machines/core/machine-lifecycle.md#machineruntimecontext), [Item](../../../architecture/machines/resources/item/item-port-system.md#сборка-владельца-и-item-runtime), [FE](../../../architecture/machines/resources/energy/energy-port-system.md#energyruntimeparticipant), [Fluid — будущая миграция](../../../architecture/machines/resources/fluid-system.md#целевой-fluid-runtime-при-миграции-lava). Уточняет владение в A.3/A.8.2/A.9.1, не повторно проектирует lifecycle, handlers, NBT или FE-алгоритмы. В A.9.2 остаются конкретные топливо, меню, сеть и визуализация Coal. Счётчики не меняются.

## Дополнительные кандидаты проверок (без окончательных ID)

- Контекст: обязательные операции, отсутствие вызовов конструктора, один экземпляр на BE, живые origin/facing/server/ready, ownerPresent проверяет загруженность и идентичность без force-load, общий publisher.
- Независимая сборка Item из единого набора definitions/rules/topology/routes, отсутствие вызовов hooks, отдельные состояния экземпляров, одна регистрация после сборки; BE делегирует публичный API, не выдаёт raw storage через capability.
- FE: прежние constructors/delegates/hooks, пустые порты, один bind после контроллеров, проверка незавершённого bind до открытия, порядок sync и callback, прежний NBT, сохранение FE-регрессий; независимость Item и FE, общий collector.
- Обычные события через context.capabilityInvalidator, lifecycle исключительно через collector, dirty до публикации, адресный callback только на фактическое изменение; живой owner/endpoint допуск отдельно от policy. Сохранить кандидаты A.8.1/A.8.2/A.9.1; дедупликация в A.10.
- Fluid: будущая миграция — 7 дополнительных типов, адаптация правил, адресных callbacks, маршрутизации, фиксированного размера, физического endpoint и NBT. Новые проверки DISABLED/удерживаемой ссылки, поворота/закрытия и раздельных FE/Fluid реакций согласовать в миграции Lava, не считать частью текущей готовности Coal.

Java, ресурсы, матрица и сборка не изменены, тесты не запускались.
