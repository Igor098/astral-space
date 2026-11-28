# AS-MACHINE-030 — Item-порты: идентификаторы, правила, конфигурация и политики

**Статус:** утверждено, 10.1.6.A.1–A.2 и A.4.1–A.4.7 (2026-11-28); реализация впереди.  
**Основание:** [002](AS-MACHINE-002.md), [004](AS-MACHINE-004.md), [006](AS-MACHINE-006.md), [007](AS-MACHINE-007.md), [020](AS-MACHINE-020.md), [021](AS-MACHINE-021.md), [029](AS-MACHINE-029.md).

## Общая архитектура (A.2)

Переиспользовать проверенные принципы Energy (логический порт vs физический endpoint, правила/политика/конфигурация) и Fluid (маршрутизация к внутренним хранилищам). Пока не создавать универсальные ResourcePortId/Policy и generic-абстракции для всех ресурсов.

    common/item/
      port/
        ItemPortId, ItemPortMode, ItemPortRule, ItemPortRules
        ItemPortPolicy, FixedItemPortPolicy, ConfigurableItemPortPolicy
        ItemPortConfiguration, ItemPortPolicyFactory
        ItemPortRoute, ItemPortRouting, ItemPortRoutingValidator
        ItemPortHandler, ItemEndpointHandler
      storage/
        ItemSlotId, ItemSlotRole, ItemSlotDefinition, MachineItemStorage

18 первоначальных компонентов; девять первых подробно согласованы в A.4. Остальные — архитектурное направление, точные API ещё предстоит согласовать. Предварительно MachineItemStorage extends ItemStacksResourceHandler, ItemSlotDefinition(id, role, capacity, Predicate<ItemResource> acceptedItem), роли INPUT/OUTPUT, SERVICE — маршрут, не роль; BIDIRECTIONAL пока не требуется. Хранилище не знает о портах и физике. ItemPortRoute: inputSlots, outputSlots, serviceSlots; валидатор неизвестных ID, дубликатов, ролей и согласованности с режимами. INPUT и SERVICE могут ссылаться на один входной слот; OUTPUT только выходной. ItemPortHandler implements ResourceHandler<ItemResource>; никогда не отдавать raw storage через внешнюю capability. Endpoint проверяет актуальную политику и физическую привязку; при отключении/временной недоступности может восстановиться та же действительная привязка, при переносе/удалении/выгрузке — окончательный отзыв. Точные чтения/индексы/инвалидация при смене активного маршрута — A.7–A.8. 

## A.4.1: идентификаторы и режимы

    public record ItemPortId(String value)
    public enum ItemPortMode {
        INPUT, OUTPUT, DISABLED, SERVICE;
        public boolean allowsInsert();
        public boolean allowsExtract();
    }

ID по аналогии с EnergyPortId/FluidPortId: null NPE; isBlank или неравенство strip — IAE; без нормализации, регистр и внутренние пробелы сохраняются; равенство/hashCode по строке в своём типе. Уникальность проверяют rules/routing/topology; не мировая позиция, грань или режим. machine_name.port_name — соглашение, не валидация. Строки Energy и Item могут совпадать, типы и NBT-секции независимы.

| Режим | allowsInsert | allowsExtract | Маршрут |
|---|---|---|---|
| INPUT | true | false | разрешённые входные слоты |
| OUTPUT | false | true | выходные слоты |
| DISABLED | false | false | нет |
| SERVICE | false | true | явно разрешённые входные слоты |

Ровно один режим на порт, нет BOTH/ABSENT; конструктивное отсутствие отличается от DISABLED. SERVICE пассивный, не обычный OUTPUT и не извлечение уже оплаченного ресурса. Дополнительные enum-методы не нужны. NBT — точные name()/valueOf(), GUI явный MachinePortDataCodec, ordinal не формат. Числовые Item-коды ещё не утверждены.

## A.4.2: правила

    public record ItemPortRule(@NonNull ItemPortId portId,
        @NonNull ItemPortMode defaultMode, @NonNull Set<ItemPortMode> allowedModes) {
        public boolean allowsMode(@NonNull ItemPortMode mode);
    }
    public record ItemPortRules(@NonNull ConfigurationType configurationType,
        @NonNull List<ItemPortRule> rules) {
        public enum ConfigurationType { FIXED, CONFIGURABLE }
        public @NonNull @Unmodifiable List<ItemPortId> portIds();
        public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> defaultModes();
        public @NonNull @Unmodifiable Map<ItemPortId, Set<ItemPortMode>> allowedModes();
    }

Все сигнатуры в ADR — контракт, не компилируемая реализация. Null аргументы/элементы NPE; пустой allowedModes и default вне набора IAE; защитный Set.copyOf. allowsMode только membership, null NPE. List.copyOf, уникальные ID по equals (дубликат IAE), порядок rules/portIds сохраняется, все включая DISABLED, карты без гарантии порядка. Результаты неизменяемые, вложенные sets тоже. Равенство record учитывает значения и порядок списка. FIXED ровно один режим у каждого порта; CONFIGURABLE минимум два. Пустые правила обоих типов допустимы. Смешанные фиксированные/настраиваемые порты в одном контуре пока не поддерживаются.

**Уточнение после согласования:** обязательный DISABLED для каждого CONFIGURABLE-порта проверяет владелец при сборке предметного контура (A.8), НЕ ItemPortRule, ItemPortRules, политики или фабрика. Это сохраняет симметрию с FE. Без DISABLED rules сами по себе допустимы, полноценная машина — нет. Не проверять в rules физическую топологию/маршруты/хранилище.

## A.4.3: интерфейс политики

    public interface ItemPortPolicy {
        ItemPortMode getMode(@NonNull ItemPortId portId);
        boolean isAvailable(@NonNull ItemPortId portId);
        boolean canChangeMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode);
        default boolean allowsInsert(@NonNull ItemPortId portId);
        default boolean allowsExtract(@NonNull ItemPortId portId);
    }

getMode не зависит от доступности; неизвестный ID -> DISABLED, isAvailable/canChangeMode -> false. Null всех обязательных аргументов NPE. isAvailable не зависит от режима (DISABLED может быть физически доступен). canChangeMode независим от доступности: FIXED всегда false, CONFIGURABLE membership, включая текущий режим. Default-методы проверяют isAvailable && getMode().allowsInsert/allowsExtract с коротким замыканием. Политика не мутирует настройки, не передаёт ресурсы и не выбирает маршрут, не владеет runtime/миром/инвалидацией. Проверять динамически при каждой операции; не кешировать разрешения. Нет hasPort/allowsService/универсального ResourcePortPolicy. Предикат доступности использует подготовленность Item-runtime, не исключительно OPEN; внешний endpoint проверяет полный допуск по 029. Точный предикат A.8.

## A.4.4: изменяемая конфигурация

    public final class ItemPortConfiguration {
        private final Map<ItemPortId, ItemPortMode> currentModes;
        private final Consumer<ItemPortId> onConfigurationChanged;
        public ItemPortConfiguration(@NonNull Map<ItemPortId, ItemPortMode> initialModes,
            @NonNull Consumer<ItemPortId> onConfigurationChanged);
        public @NonNull ItemPortMode getMode(@NonNull ItemPortId portId);
        @Contract(pure = true)
        public @NonNull @Unmodifiable Map<ItemPortId, ItemPortMode> snapshot();
        public boolean changeMode(@NonNull ItemPortId portId, @NonNull ItemPortMode newMode,
            @NonNull ItemPortPolicy policy);
        public void restoreModes(@NonNull Map<ItemPortId, ItemPortMode> restoredModes,
            @NonNull ItemPortPolicy policy);
    }

HashMap из защитной Map.copyOf; пустая карта допустима; null карты, ключа, значения, callback NPE. Нет внешних эффектов конструктора/чтения. getMode отсутствующего ID -> DISABLED без добавления. snapshot независимая неизменяемая копия, не live view. Политика передаётся при изменении, не в конструкторе (избегаем цикла зависимостей).

changeMode: валидировать аргументы, policy.canChangeMode, сравнить с текущим; запрещённый/повторный -> false без побочных эффектов; записать новый режим, синхронный адресный callback ровно один раз после записи, затем true. При исключении callback проброс, режим остаётся записан, автоматический откат/повтор отсутствуют. Обработка несогласованности инфраструктуры — владелец, A.8. Недоступность не запрещает допустимое изменение на уровне конфигурации (владелец проверяет runtime). Известный политике, но отсутствующий в карте ID можно добавить; установка ему DISABLED считается no-op. Неизвестный политике ID отклоняется.

restoreModes: предварительно Map.copyOf всей карты (null отклоняется до изменений); применить допустимые записи, игнорировать неизвестные/запрещённые, сохранить остальные (частичное обновление, пустая карта no-op); может явно добавить DISABLED. Без callback, без NBT, dirty, мира, lifecycle; исключение политики пробрасывается, общая атомарность всех записей при таком исключении не обещается. Владелец NBT каждый раз формирует полную карту с defaults, повреждённые/запрещённые заменяет DISABLED. Не добавлять setMode/reset/clear/remove/serialize/deserialize и конкурентные коллекции; последовательный игровой поток, сетевой владелец обеспечивает контекст.

## A.4.5: реализации

    public final class FixedItemPortPolicy implements ItemPortPolicy {
        private final Map<ItemPortId, ItemPortMode> modes;
        private final Predicate<ItemPortId> availability;
        public FixedItemPortPolicy(@NonNull Map<ItemPortId, ItemPortMode> modes,
            @NonNull Predicate<ItemPortId> availability);
        // overrides getMode, isAvailable, canChangeMode
    }
    public final class ConfigurableItemPortPolicy implements ItemPortPolicy {
        private final Map<ItemPortId, Set<ItemPortMode>> allowedModes;
        private final Function<ItemPortId, ItemPortMode> modeProvider;
        private final Predicate<ItemPortId> availability;
        public ConfigurableItemPortPolicy(@NonNull Map<ItemPortId, Set<ItemPortMode>> allowedModes,
            @NonNull Function<ItemPortId, ItemPortMode> modeProvider,
            @NonNull Predicate<ItemPortId> availability);
        // overrides getMode, isAvailable, canChangeMode
    }

Обе final, без общей абстрактной базы; наследуют default-методы. Защитные неизменяемые карты, для configurable глубокая копия sets. Пустая карта допустима; null аргументы/ключи/значения/элементы NPE; пустой allowedModes set IAE, singleton и набор без DISABLED допустимы у низкоуровневой политики. Конструкторы не вызывают зависимости.

Fixed: getMode из modes или DISABLED, не вызывает availability; isAvailable сначала containsKey, затем predicate; canChangeMode после null-check всегда false. Все четыре одиночных режима допустимы.

Configurable: getMode сначала ищет allowedModes; неизвестный -> DISABLED без вызова provider. Иначе provider динамически; null/недопустимый -> эффективный DISABLED даже если сам DISABLED не входит в набор (не меняет конфигурацию и не разрешает change). isAvailable только known + predicate, не provider; canChangeMode только membership, без provider/availability. Неизвестные порты не вызывают внешних зависимостей. Исключения provider/predicate пробрасываются, не заменяются DISABLED/false. Function ограничивает зависимость чтением; не передавать полную mutable configuration.

## A.4.6: фабрика

    public final class ItemPortPolicyFactory {
        private ItemPortPolicyFactory();
        public record Result(@NonNull ItemPortPolicy policy,
            @Nullable ItemPortConfiguration configuration) {}
        public static @NonNull Result create(@NonNull ItemPortRules rules,
            @NonNull Predicate<ItemPortId> availability,
            @NonNull Consumer<ItemPortId> onConfigurationChanged);
    }

Все аргументы обязательны, включая callback для FIXED (можно no-op). Result проверяет non-null policy, не instanceof/соответствие вручную собранной пары. create(FIXED) -> FixedItemPortPolicy(defaultModes, availability), configuration=null. create(CONFIGURABLE) -> новая ItemPortConfiguration(defaultModes, callback), ConfigurableItemPortPolicy(allowedModes, configuration::getMode, availability), вернуть именно связанную пару. Пустые правила поддерживаются обоих типов (для configurable — пустая конфигурация). Каждый вызов создаёт независимые экземпляры; shared immutable rules допустимы, кеш результата нет. Не вызывать callback/availability при создании. Не проверять DISABLED (владелец A.8), не создавать storage/handlers/топологию, не регистрировать участников, не открывать runtime, не читать NBT.

## A.4.7: тесты

Девять независимых JUnit 5 классов в common/item/port; [детальная матрица](../coal-stage10-test-matrix.md). 196 перечисленных сценариев (ранее в обсуждении ошибочно указано 195; список не изменён), не обязательно 196 методов. 141 существующий тестовый метод энергетических аналогов — обязательная регрессия, затем полная проектная. GameTest для физики/владельца — позже. Ни Java-код, ни тесты ещё не созданы.
