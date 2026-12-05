# Прогресс

База: `bbab3b53172f86efa36be09f9bad5a95364b72ff`. PR #14 слит. Проектирование 10.1.6.A — 10/10. Исторические счётчики проектирования: этап 9 — 20/20, этап 10 — 0/11, аудит 10.1 — 6/10; не пересчитывать по числу методов реализации.

| Блок текущей ветки | Статус |
|---|---|
| Machine Core | Реализация и основные проверки завершены; остаточные проверки ниже |
| Energy: общий WorldPortPoint и самостоятельный участник | Реализация, Javadoc и самостоятельные проверки завершены |
| Energy: адаптация FE-базы | Реализация, Javadoc, статическое ревью и существующая регрессия завершены |
| Energy: адаптация генераторной базы | Реализация, Javadoc, статическое ревью и существующая регрессия завершены |
| Energy: дополнительные интеграционные проверки | Завершены; аудит покрытия и ограничения ниже |
| Полная регрессия и ревью | clean build и GameTest пройдены повторно после исправления NBT; финальная фиксация на ревью |

## 1. Machine Core — checkpoint 2026-12-03

- Production: [51f2617](https://github.com/Igor098/astral-space/commit/51f26170159d925529c3552abb1cfd9c76d4c017) — MachineRuntimeState, MachineRuntimeParticipant, MachineRuntimeContext, AbstractMachineBlockEntity (пакет common.machine.blockentities). Статическое ревью завершено.
- Тесты: [a009556](https://github.com/Igor098/astral-space/commit/a0095560f728af79e03c855be5b1ecdff9955579) — AbstractMachineBlockEntityTest, AbstractMachineRuntimeGameTests и регистрация GameTest; MachineRuntimeContextTest в предыдущем коммите.
- По сообщению владельца: MachineRuntimeContextTest 2/2, AbstractMachineBlockEntityTest 23/23, новые GameTest MC01–MC23 23/23; весь GameTestServer 149/149 required tests passed, 3.253 s. Полный результат JUnit отдельно не предоставлен; повторить полный прогон при завершении ветки. Ассистент тесты локально не запускал.

### Связь с матрицей

| Группа | Проверки |
|---|---|
| M-U | Worldless JUnit (регистрация, identity, исходное состояние, независимость); MC01–MC03 (порядок, пустая машина, штатный lifecycle) |
| M-L | JUnit mL01/mL11; MC01–MC06 (допуск, порядок, повторное открытие, пустой runtime) |
| M-E | JUnit mE01_mE14; MC04–MC07, MC14–MC16, MC19–MC21, MC23 (ошибки, обратный cleanup, suppressed, публикация, запрет reopen, super.setRemoved) |
| M-R | JUnit reentry из проверки зависимостей; MC08–MC09 (reentry из участников) |
| M-C | JUnit mC01_mC10; MC10–MC16, MC18–MC22 (дедупликация, порядок, immutable, unloaded, ошибки, обычная публикация и реальный BlockCapabilityCache) |
| M-F | JUnit mF01/mF02/mF04; MC01, MC09, MC17–MC21 (поворот, допуск, порядок, ошибки) |
| MCTX | 2 теста контракта, JUnit mctx03–06, MC01/MC10/MC12/MC13/MC22; композиция MCTX-07/08 при адаптации FE и последующей интеграции Item |

Ограничения: тесты без мира не заменяют ClientLevel (прямые клиентские ветки M-U08/M-L01/M-C11 остаются непроверенными); проверка unload/reopen через callbacks не равнозначна выгрузке чанка с дисковым IO. MC22 проверяет реальный кеш с null capability, а живые FE handlers и совместный ресурсный runtime проверяются на следующем блоке. Проверки super.onChunkUnloaded и исключений самого super не имеют отдельной наблюдаемой fault-injection в текущей fixture. Не объявлять все ID матрицы индивидуально пройденными только по общему счётчику методов. Продуктовый код не менять ради искусственной тестируемости.

## 2. Energy — промежуточный checkpoint 2026-12-04

### 2.1. Общий WorldPortPoint — завершено

- [359f443](https://github.com/Igor098/astral-space/commit/359f443a36a8cc7522831cfc3f0374b742e3b6ea): Javadoc Machine Core; перенос общего WorldPortPoint в common.machine, обновление EnergyPortTopology, AbstractGeneratorBlockEntity и тестов топологии.
- WorldPortPoint — неизменяемое значение мировой позиции и внешней стороны, общее для ресурсных подсистем. Пять проверок вынесены в WorldPortPointTest. По сообщению владельца тесты после переноса прошли. ITOP-01 и перенос существующих FE-проверок (ITOP-10) выполнены на этом шаге; независимую композицию FE/Item (ITOP-02) проверить после реализации Item. Полная регрессия в конце ветки остаётся обязательной.

### 2.2. EnergyRuntimeParticipant — завершено

- Production: [1902b1a](https://github.com/Igor098/astral-space/commit/1902b1a252d34a6463a01695395e8c31b4b6ec48) — самостоятельный участник, валидация rules/topology, одноразовый bind, prepared/ready, физические привязки, snapshot, события, lifecycle, NBT.
- [8fee634](https://github.com/Igor098/astral-space/commit/8fee634bd75106a0a8dbdfc681ae9f6621ccf386) — перемещение в согласованный пакет common.energy.runtime, Javadoc. Статическое ревью завершено.
- [7131a67](https://github.com/Igor098/astral-space/commit/7131a67ab3c1524a2bd5435a7b9875fb9b1fc249) — EnergyRuntimeParticipantTest. По сообщению владельца 36/36 unit-тестов прошли. Ассистент Gradle не запускал. В этой fixture используются реальные FE-компонент, policy, topology и handlers, управляемый MachineRuntimeContext, без мира, Mockito и reflection.
- Уточнение реализации обычного configuration callback: после записи нового режима сначала markDirty, затем transfer sync, согласование snapshot/публикация, затем onConfigurationChanged. Порядок принят при реализации; при закрытии Energy согласовать соответствующую формулировку постоянной документации с кодом. Сохранены раздельные dirty и визуальные уведомления; новых callbacks или механизма rollback не вводилось.

### Связь самостоятельных проверок с матрицей

| Группа | Проверено на участнике / осталось |
|---|---|
| E-U | Валидация capacity, null, rules/topology, DISABLED, FIXED/CONFIGURABLE, отсутствие вызовов зависимостей при конструировании; отдельно проверить конструкторы и hooks FE-базы |
| E-B | Отложенный bind, null, повторный bind, пустой контур, использование общих операций и сохранение инфраструктуры; проверить делегирование и проверку зависимостей владельца |
| E-L | Prepared/ready, open/close/reopen, поворот, частичная подготовка, продолжение cleanup и suppressed; реальные переходы общего координатора с FE проверить интеграционно |
| E-P | INPUT/OUTPUT/DISABLED, живые разрешения, no-op/запрещённый режим, стабильность handler, появление/исчезновение предоставления; реальные capability-запросы и кеши остаются интеграционными |
| E-H | Отзыв при close/rotation/replacement, сохранение неизменившейся привязки, ownerPresent/endpointPresent, временная недоступность; реальная замена BE и выгрузка владельца требуют GameTest |
| E-N | Строгий long, clamp, defaults, повреждённые режимы/секции, FIXED, тихое восстановление и отсутствие runtime-данных; проверить владение секциями NBT на FE-базе и генераторе |
| MCTX, MR-G | Самостоятельная fixture не заменяет композицию участников с общим координатором; оставить до интеграции |

Тесты участника не подтверждают автоматически каждый ID E-U/E-B/E-L/E-P/E-H/E-N. Пустой набор инвалидаций в fixture считается no-op, как в общем координаторе; проверка предикатов присутствия не равнозначна проверке реального мира или принадлежности хэтча. Результаты последующей регрессии приведены в checkpoint 2.4 ниже.

### 2.3. Адаптация FE-базы — checkpoint 2026-12-05

- [ceff14c](https://github.com/Igor098/astral-space/commit/ceff14ced67e6c603f0b390b024f16f79f9a2bba) — реализация AbstractEnergyMachineBlockEntity над AbstractMachineBlockEntity: единственный приватный EnergyRuntimeParticipant, оба конструктора, регистрация даже без портов, делегаты публичного и защищённого API, bind, проверка зависимостей с super, игровое время с проверкой готовности, save/load после super, базовые hooks. Старый handleEnergyChanged удалён; адресное событие передаёт portId.
- [84713ac](https://github.com/Igor098/astral-space/commit/84713ac119b34ce01a2be74d38d6a6c976dd02e1) — Javadoc класса, конструкторов, API и hooks. Статическое ревью полной реализации и документации завершено; замечаний, требующих изменения логики FE-базы, нет.
- Пакет FE/генераторной базы переименован из common.energy.blockentity в common.energy.blockentities, как у Machine Core; при закрытии Energy актуализировать ссылки на исходники и текущие имена пакетов в постоянной документации, сохраняя исторические привязки к коммитам.
- Реализован hook isEnergyEndpointPresent(EnergyPortId, WorldPortPoint): обязательные ненулевые аргументы, по умолчанию совпадение мировой позиции точки с позицией владельца. Проверки ownerPresent, актуальной геометрии и identity binding остаются в участнике. Удалённые endpoints требуют специализированной проверки присутствия/принадлежности независимо от доступности передачи. Зафиксировать точный hook в постоянном контракте при закрытии Energy.
- На момент завершения 2.3 компиляция зависела от удаления конфликтующих с final API методов генератора. Эти конфликты устранены в 2.4; результаты существующей регрессии ниже.

### 2.4. Адаптация генераторной базы — checkpoint 2026-12-05

- [b88866c](https://github.com/Igor098/astral-space/commit/b88866c3f0877efd31f91790c831c0d8f83490eb) — AbstractGeneratorBlockEntity передаёт ёмкость, rules и topology в FE-базу, использует общий EnergyComponent и policy, создаёт прежние специализированные контроллеры, привязывает dispatcher только при наличии портов. Проверка зависимостей: super, затем requireGenerationProcess; synchronizeEnergyTransferPorts делегирует refreshAvailablePorts без требования OPEN. Удалено дублирование lifecycle, bindings, policy, конфигурации, snapshot и FE NBT. Сохранены алгоритмы производства, Push/Pull, распределения, бюджета и редстоуна, секции redstone_control_mode и generation_process. Статическое ревью завершено.
- [3074d68](https://github.com/Igor098/astral-space/commit/3074d680504e24c213bcfb1c21e74588bfbd743a) — актуализация Javadoc и удаление лишних импортов; функциональный код не изменён.
- При первом запуске compileTestJava выявлены три обращения к protected getFacing() из AbstractGeneratorBlockEntityTest после переноса метода в другой пакет. Предложено использовать обёртку в тестовом наследнике TestGenerator, не менять protected final production API. Владелец сообщил об исправлении и успешном полном прогоне JUnit; точное число тестов не предоставлено. Исправление опубликовано в [0acbe29](https://github.com/Igor098/astral-space/commit/0acbe2963057ce3f67439b2863d16b942260e8b7): тестовый наследник предоставляет facing(), три обращения заменены; production API не расширен.
- По предоставленному логу GameTestServer: **149/149 required tests passed**, 2.389 s, 10:23:31. Это регрессия существующих сценариев после адаптации, не подтверждение всех новых ID матрицы. Ассистент Gradle не запускал.
- Coal и Lava сохраняют прежнюю production-инфраструктуру; миграция конкретных машин не входит в эту ветку. G-57 с синтетическим удалённым портом прошёл в общем прогоне; это не подтверждает наличие настоящего удалённого endpoint. Если дополнительные тесты требуют его физического обработчика, использовать специализированный hook в тестовой fixture, не ослаблять production-контракт.

### 2.5. Дополнительные интеграционные проверки — checkpoint 2026-12-05

- [f1dda9f](https://github.com/Igor098/astral-space/commit/f1dda9f74ef677748d608e4bec534246818d39e1) — AbstractEnergyMachinePortIntegrationTest (10 JUnit), AbstractEnergyMachineIntegrationGameTests (FE01–FE09 и MR01–MR10, 19 GameTest), одна строка регистрации в AstralSpaceGameTestMod. Проверены опубликованные тестовые исходники, регистрации и diff; production-файлы не изменены.
- По сообщению владельца: 10/10 новых JUnit; GameTest FE Integration — 158/158 required tests passed (3.383 s, 10:38:50); после добавления MR-G — 168/168 required tests passed (3.151 s, 10:46:31). Ассистент Gradle не запускал. Полный счётчик JUnit проекта не предоставлен.
- FE fixture — настоящая серверная BE, общий EnergyComponent и зарегистрированные Capabilities.Energy.BLOCK; FRONT/TOP INPUT, BACK OUTPUT, все три configurable. Дополнительная capacity-only машина и detached fixture без bind. MR-G использует ту же инфраструктуру, второй участник зарегистрирован после FE; это ProbeParticipant, не production ItemRuntimeParticipant.

#### Аудит E-U–E-N (87 требований)

| ID | Проверки и уровень доказательства |
|---|---|
| E-U01–05 | Новые JUnit shouldCreateEmptyFixedContourWithoutBinding, shouldUseFullConstructorWithSharedEnergyRulesPolicyAndTopology, shouldRejectInvalidFullConstructorArguments; прежние FE/participant JUnit |
| E-U06–11 | shouldSupportFixedAndConfigurablePortModesWithoutCallingHooksDuringConstruction: пять вариантов правил; shouldUseDefaultStructureAvailabilityAndEndpointPresenceHooks; FE01–FE02 проверяют рабочий configurable INPUT/OUTPUT |
| E-U12–13 | shouldCreateEmptyFixedContourWithoutBinding, FE07: отсутствие необходимости bind и штатное открытие пустого FIXED контура |
| E-B01–05 | shouldDelegateBindingExactlyOnceWithoutOpeningOrTransferringEnergy, shouldRequireBindingBeforeOpeningMachineWithDeclaredPorts; самостоятельный participant bind; FE08 проверяет отсутствие bind в ServerLevel и восстановление после корректировки зависимостей |
| E-B06–10 | JUnit bind без доступа/передачи, participant shouldUseSharedBufferAndLiveInputOutputPolicy, shouldCloseAndReopenWithoutReplacingPersistentEnergyInfrastructure, FE01/FE04. Отсутствие физических bindings сразу после bind и сохранение идентичности приватных логических handlers подтверждаются структурой реализации и косвенным поведением, не прямым чтением приватной карты. Не вводить reflection или production getters ради проверки |
| E-L01–10 | FE04/FE07/FE08/FE09, MR01–MR03/MR06: фактические CLOSED/OPENING/OPEN/CLOSING, допуск при повороте, prepared и политика. Пустой набор доступных выходов после close также проверен participant JUnit; G01/G08/G09 проверяют генераторный lifecycle |
| E-L11–12 | participant shouldCleanPartiallyPreparedParticipantAfterOpenFailure, shouldContinueCloseAfterCollectorFailureAndSuppressTransferFailure, shouldAvoidSelfSuppressionWhenCloseStepsThrowSameInstance; G09, MC05–MC07, MR04–MR05. Fault injection для cleanup самого Energy и агрегации координатором проверены на соответствующих уровнях, не одной комбинированной fixture |
| E-P01–04 | FE01, FE02: реальные INPUT/OUTPUT, разрешения, общий буфер, commit/rollback |
| E-P05–08 | G10–G13, G16–G17, FE01/FE03 и participant JUnit: неизвестная/unsided точка, отсутствие capability для DISABLED, повторный запрос |
| E-P09–11,14,16 | FE02: INPUT↔OUTPUT, прежний handler, актуальная политика, отсутствие инвалидации реального кеша, no-op |
| E-P12–13,15,17–19 | FE03 и G22–G25: cached handler/null, инвалидация, повторное включение без отзыва неизменной привязки, чтение и запрет передачи через DISABLED |
| E-H01–06,12 | FE04, G04–G08, MR03 и participant JUnit: отзыв, нулевые чтения/операции, reopen без оживления старых handlers. E-H12 — callback-level, не физическая выгрузка чанка |
| E-H07–09 | FE05, MR07, G68–G75: поворот, отзыв отключённого порта, обратный поворот, сохранение вертикальной привязки |
| E-H10–11,13 | G85 и FE06, MR10; participant explicit replacement / owner and physical presence / close-reopen tests: замена endpoint на той же точке, новый BE, необратимый отзыв. Identity карты проверяется поведением и статическим ревью |
| E-N01–04 | 34 прежних FE JUnit, U43–U50, новые shouldRoundTripAllSupportedModesAndEnergyThroughFeBaseSilently, shouldIgnoreSavedModesForFixedInputPort, shouldCreateEmptyFixedContourWithoutBinding |
| E-N05–14 | Новые round-trip всех режимов, shouldRestoreFreshDefaultInputAndRejectForbiddenOutput; U53–U69, participant NBT-тесты: строгие типы/имена, defaults, unknown IDs, повторный load |
| E-N15–20 | U50–U51/U76–U79, прежние FE и participant JUnit, новые round-trip JUnit и MR10: тихий load, без открытия/синхронизации, только сохраняемые данные, восстановленный экземпляр до открытия. Отсутствие приватных runtime-данных оценивается по NBT и поведению |

E-U/E-B/E-L/E-P/E-H/E-N сопоставлены с существующими проверками, не объявляются 87 независимыми исполненными тестами. Новых дублирующих сценариев для текущей серверной FE-архитектуры по итогам аудита не требуется.

#### MR-G и MCTX

| ID | GameTest |
|---|---|
| MR-G01–03 | MR01: реальная установка, Energy подготовлен до второго участника, общий gate, независимые ресурсы |
| MR-G04–05 | MR02: общий collector, одна публикация, состояние обоих контуров уже согласовано |
| MR-G06–09 | MR03: обратный порядок, закрытый gate, отзыв, reopen, удаление/super |
| MR-G10–12 | MR04–MR05: частичное открытие, ошибки закрытия, suppressed, запрет reopen при неуспешной очистке |
| MR-G13–14 | MR06: согласование обоих до публикации и внешний gate при повороте |
| MR-G15 | MR07: реальный поворот, неизменная вертикальная FE/тестовая привязка |
| MR-G16–17 | MR08: аварийное закрытие, сохранение нового FACING |
| MR-G18 | MR09: удалённая незагруженная позиция, отсутствие публикации и наблюдаемой загрузки чанка |
| MR-G19–20 | MR10: NBT до открытия, новый владелец, старые привязки отозваны |
| MCTX-01–06 | MachineRuntimeContextTest, AbstractMachineBlockEntityTest и MC01–MC23; MR01/MR06 дополнительно подтверждают актуальность/независимость контекста и общий owner |
| MCTX-07 | FE unit/integration, E-U–E-N и статическое ревью делегирования |
| MCTX-08 | MR01–MR10 подтверждают общий lifecycle/collector и независимость FE и тестового участника. Реальные Energy+Item зависимости/handlers — последующая интеграция, не засчитывать как полностью подтверждённую |

#### Границы итогового покрытия

- M-U08/M-L01/M-C11 с настоящим ClientLevel отдельно не исполнены; worldless JUnit не равнозначен клиентскому миру. Реальная клиентская интеграция остаётся последующим этапом.
- Выгрузка и reopen проверены lifecycle callbacks; полный дисковый unload/reload и перезапуск сервера не тестировались. Реальные удалённые хэтчи и ITOP-02 остаются будущими проверками.
- Исключения самого super.onChunkUnloaded и других super callbacks не имеют отдельной fault-injection. MR09/MC13 проверяют отсутствие наблюдаемой загрузки, а не инструментальную трассировку всех запросов чанков.
- Вторая подсистема MR-G — тестовая модель, не реализация Item; IRP-22/IRP-29 требуют будущей реальной интеграции. Не расширять текущую ветку реализацией Item или миграцией конкретных Coal/Lava.
- Не объявлять весь объём 789 ID выполненным. Не считать непроверенные клиентские/дисковые/многоблочные сценарии пройденными; сохранить ограничения в постоянной матрице.

## Итоговая регрессия и финальное ревью — 2026-12-05

Владелец подтвердил успешное выполнение `./gradlew clean build` и `./gradlew runGameTestServer` после 5ce9c9f. Предыдущий численный лог 168/168, 3.151 s; численный отчёт того повторного прогона не предоставлен. Ассистент Gradle не запускал.

Постоянные документы актуализированы: Machine Core, FE-runtime, hook endpointPresent, dirty-порядок, пакеты, адаптация генератора и фактическое покрытие матрицы. Исторические результаты и ID не изменены.

Замечание NBT закрыто статическим ревью [da368b7](https://github.com/Igor098/astral-space/commit/da368b72b2b30b0e12a14cdb32e17b3d17fc4edd): оба метода проверяют null, затем requireGenerationProcess, затем super. Согласованный контракт сохранён. По указанию владельца из постоянных технических спецификаций удалены прежние реализации уже реализованных Machine Core/FE/генератора; действующие инварианты перенесены в актуальные разделы, прежние anchors сохранены. Состояние ещё не мигрированных конкретных машин и спецификации будущих подсистем, история ADR и результаты матрицы сохранены. После исправления NBT и очистки документации на `02a22e58f6b74948548ff3b9db01342028b4e48b` владелец подтвердил успешные `clean build` и `runGameTestServer`: **168/168 required tests passed**, 2.311 s, 12:26:38 (2026-12-05). Полный счётчик JUnit не предоставлен; ассистент Gradle не запускал. Реализация и регрессия текущей ветки завершены; ограничения покрытия выше сохраняются. `_work` сохранить до завершения ревью и удалить отдельным cleanup-коммитом.
