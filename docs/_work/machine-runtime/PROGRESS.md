# Прогресс

База: `bbab3b53172f86efa36be09f9bad5a95364b72ff`. PR #14 слит. Проектирование 10.1.6.A — 10/10. Исторические счётчики проектирования: этап 9 — 20/20, этап 10 — 0/11, аудит 10.1 — 6/10; не пересчитывать по числу методов реализации.

| Блок текущей ветки | Статус |
|---|---|
| Machine Core | Реализация и основные проверки завершены; остаточные проверки ниже |
| Energy: общий WorldPortPoint и самостоятельный участник | Реализация, Javadoc и самостоятельные проверки завершены |
| Energy: адаптация FE-базы | Реализация, статическое ревью и Javadoc завершены; проверки после адаптации генератора |
| Energy: адаптация генераторной базы | Следующий блок |
| Полная регрессия и ревью | При завершении ветки |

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

Тесты участника не подтверждают автоматически каждый ID E-U/E-B/E-L/E-P/E-H/E-N. Пустой набор инвалидаций в fixture считается no-op, как в общем координаторе; проверка предикатов присутствия не равнозначна проверке реального мира или принадлежности хэтча. Полный JUnit и GameTest после адаптации ещё не запускались по предоставленным результатам.

### 2.3. Адаптация FE-базы — checkpoint 2026-12-05

- [ceff14c](https://github.com/Igor098/astral-space/commit/ceff14ced67e6c603f0b390b024f16f79f9a2bba) — реализация AbstractEnergyMachineBlockEntity над AbstractMachineBlockEntity: единственный приватный EnergyRuntimeParticipant, оба конструктора, регистрация даже без портов, делегаты публичного и защищённого API, bind, проверка зависимостей с super, игровое время с проверкой готовности, save/load после super, базовые hooks. Старый handleEnergyChanged удалён; адресное событие передаёт portId.
- [84713ac](https://github.com/Igor098/astral-space/commit/84713ac119b34ce01a2be74d38d6a6c976dd02e1) — Javadoc класса, конструкторов, API и hooks. Статическое ревью полной реализации и документации завершено; замечаний, требующих изменения логики FE-базы, нет.
- Пакет FE/генераторной базы переименован из common.energy.blockentity в common.energy.blockentities, как у Machine Core; при закрытии Energy актуализировать ссылки на исходники и текущие имена пакетов в постоянной документации, сохраняя исторические привязки к коммитам.
- Реализован hook isEnergyEndpointPresent(EnergyPortId, WorldPortPoint): обязательные ненулевые аргументы, по умолчанию совпадение мировой позиции точки с позицией владельца. Проверки ownerPresent, актуальной геометрии и identity binding остаются в участнике. Удалённые endpoints требуют специализированной проверки присутствия/принадлежности независимо от доступности передачи. Зафиксировать точный hook в постоянном контракте при закрытии Energy.
- Компиляция и тесты FE-базы ещё не подтверждены. В AbstractGeneratorBlockEntity остаются конфликтующие с final API методы lifecycle, getFacing и FE-делегаты; это промежуточное состояние до этапа 2.4. Результат 36/36 относится к самостоятельным тестам участника до этой адаптации. Повторить их вместе с регрессией.

## Следующий шаг — 2.4. Адаптация генераторной базы

- Убрать дублирование общего FE/lifecycle в AbstractGeneratorBlockEntity, передав правила и топологию в полный конструктор FE-базы. Использовать общий компонент и политику при сборке существующих контроллеров; привязать операции один раз при наличии портов. Проверка зависимостей: super, затем requireGenerationProcess.
- Сохранить специализированные алгоритмы, процесс, бюджет, распределитель, Push, статистику, редстоун, совместимость Coal/Lava. synchronizeEnergyTransferPorts вызывает refreshAvailablePorts без требования OPEN и без передачи энергии. Генератор сохраняет redstone_control_mode и generation_process; общие energy и energy_ports уже принадлежат участнику FE-базы.
- Проверить все потребители переименованного пакета, существующие unit/GameTest и моделируемые удалённые порты (в частности GameTestRemotePortGenerator): при необходимости добавить в тестовую fixture специализированную реализацию isEnergyEndpointPresent, не ослабляя production-контракт. Не подменять проверку identity предикатом доступности.
- После адаптации — интеграционные проверки FE-базы/генераторов, MR-G с минимальным тестовым участником, остаточные проверки Machine Core, полный JUnit и GameTest, актуализация постоянной документации. Item Core и реальный ItemRuntimeParticipant остаются вне текущей ветки.
