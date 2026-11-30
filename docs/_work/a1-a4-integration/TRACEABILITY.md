# Матрица прослеживаемости A.1–A.4

Строки T01–T04 перенесены в объёме коммита 01 (для T03 связанное уточнение ADR отдельно); остальные ожидают переноса. 01 просмотрен владельцем без сообщённых замечаний; T06–T07 перенесены в 02, просмотрены владельцем без сообщённых замечаний; T08 перенесён в 03, просмотрен владельцем без сообщённых замечаний; T09–T12 и часть T17 перенесены в 04, просмотрены владельцем без сообщённых замечаний; T13–T14 и сценарии 4–5 T17 перенесены в 05, просмотрены владельцем без сообщённых замечаний; T15 и уточнение ADR 025 по T03 перенесены в 06, просмотрены владельцем без сообщённых замечаний; T05/T16 и NBT-часть T17 перенесены в 07, просмотрены владельцем без сообщённых замечаний; T18–T23 перенесены в 08, ревью 08 ожидается. После каждого коммита уточнить конечные пути/заголовки, SHA и статус (ожидает → перенесено/проверено → принято владельцем). Статус «перенесено» не означает реализацию Java или тестов. Исходные ссылки: [сводка](sources/Astral_Space_Stage10_A1-A4.md), [A.3](sources/Astral_Space_A3_Machine_Lifecycle.md), [PR #8, SHA 9cd0bcf](https://github.com/Igor098/astral-space/commit/9cd0bcfc6568d950b60d207339ebf0f98db9c665). Пути целей относительно docs/architecture/machines.

| ID | Источник и обязательное содержание | Цель / коммит | Статус |
|---|---|---|---|
| T01 | A.1.1 / 031: 10k фактически, 40k целевые, 40/80 FE/t; Lava без изменений; FULL-TICK-OR-PAUSE, Push/Pull, redstone и fail-fast | Game Design, coal-generator-mk1 / 01 | Перенесено в 01; 01 просмотрен владельцем, замечаний не сообщено |
| T02 | A.1.2 / 031: пять граней, порядок, ID и ZERO offset, LEFT/EAST при NORTH, FRONT отсутствует, независимость Energy/Item, defaults, SERVICE и GUI | Game Design, coal-generator-mk1 / 01 | Перенесено в 01; 01 просмотрен владельцем, замечаний не сообщено |
| T03 | A.1.3 / 031: FuelValues, без remainder, один слот, private tryConsumeFuel, ровно 1 и переданная транзакция, цикл, dirty, calculateTotalBurnTime, порог 8000, визуальный hook | coal-generator-mk1, ADR 025 / 01,06 | Контракт Coal перенесён в 01 (просмотрен владельцем); связанное уточнение ADR 025 перенесено в 06 (просмотрен владельцем); детальный NBT перенесён в 07, ревью ожидается |
| T04 | A.1.3 / 031: удалить старые FE-поля и OUTPUT_*, ticker, событийное согласование, не удалять общие старые компоненты до Lava | coal-generator-mk1 / 01 | Перенесено в 01; 01 просмотрен владельцем, замечаний не сообщено |
| T05 | A.1.4 / 031: эталон Lava, NBT предварительные ключи, codec, Set, server validation, redstone, ContainerData, LOW/HIGH, ResourceHandlerSlot, статусы, preview/ModelData и визуальные зависимости | coal-generator-mk1, persistence, visual / 07 | Перенесено в 07 (полный исходный раздел, тематические связи); 07 просмотрен владельцем, замечаний не сообщено |
| T06 | A.2.1 / 030: 18 компонентов, 9 окончательных, 9 предварительных, Energy+Fluid как ориентиры, без generic-обобщения | item-system, ADR 030 / 02 | Перенесено в 02 (item-system, ADR 030); 02 просмотрен владельцем, замечаний не сообщено |
| T07 | A.2.2–5 / 030: slot ID/role/definition/storage, маршруты, handlers, endpoint и NBT как предварительные контракты; не raw capability | item-system / 02 | Перенесено в 02 (item-system, ADR 030); 02 просмотрен владельцем, замечаний не сообщено |
| T08 | A.3.1 / 029: новая иерархия, причины выбора, ответственность трёх уровней, мультиблоки, без FE машины | machine-architecture, ADR 029 / 03 | Перенесено в 03 (machine-architecture, ADR 029; границы 023/024 уточнены); 03 просмотрен владельцем, замечаний не сообщено |
| T09 | A.3.2 / 029: MachineRuntimeParticipant, MachineRuntimeState, Consumer<BlockPos>, порядок, identity и регистрация | machine-lifecycle / 04 | Перенесено в 04 (machine-lifecycle, полный исходный раздел); 04 просмотрен владельцем, замечаний не сообщено |
| T10 | A.3.3 / 029: полный API AbstractMachineBlockEntity, поля/флаги, null, context, facing, validation | machine-lifecycle / 04 | Перенесено в 04 (machine-lifecycle, полный исходный раздел); 04 просмотрен владельцем, замечаний не сообщено |
| T11 | A.3.4 / 029: open/close, частично открытый участник, suppressed, reentry, reopenBlocked, super даже при ошибке, не сбрасывать ресурсы | machine-lifecycle / 04 | Перенесено в 04 (machine-lifecycle, полный исходный раздел); 04 просмотрен владельцем, замечаний не сообщено |
| T12 | A.3.5 / 029: поворот, неизменные/отозванные привязки, общий collector, LinkedHashSet/immutable/no-force-load, ошибки, открытый INPUT↔SERVICE | machine-lifecycle / 04 | Перенесено в 04 (machine-lifecycle, полный исходный раздел); 04 просмотрен владельцем, замечаний не сообщено |
| T13 | A.3.6.1–3 / 029: два конструктора FE, поля, bind, обязательный DISABLED у владельца, private inner EnergyRuntimeParticipant, полный public/protected/private API, hooks и разделение обязанностей | energy-system, energy-port-system, generator-system, ADR 023/024 / 05 | Перенесено в 05 (дословный контракт A.3.6, тематические связи); 05 просмотрен владельцем, замечаний не сообщено |
| T14 | A.3.6.4 / 029: prepared vs ready, таблица состояний, open/close/rotation, exposed snapshot, INPUT или OUTPUT, идентичность endpoint, живые проверки, чтения disabled, окончательный отзыв | energy-system, energy-port-system / 05 | Перенесено в 05 (дословный контракт A.3.6, тематические связи); 05 просмотрен владельцем, замечаний не сообщено |
| T15 | A.3.6 / 029: Consumer/Storage, хэтчи, redstone, выходной контроллер и сохранение действующих алгоритмов | energy-output, multiblock, redstone, ADR 027 / 06 | Перенесено в 06 (energy-output, multiblock, redstone, ADR 027; схемы energy-system в 05); 06 просмотрен владельцем, замечаний не сообщено |
| T16 | A.3.6.5 / 029: FE + energy_ports в FE-базе, generator redstone/process, strict LongTag, defaults/disabled, silent restore, require process до super, не сохранять runtime | persistence-and-networking / 07 | Перенесено в 07 (полный исходный раздел, тематические связи); 07 просмотрен владельцем, замечаний не сообщено |
| T17 | Второй файл A.3, сценарии 1–10: открытие, загрузка, tick, FE-handler, поворот, collector, выгрузка, ошибка, открытые вопросы. Примеры не новый API | machine-lifecycle и тематические ссылки / 04–07 | Сценарии 1–3,6–10 перенесены в 04 (просмотрен владельцем); 4–5 перенесены в 05 (просмотрен владельцем); NBT детали перенесены в 07 (07 просмотрен владельцем, замечаний не сообщено) |
| T18 | A.4.1 / 030: ItemPortId и Mode, validation, case-sensitive, no ordinal, SERVICE, unknown vs absent | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T19 | A.4.2 / 030: Rule/Rules, defensive copies, FIXED/CONFIGURABLE, порядок, пустые, owner-level DISABLED | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T20 | A.4.3 / 030: ItemPortPolicy, unknown/null, независимая доступность, short circuit, отсутствие мутаций | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T21 | A.4.4 / 030: Configuration, snapshot, changeMode, callback after write, исключение без rollback, restoreModes, partial update | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T22 | A.4.5 / 030: Fixed/Configurable, deep copies, known guard, provider, fail-closed, исключения, no caching | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T23 | A.4.6 / 030: factory Result, fixed/configurable, пустые, independent, silent, no DISABLED check | item-port-system / 08 | Перенесено дословно в 08 (item-port-system.md); ревью ожидается |
| T24 | A.3.7 / полная coal-stage10-test-matrix: 184 ID; fixtures, 202 исторических сценария и полная регрессия | test-matrix / 09 | Ожидает |
| T25 | A.4.7 / полная матрица: 196 ID; 141 существующий метод регрессии, не 195 | test-matrix / 10 | Ожидает |
| T26 | Сводка разделы 1,5, старый implementation-plan/open-questions: счётчики, A.5–10, неполные исторические сведения, будущая последовательность | implementation-plan, open-questions / 11 | Ожидает |
| T27 | PR #8 README/manifest/references, существующие 181 ID и ADR 001–028, исторические проверки, новый реестр и источники | README, references, glossary, manifest, matrix / 12 | Ожидает |

## Контроль охвата 18 файлов старой ветки

- Новые черновые ADR 029/030/031 → T01–T23 (031 как источник, не автоматически новый ADR).
- Изменённые ADR 021/023/024/025/027 → T05, T08, T13–T16.
- machine-architecture, energy-system, item-system, persistence-and-networking → T06–T16.
- coal-stage10-test-matrix и test-matrix → T24–T25,T27.
- implementation-plan и open-questions → T26.
- README и DOCUMENTATION-MANIFEST → T27.

## Проверенные контрольные числа до интеграции

Матрица PR #8: A.3 M-U 10, M-L 13, M-E 16, M-R 8, M-C 15, M-F 15, E-U 13, E-B 10, E-L 12, E-P 19, E-H 13, E-N 20, MR-G 20 = 184. A.4 ID 12, MODE 7, RULE 17, RULES 30, POLICY 8, CONFIG 42, FIXED 20, CPOL 29, FACTORY 31 = 196. Итого 380 уникальных новых ID; текущие 181, коллизий 0; целевой объединённый набор 561. Это идентификаторы требований, не число выполненных тестов. Сохранить конкретные строки и смысл, а не только счётчики. Финальный аудит должен проверить точные множества ID и содержимое.

Полнота переноса пока не доказана: эта матрица — рабочая карта контроля, не замена построчной сверке исходных контрактов.
