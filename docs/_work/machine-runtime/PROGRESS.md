# Прогресс

База: `bbab3b53172f86efa36be09f9bad5a95364b72ff`. PR #14 слит. Проектирование 10.1.6.A — 10/10. Исторические счётчики проектирования: этап 9 — 20/20, этап 10 — 0/11, аудит 10.1 — 6/10; не пересчитывать по числу методов реализации.

| Блок текущей ветки | Статус |
|---|---|
| Machine Core | Реализация и основные проверки завершены; остаточные проверки ниже |
| Energy и адаптация генераторной базы | Следующий блок |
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

## Следующий шаг — 2. Energy

Перенести существующий EnergyPortTopology.WorldPortPoint в common.machine.WorldPortPoint по [контракту](../../architecture/machines/core/machine-lifecycle.md#worldportpoint), обновить потребителей и тесты FE, затем EnergyRuntimeParticipant и адаптация FE/генераторной базы. Не расширять ветку до Item Core. После завершения Energy — MR-G с минимальным тестовым участником и полная регрессия. Остаточные проверки Machine Core не потерять при закрытии ветки.
