# Трассируемость A.5

Рабочий контроль охвата. Согласованные границы отличаются от новых предложений; номера ниже — локальные метки, не ID тестов и не ADR.

| Метка | Источник / требование | Целевой пункт | Состояние |
|---|---|---|---|
| S01 | item-system A.2.2: устойчивый логический ID слота внутри владельца | A.5.1 | API согласован и перенесён в [канонический A.5.1](../../architecture/machines/resources/item/item-storage-system.md#a51-itemslotid); коммит просмотрен владельцем без сообщённых замечаний |
| S02 | item-system, ADR 030: INPUT/OUTPUT роли; SERVICE внешний маршрут; BOTH/BIDIRECTIONAL пока не требуется | A.5.2 | API согласован и перенесён в [канонический A.5.2](../../architecture/machines/resources/item/item-storage-system.md#a52-itemslotrole); коммит просмотрен владельцем без сообщённых замечаний |
| S03 | item-system: ItemSlotDefinition(id,role,capacity,acceptedItem), фактический ресурс | A.5.3 | API согласован, [канонический A.5.3](../../architecture/machines/resources/item/item-storage-system.md#a53-itemslotdefinition); коммит просмотрен владельцем без сообщённых замечаний |
| S04 | open-questions: max stack, фактическое API, копирование, commit/rollback и root commit | A.5.4–5 | Правило эффективной вместимости согласовано; [статический аудит A.5.4](../../architecture/machines/resources/item/item-storage-system.md#a54-аудит-neoforge-211145) принят; ревью аудита пройдено; [вместимость и фильтрация A.5.5.3](../../architecture/machines/resources/item/item-storage-system.md#a553-вместимость-и-фильтрация) согласованы, коммит просмотрен владельцем; [транзакционные операции A.5.5.4](../../architecture/machines/resources/item/item-storage-system.md#a554-транзакционные-операции) согласованы, ревью ожидается; конкретные решения A.5.5.5–9 открыты |
| S05 | ADR 030: хранилище владеет ресурсами, не знает портов, мира, runtime | A.5.5 | Граница согласована; [структура и конструкторы A.5.5.1](../../architecture/machines/resources/item/item-storage-system.md#a551-структура-класса-поля-и-конструкторы) согласованы, коммит просмотрен владельцем; [индексы и поиск A.5.5.2](../../architecture/machines/resources/item/item-storage-system.md#a552-определения-слотов-индексы-и-поиск) согласованы, коммит просмотрен владельцем |
| S06 | Coal A.1: FuelValues, отсутствие остатка, ёмкость 64 предварительна, извлечение в переданном контексте | A.5.3–5 | Сохранить границы; извлечение в переданном контексте согласовано в A.5.5.4, проверка пригодности топлива и производственная транзакция остаются у владельца |
| S07 | A.3/A.4: lifecycle, политики, маршрутизация отдельно, не raw capability | A.5.5–6 | Сохранить контракты |
| S08 | open-questions A.5: тихое восстановление; полный NBT остаётся A.9 | A.5.5–6 | Тихая загрузка NeoForge подтверждена статически; безопасный контракт открыт |
| S09 | implementation-plan A.10 и правила матрицы | A.5.6 | Не дублировать 561 существующий ID |

Источники: [Item-архитектура](../../architecture/machines/resources/item/item-system.md), [ADR 030](../../architecture/machines/decisions/AS-MACHINE-030.md), [Coal](../../architecture/machines/generators/coal-generator-mk1.md), [открытые вопросы](../../architecture/machines/open-questions.md), [план](../../architecture/machines/implementation-plan.md). Исторические спецификации доступны по ссылкам в [README](README.md).
