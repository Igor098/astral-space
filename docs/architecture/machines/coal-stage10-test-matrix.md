# Проектная матрица этапа 10 — A.3 и A.4

**Статус:** согласованное проектирование, не результаты выполнения. 2026-11-28. Сценарии могут объединяться в параметризованные тесты/assertAll; число ID не равно числу методов. Без reflection или production hooks исключительно для тестов. Исторические результаты этапа 9 — [test-matrix.md](test-matrix.md).

## A.3 — общий lifecycle и адаптация FE

[ADR 029](decisions/AS-MACHINE-029.md). Фикстуры TestMachine, RecordingRuntimeParticipant, FailingRuntimeParticipant, TestEnergyMachine, TestMultiResourceMachine (реальный Energy и минимальный тестовый Item participant, не будущая полноценная подсистема). Ниже восстановленные группы сценариев из согласованной матрицы; точное разбиение Unit/GameTest и номера внутри групп допускают уточнение при написании. Реальные callbacks super.onLoad до открытия, super.setRemoved/onChunkUnloaded даже при ошибках, реальные удаление/замена/выгрузка/загрузка и клиент/no level; сохранить u16 missing process даже без мира. Горячий restore и сохранение в активной транзакции не объявлять поддержанными. Обязательная целевая регрессия 80 unit + 88 GameTest генератора и 34 unit FE-базы = 202, плюс полная проектная регрессия; не удалять/упрощать старые тесты, при необходимости адаптировать fixtures.

### M-U (10)

| ID | Сценарий |
|---|---|
| M-U01 | Изначально CLOSED |
| M-U02 | Внешний допуск закрыт |
| M-U03 | Без участников допустимо |
| M-U04 | Регистрация не открывает |
| M-U05 | Порядок регистрации |
| M-U06 | Null rejected |
| M-U07 | Дубликат по identity |
| M-U08 | Поздняя регистрация rejected |
| M-U09 | Независимость экземпляров |
| M-U10 | Нет world access при конструировании |

### M-L (13)

| ID | Сценарий |
|---|---|
| M-L01 | Валидация зависимостей первой |
| M-L02 | Порядок открытия |
| M-L03 | OPENING во время open |
| M-L04 | Внешний доступ закрыт до всех |
| M-L05 | OPEN после всех |
| M-L06 | Повтор onLoad идемпотентен |
| M-L07 | Обратный порядок close |
| M-L08 | CLOSING во время close |
| M-L09 | Допуск закрыт до очистки |
| M-L10 | CLOSED после очистки |
| M-L11 | Повтор close идемпотентен |
| M-L12 | Повторное штатное открытие |
| M-L13 | Пустой список |

### M-E (16)

| ID | Сценарий |
|---|---|
| M-E01 | Ошибка validation |
| M-E02 | Ошибка первого open |
| M-E03 | Ошибка среднего open |
| M-E04 | Ошибка последнего open |
| M-E05 | Закрытие частично открытого |
| M-E06 | Не закрывать неначатых |
| M-E07 | Обратный порядок cleanup |
| M-E08 | Продолжить при ошибке close |
| M-E09 | Исходная + suppressed |
| M-E10 | Внешний допуск закрыт |
| M-E11 | Успешная очистка допускает reopen |
| M-E12 | Неуспешная блокирует reopen |
| M-E13 | Новый экземпляр независим |
| M-E14 | Reentry флаг сбрасывается |
| M-E15 | Ошибка инвалидации open ведёт к emergency close |
| M-E16 | Очистка всех затронутых при публикации |

### M-R (8)

| ID | Сценарий |
|---|---|
| M-R01 | Рекурсивное open |
| M-R02 | open→close |
| M-R03 | close→close |
| M-R04 | close→open |
| M-R05 | rotation в open |
| M-R06 | rotation в close |
| M-R07 | Вложенный rotation |
| M-R08 | Регистрация в callback |

### M-C (15)

| ID | Сценарий |
|---|---|
| M-C01 | Пустой набор |
| M-C02 | Дедуп внутри участника |
| M-C03 | Дедуп между участниками |
| M-C04 | Разные позиции |
| M-C05 | Порядок |
| M-C06 | immutable BlockPos |
| M-C07 | После open |
| M-C08 | После close |
| M-C09 | CLOSED допустим |
| M-C10 | Нет level |
| M-C11 | Клиент |
| M-C12 | Незагруженная позиция |
| M-C13 | Без force-load |
| M-C14 | Продолжить при ошибке |
| M-C15 | Suppressed |

### M-F (15)

| ID | Сценарий |
|---|---|
| M-F01 | Четыре FACING |
| M-F02 | NORTH fallback |
| M-F03 | Одинаковый FACING no-op |
| M-F04 | CLOSED без sync |
| M-F05 | Новый FACING при open |
| M-F06 | Порядок участников |
| M-F07 | Передача prev/current |
| M-F08 | Запрет внешнего доступа |
| M-F09 | Состояние OPEN |
| M-F10 | Все sync до инвалидации |
| M-F11 | Ошибка sync emergency close |
| M-F12 | Нет rollback BlockState |
| M-F13 | Объединить позиции cleanup |
| M-F14 | Ошибка cleanup блокирует reopen |
| M-F15 | Ошибка инвалидации emergency close |

### E-U (13)

| ID | Сценарий |
|---|---|
| E-U01 | Старый конструктор без портов |
| E-U02 | Новый конструктор |
| E-U03 | ID rules/topology mismatch |
| E-U04 | Null аргументы |
| E-U05 | CONFIGURABLE без DISABLED rejected |
| E-U06 | FIXED INPUT |
| E-U07 | FIXED OUTPUT |
| E-U08 | INPUT+DISABLED |
| E-U09 | OUTPUT+DISABLED |
| E-U10 | Все 3 |
| E-U11 | Нет virtual hook ctor |
| E-U12 | Portless bind не нужен |
| E-U13 | Portless bind запрещён |

### E-B (10)

| ID | Сценарий |
|---|---|
| E-B01 | Bind операций |
| E-B02 | Null bind неуспешен |
| E-B03 | Повтор того же bind rejected |
| E-B04 | Замена bind rejected |
| E-B05 | Отсутствие bind блокирует open |
| E-B06 | Нет физических handlers при bind |
| E-B07 | Нет открытия |
| E-B08 | Нет передачи |
| E-B09 | Один policy и operations |
| E-B10 | Логические identities сохраняются на reopen |

### E-L (12)

| ID | Сценарий |
|---|---|
| E-L01 | CLOSED без capability |
| E-L02 | Prepared до sync |
| E-L03 | Внутренний sync OPENING |
| E-L04 | Внешний доступ OPENING запрещён |
| E-L05 | OPEN доступен |
| E-L06 | Внутренний sync при повороте |
| E-L07 | Внешний доступ при повороте запрещён |
| E-L08 | Prepared false close |
| E-L09 | Distributor пуст |
| E-L10 | Portless open |
| E-L11 | Частичный open cleanup |
| E-L12 | Ошибка cleanup проброшена |

### E-P (19)

| ID | Сценарий |
|---|---|
| E-P01 | INPUT capability |
| E-P02 | INPUT insert/deny extract |
| E-P03 | OUTPUT capability |
| E-P04 | OUTPUT extract/deny insert |
| E-P05 | DISABLED отсутствует |
| E-P06 | Unknown отсутствует |
| E-P07 | Null side |
| E-P08 | Стабильный handler |
| E-P09 | INPUT→OUTPUT identity |
| E-P10 | OUTPUT→INPUT identity |
| E-P11 | Нет инвалидации между направлениями |
| E-P12 | Disable инвалидирует |
| E-P13 | Enable инвалидирует cached null |
| E-P14 | Старый handler учитывает текущий режим |
| E-P15 | Reuse после enable |
| E-P16 | Тот же режим silent |
| E-P17 | Disabled физически действительный читает FE |
| E-P18 | Disabled физически действительный читает capacity |
| E-P19 | Нет передачи через disabled |

### E-H (13)

| ID | Сценарий |
|---|---|
| E-H01 | Close отзывает |
| E-H02 | Старый не insert |
| E-H03 | Старый не extract |
| E-H04 | Недействительный read zero |
| E-H05 | Новый lazy binding |
| E-H06 | Reopen не оживляет старый |
| E-H07 | Moved revoke |
| E-H08 | Поворот назад не оживляет |
| E-H09 | TOP/BOTTOM unmoved preserve |
| E-H10 | Явная замена endpoint |
| E-H11 | Замена BE |
| E-H12 | Выгрузка владельца |
| E-H13 | Проверка идентичности binding |

### E-N (20)

| ID | Сценарий |
|---|---|
| E-N01 | Старый FE формат |
| E-N02 | Port section |
| E-N03 | FIXED без секции |
| E-N04 | Portless без записей |
| E-N05 | Restore INPUT |
| E-N06 | Restore OUTPUT |
| E-N07 | Restore DISABLED |
| E-N08 | Bad mode |
| E-N09 | Forbidden mode |
| E-N10 | Wrong entry type |
| E-N11 | Wrong section type |
| E-N12 | Missing defaults |
| E-N13 | Unknown ID ignored |
| E-N14 | Repeated independent |
| E-N15 | No dirty/callback |
| E-N16 | No sync |
| E-N17 | No invalidate |
| E-N18 | No open |
| E-N19 | No runtime serialized |
| E-N20 | Новый экземпляр с ресурсами без bindings |

### MR-G (20)

| ID | Сценарий |
|---|---|
| MR-G01 | Размещение открывает оба |
| MR-G02 | Energy закрыт во время второго open |
| MR-G03 | Оба доступны после завершения |
| MR-G04 | Одна инвалидация общей позиции |
| MR-G05 | Callback видит согласованность обоих |
| MR-G06 | Оба закрыты при close |
| MR-G07 | Обратный порядок |
| MR-G08 | Удаление отзывает |
| MR-G09 | Reopen не оживляет старые |
| MR-G10 | Ошибка второго open закрывает Energy |
| MR-G11 | Ошибка второго close не мешает Energy close |
| MR-G12 | Неуспешная очистка блокирует reopen |
| MR-G13 | Поворот обоих до публикации |
| MR-G14 | Допуск закрыт во время поворота |
| MR-G15 | Unmoved preserve |
| MR-G16 | Ошибка второго rotation закрывает оба |
| MR-G17 | Новый FACING остаётся |
| MR-G18 | Remote unloaded не force-load |
| MR-G19 | NBT до open |
| MR-G20 | Replacement независим |

## A.4 — девять Item-компонентов

[ADR 030](decisions/AS-MACHINE-030.md). JUnit 5, src/test/java/ru/greatdragonx/astralspace/common/item/port. Сверены энергетические аналоги в main: 7+5+16+28+6+28+11+14+26 = 141 тестовый метод. Их регрессия обязательна, а затем полная регрессия проекта. Новые Item-сценарии ещё не написаны и не запускались. Проверка DISABLED на уровне машины, capability, storage, route, транзакции и NBT остаются будущими этапами. Матрица policy = все четыре режима при available true и false.

| Класс | Сценарии |
|---|---:|
| ItemPortIdTest | 12 |
| ItemPortModeTest | 7 |
| ItemPortRuleTest | 17 |
| ItemPortRulesTest | 30 |
| ItemPortPolicyTest | 8 |
| ItemPortConfigurationTest | 42 |
| FixedItemPortPolicyTest | 20 |
| ConfigurableItemPortPolicyTest | 29 |
| ItemPortPolicyFactoryTest | 31 |
| Итого | 196 |

Исправлена арифметика прежнего итога (195); перечисленные ID дают 196. Это не изменение согласованных сценариев.

### ID (12)

| ID | Сценарий |
|---|---|
| ID-01 | Создание корректного ID |
| ID-02 | Исходное значение |
| ID-03 | Равенство |
| ID-04 | equals/hashCode |
| ID-05 | Разные строки |
| ID-06 | Регистр |
| ID-07 | Внутренние пробелы |
| ID-08 | Null |
| ID-09 | Пустые/blank |
| ID-10 | Пробелы по краям |
| ID-11 | Unicode whitespace по краям (strip/isBlank) |
| ID-12 | Независимые типы Energy/Fluid/Item |

### MODE (7)

| ID | Сценарий |
|---|---|
| MODE-01 | INPUT только insert |
| MODE-02 | OUTPUT только extract |
| MODE-03 | DISABLED запрещает обе |
| MODE-04 | SERVICE только extract |
| MODE-05 | Ровно четыре режима |
| MODE-06 | Нет одновременных insert/extract |
| MODE-07 | OUTPUT != SERVICE |

### RULE (17)

| ID | Сценарий |
|---|---|
| RULE-01 | Несколько режимов |
| RULE-02 | Один режим |
| RULE-03 | Все четыре могут быть default |
| RULE-04 | Все четыре в наборе |
| RULE-05 | Accessors |
| RULE-06 | Null ID |
| RULE-07 | Null default |
| RULE-08 | Null set |
| RULE-09 | Null элемент |
| RULE-10 | Пустой set |
| RULE-11 | Default вне набора |
| RULE-12 | Защитная копия |
| RULE-13 | Неизменяемый set |
| RULE-14 | allowsMode membership |
| RULE-15 | Null allowsMode |
| RULE-16 | Равенство по значениям |
| RULE-17 | Правило без DISABLED допустимо |

### RULES (30)

| ID | Сценарий |
|---|---|
| RULES-01 | FIXED один режим |
| RULES-02 | Разные fixed режимы |
| RULES-03 | FIXED SERVICE |
| RULES-04 | CONFIGURABLE два |
| RULES-05 | Три |
| RULES-06 | Четыре |
| RULES-07 | Разные наборы разных портов |
| RULES-08 | Пустой FIXED |
| RULES-09 | Пустой CONFIGURABLE |
| RULES-10 | FIXED отклоняет несколько |
| RULES-11 | CONFIGURABLE отклоняет один |
| RULES-12 | Проверяются все правила |
| RULES-13 | Смешанная конфигурация отклоняется |
| RULES-14 | CONFIGURABLE без DISABLED допустим на этом уровне |
| RULES-15 | Null type |
| RULES-16 | Null list |
| RULES-17 | Null element |
| RULES-18 | Повтор экземпляра |
| RULES-19 | Дубликат ID |
| RULES-20 | Защитная копия |
| RULES-21 | Неизменяемый список |
| RULES-22 | Порядок |
| RULES-23 | portIds включает DISABLED |
| RULES-24 | portIds immutable |
| RULES-25 | defaultModes все |
| RULES-26 | defaultModes immutable |
| RULES-27 | allowedModes верны |
| RULES-28 | allowedModes map immutable |
| RULES-29 | Вложенные sets immutable |
| RULES-30 | Равенство учитывает тип и порядок |

### POLICY (8)

| ID | Сценарий |
|---|---|
| POLICY-01 | Матрица 4 режима × доступность |
| POLICY-02 | Недоступность запрещает передачу |
| POLICY-03 | Короткое замыкание без getMode |
| POLICY-04 | Неизвестный запрещает передачу |
| POLICY-05 | Null allowsInsert |
| POLICY-06 | Null allowsExtract |
| POLICY-07 | Живой режим |
| POLICY-08 | Живая доступность |

### CONFIG (42)

| ID | Сценарий |
|---|---|
| CONFIG-01 | Начальные режимы |
| CONFIG-02 | Пустая карта |
| CONFIG-03 | Отсутствующий ID -> DISABLED |
| CONFIG-04 | Чтение не добавляет |
| CONFIG-05 | Null ctor |
| CONFIG-06 | Null keys/values |
| CONFIG-07 | Защитная копия |
| CONFIG-08 | Нет callback при конструировании/чтении |
| CONFIG-09 | Актуальный snapshot |
| CONFIG-10 | Immutable snapshot |
| CONFIG-11 | Старый snapshot независим |
| CONFIG-12 | Snapshot silent |
| CONFIG-13 | Допустимый change true |
| CONFIG-14 | Запрещённый false |
| CONFIG-15 | Повтор false |
| CONFIG-16 | Неизвестный отклонён |
| CONFIG-17 | FIXED запрещает |
| CONFIG-18 | Изменение недоступного |
| CONFIG-19 | Null аргументы до изменений |
| CONFIG-20 | Добавление известного ID |
| CONFIG-21 | Отсутствующий DISABLED no-op |
| CONFIG-22 | Последовательные изменения |
| CONFIG-23 | Другие порты неизменны |
| CONFIG-24 | Callback один |
| CONFIG-25 | Callback ID |
| CONFIG-26 | Callback после записи |
| CONFIG-27 | Порядок уведомлений |
| CONFIG-28 | Нет уведомлений при отказе/повторе |
| CONFIG-29 | Исключение callback проброшено |
| CONFIG-30 | Режим остаётся |
| CONFIG-31 | Нет автоматического повтора |
| CONFIG-32 | Допустимый restore |
| CONFIG-33 | Запрещённый игнорируется |
| CONFIG-34 | Неизвестный игнорируется |
| CONFIG-35 | Пустой restore no-op |
| CONFIG-36 | Частичный сохраняет остальные |
| CONFIG-37 | Добавление известного |
| CONFIG-38 | Явный DISABLED |
| CONFIG-39 | Несколько портов |
| CONFIG-40 | Silent restore |
| CONFIG-41 | Null restore аргументы |
| CONFIG-42 | Malformed map до изменений |

### FIXED (20)

| ID | Сценарий |
|---|---|
| FIXED-01 | Заданные режимы |
| FIXED-02 | INPUT |
| FIXED-03 | OUTPUT |
| FIXED-04 | SERVICE |
| FIXED-05 | DISABLED |
| FIXED-06 | Unknown -> DISABLED |
| FIXED-07 | Unknown без availability |
| FIXED-08 | Нельзя менять |
| FIXED-09 | Даже тот же режим |
| FIXED-10 | Динамическая доступность |
| FIXED-11 | Независимые порты |
| FIXED-12 | Режим не зависит от доступности |
| FIXED-13 | Копия карты |
| FIXED-14 | Пустая карта |
| FIXED-15 | Null ctor |
| FIXED-16 | Null keys/values |
| FIXED-17 | Null методы |
| FIXED-18 | Ctor не вызывает predicate |
| FIXED-19 | getMode не вызывает predicate |
| FIXED-20 | Исключение predicate |

### CPOL (29)

| ID | Сценарий |
|---|---|
| CPOL-01 | Null ctor |
| CPOL-02 | Null ID |
| CPOL-03 | Null set |
| CPOL-04 | Null mode |
| CPOL-05 | Пустой set запрещён |
| CPOL-06 | Пустая карта |
| CPOL-07 | Singleton допустим |
| CPOL-08 | Без DISABLED допустимо |
| CPOL-09 | Глубокая копия |
| CPOL-10 | Ctor без зависимостей |
| CPOL-11 | Все четыре режима |
| CPOL-12 | Живой provider |
| CPOL-13 | Null -> DISABLED |
| CPOL-14 | Forbidden -> DISABLED |
| CPOL-15 | Fallback даже без DISABLED в allowed |
| CPOL-16 | Fallback запрещает передачу |
| CPOL-17 | Unknown без provider |
| CPOL-18 | getMode без availability |
| CPOL-19 | Исключение provider |
| CPOL-20 | Живая доступность |
| CPOL-21 | Unknown без availability |
| CPOL-22 | isAvailable без provider |
| CPOL-23 | Исключение predicate |
| CPOL-24 | Membership change |
| CPOL-25 | Текущий режим разрешён |
| CPOL-26 | Change независим от доступности |
| CPOL-27 | Change без зависимостей |
| CPOL-28 | Unknown change false |
| CPOL-29 | Null методы |

### FACTORY (31)

| ID | Сценарий |
|---|---|
| FACTORY-01 | Null rules |
| FACTORY-02 | Null availability |
| FACTORY-03 | Null callback для обоих |
| FACTORY-04 | Result null policy |
| FACTORY-05 | FIXED тип |
| FACTORY-06 | FIXED null config |
| FACTORY-07 | CONFIGURABLE тип |
| FACTORY-08 | CONFIGURABLE config |
| FACTORY-09 | Fixed defaults |
| FACTORY-10 | Config defaults |
| FACTORY-11 | Allowed per port |
| FACTORY-12 | Живое изменение видно policy |
| FACTORY-13 | SERVICE extract |
| FACTORY-14 | INPUT -> SERVICE меняет направление |
| FACTORY-15 | Новый режим виден до callback |
| FACTORY-16 | Нет уведомления при отказе/повторе |
| FACTORY-17 | Silent restore виден |
| FACTORY-18 | FIXED availability |
| FACTORY-19 | CONFIGURABLE availability |
| FACTORY-20 | Change недоступного |
| FACTORY-21 | Unknown без зависимостей |
| FACTORY-22 | FIXED creation silent |
| FACTORY-23 | CONFIGURABLE creation silent |
| FACTORY-24 | Пустой FIXED |
| FACTORY-25 | Пустой CONFIGURABLE |
| FACTORY-26 | Независимые configurable |
| FACTORY-27 | Независимые fixed |
| FACTORY-28 | Независимые callbacks |
| FACTORY-29 | Исходные rules неизменны |
| FACTORY-30 | Порядок ID callback |
| FACTORY-31 | Factory допускает правила без DISABLED |
