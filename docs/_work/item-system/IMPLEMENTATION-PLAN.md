# Порядок реализации Item System

Все блоки входят в `feature/item-system`. Это порядок реализации согласованных контрактов, не новая спецификация.

| Блок | Реализация | Проверки по матрице |
|---|---|---|
| 1.1. Базовые типы | ItemPortId, ItemPortMode | ID, MODE |
| 1.2. Правила | ItemPortRule, ItemPortRules | RULE, RULES |
| 1.3. Политики и конфигурация | ItemPortPolicy, ItemPortConfiguration, FixedItemPortPolicy, ConfigurableItemPortPolicy | POLICY, CONFIG, FIXED, CPOL |
| 1.4. Сборка | ItemPortPolicyFactory | FACTORY; итог A.4.7 |
| 2.1. Определения слотов | ItemSlotId, ItemSlotRole, ItemSlotDefinition | ISID, ISROLE, ISDEF |
| 2.2. Хранилище | MachineItemStorage, включая согласованное тихое восстановление | IST, INBT (storage) |
| 3. Маршрутизация | ItemPortRoute, ItemPortRouting, ItemPortRoutingValidator | IRT |
| 4. Логический обработчик | ItemPortHandler, стабильные индексы, операции через переданный TransactionContext | IPH |
| 5. Топология | ItemPortPoint, ItemPortTopology, использование общего WorldPortPoint | ITOP |
| 6. Физический обработчик | ItemEndpointHandler, identity, живые проверки и необратимый отзыв | IEH |
| 7. Runtime | ItemRuntimeParticipant, сборка контура, prepared/ready, bindings, snapshot, события и collector | IRP, IEH, ITOP, MCTX |
| 8. Persistence | save/load участника для item_storage и item_ports; проверки MachineItemStorage, тихая загрузка и независимость FE | INBT в пределах самостоятельного контура |
| 9. Integration | Реальная тестовая BE с EnergyRuntimeParticipant и ItemRuntimeParticipant, реальные capabilities и кеши | IRP-22/29, ITOP-02, MCTX-08, MR-G, остаточные проверки общего Item-контракта |
| 10. Завершение | Javadoc, аудит матрицы, полная регрессия, ревью, актуализация документации, cleanup, PR | A.4.7, применимые A.5–A.9 и исторические регрессии |

Границы компилируемых коммитов определяются зависимостями; при необходимости логически связанные классы объединяются. Не дробить обсуждение на каждый метод. Javadoc и тесты готовить по мере реализации, при завершении сверить целиком. Девять компонентов Core — 196 требований A.4.7; 789 ID всей матрицы — не количество тестовых методов. Сначала сверять существующее покрытие, затем дополнять недостающее. Сохранять существующие проверки FE/Fluid/генераторов, включая исторические 202 и 141; полный clean build и runGameTestServer обязательны.

NBT: общий участник владеет item_storage и item_ports, публичными save/load; хранилище — содержимым и стандартным stacks codec. Подключение save/load участника к конкретному Coal остаётся миграцией Coal. Не переносить специфические обязанности Coal в ItemRuntimeParticipant. Самостоятельные контракты проверять на тестовой BE; различать серверные callbacks и физический unload/reload, дисковую и клиентскую интеграцию. Непроверенные сценарии явно оставить в матрице. Согласованные коды MachinePortDataCodec и его конкретные GUI/сетевые потребители относятся к последующей интеграции Coal; на текущем шаге не менять FE/Fluid кодеки попутно.

## После текущей ветки

1. Coal Generator Mk I — отдельная миграция серверного и клиентского контуров (CG-G, CG-M, CG-N, CG-V и оставшиеся INBT/IRP).
2. Fluid-runtime — последующая адаптация жидкостной подсистемы к общему lifecycle.
3. Lava Generator Mk I — отдельная миграция с регрессиями FE/Fluid.

Имена будущих веток и границы коммитов уточняются при переходе к ним. Порядок не меняет исторические счётчики этапов и не вводит новых контрактов.
