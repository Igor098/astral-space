# Предметное хранилище и определения слотов (Item)

**Статус:** A.5.1–A.5.3 согласованы; результаты статического аудита A.5.4 приняты 2026-12-01; MachineItemStorage: A.5.5.1–A.5.5.3 согласованы, остальные блоки открыты; Java-реализация и тесты впереди.  
**Область:** common/item/storage.  
**Связанные решения:** [AS-MACHINE-030](../../decisions/AS-MACHINE-030.md), [AS-MACHINE-029](../../decisions/AS-MACHINE-029.md).  
**Связанные документы:** [предметная архитектура](item-system.md), [Item-порты](item-port-system.md), [план](../../implementation-plan.md), [открытые вопросы](../../open-questions.md).

## Назначение и границы

Техническая спецификация согласованных контрактов A.5. Хранилище владеет ресурсами; внешний доступ, маршруты и runtime определяются отдельно. Не считать будущие сигнатуры согласованными до их утверждения. Сигнатуры ниже не являются реализацией.

## A.5.1. ItemSlotId

Пакет `ru.greatdragonx.astralspace.common.item.storage`.

```java
public record ItemSlotId(String value) {}
```

Стабильный неизменяемый логический идентификатор предметного слота внутри владельца. Основание: A.2 и аналогичные контракты FluidTankId, EnergyPortId, FluidPortId и ItemPortId.

- Null → `NullPointerException`.
- `value.isBlank()` или `!value.equals(value.strip())` → `IllegalArgumentException`.
- Строка хранится дословно. Регистр и внутренние пробельные символы сохраняются; не нормализовать и не вводить regex, namespace или ограничение длины.
- Стандартные методы record: `value()`, `equals()`, `hashCode()`, `toString()`. Равенство и hashCode — стандартные record по значению в пределах собственного типа. ItemSlotId не равен ItemPortId или FluidTankId даже при одинаковой строке.
- ID не зависит от физического индекса, роли, текущего ресурса, количества, вместимости, позиции машины и внешнего порта.
- Уникальность — в пределах набора определений одного предметного хранилища владельца; контролирует MachineItemStorage, не record. Детали индексации остаются A.5.5.
- Не вводить дополнительные фабрики, generic ID или сериализаторы. Имена конкретных слотов, NBT-формат и отображаемое имя здесь не утверждаются; маршрутизация — A.6, сохранение — A.9.

Примеры `fuel`, `input_0`, `output_0` иллюстрируют возможные значения, но не устанавливают обязательных имён или правил синтаксиса.

## A.5.2. ItemSlotRole

Пакет `ru.greatdragonx.astralspace.common.item.storage`.

```java
public enum ItemSlotRole {
    INPUT,
    OUTPUT
}
```

Определяет производственную роль предметного слота внутри механизма по аналогии с FluidTankRole.

- INPUT — слот для ресурсов, используемых механизмом; OUTPUT — слот для предметного результата работы механизма.
- Роль описывает назначение слота в производственном процессе, является частью определения слота и не является режимом внешнего доступа. Проверка обязательности роли в ItemSlotDefinition — A.5.3.
- Внешние направления передачи определяются отдельно через ItemPortMode, соответствующие политики портов и маршруты.
- Роль слота сама по себе не разрешает и не запрещает операции хранения предметов. Ограничения внешнего доступа применяются отдельными обработчиками портов. Не вводить отдельную политику внутренних операций и не дублировать политику порта в хранилище.
- Совместимость роли с маршрутом проверяется при валидации маршрутизации (A.6): INPUT — входные слоты, OUTPUT — выходные, SERVICE — явно разрешённые входные. Детали валидатора и обработчика остаются A.6–A.7.
- В отличие от FluidTankRole, BIDIRECTIONAL не включается согласно A.2. Не вводить BOTH, FUEL, SERVICE, DISABLED или дополнительные методы. Не закреплять ordinal как формат хранения или GUI; сохранение — A.9.

## A.5.3. ItemSlotDefinition

Пакет `ru.greatdragonx.astralspace.common.item.storage`; ItemResource — NeoForge Transfer API, NonNull — org.jspecify.annotations.

```java
public record ItemSlotDefinition(
    @NonNull ItemSlotId id,
    @NonNull ItemSlotRole role,
    int capacity,
    @NonNull Predicate<ItemResource> acceptedItem
) {}
```

Неизменяемое определение одного предметного слота, по аналогии с FluidTankDefinition. Конфигурация отделена от содержимого.

- Конструктор проверяет обязательные компоненты в порядке id, role, acceptedItem (null → NullPointerException), затем capacity (неположительное значение → IllegalArgumentException). Допустимо любое положительное значение int, от 1 до Integer.MAX_VALUE. Не ограничивать настроенную вместимость числом 64.
- Конструктор не вызывает предикат, не создаёт физическое хранилище и не проверяет уникальность ID. Последнее — ответственность MachineItemStorage.
- capacity — настроенный верхний предел количества предметов в слоте. Эффективная вместимость для конкретного ресурса ограничена минимумом capacity и максимального размера стака этого ресурса. Это требование к MachineItemStorage, не дополнительный метод определения. Точный способ получения ограничения ресурса и применения его через NeoForge 21.11.45 проверяется в A.5.4 и проектируется в A.5.5.
- acceptedItem — правило допустимости конкретного ItemResource для слота, не проверка свободного места, количества, роли, режима или доступности порта, маршрута, политики или транзакции. Не вводить собственное представление ресурса или дополнительные методы определения.
- Предикат сохраняется по ссылке, не копируется и не вызывается конструктором. Неизменяемость определения не гарантирует неизменяемость внешнего состояния, от которого зависит результат предиката. Само определение не кеширует результат.
- Стандартные equals/hashCode record учитывают все четыре компонента, включая предикат согласно его equals/hashCode. Равенство определения не сводится к ID.
- Определение не хранит предметы, не выполняет операции хранения или транзакции, не управляет портами и не сериализует NBT.

Для универсального слота возможен предикат `resource -> true`; конкретный топливный фильтр принадлежит владельцу Coal и должен соблюдать A.1: положительная длительность горения по FuelValues и отсутствие crafting remainder. Ёмкость Coal 64 остаётся предварительной. Не переносить текущее разделение проверок топлива в Coal как новый целевой контракт. Специфика вызовов предиката и обработки ресурсов хранилищем — A.5.4–A.5.5.

## A.5.4. Аудит NeoForge 21.11.45

Результаты статической сверки исходников приняты владельцем 2026-12-01. Это описание существующего API и основание для A.5.5, не утверждение нового API MachineItemStorage. Платформа проекта — Minecraft 1.21.11, NeoForge 21.11.45, Java 21. Исследована [ревизия NeoForge bef35d56255d4cb4a3aa58e1f4c27b41c61d3000](https://github.com/neoforged/NeoForge/commit/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000), сопоставленная с changelog релиза (последний включённый [PR #3328](https://github.com/neoforged/NeoForge/pull/3328)). Maven sources JAR побайтово не сверялся; компиляция и тесты не выполнялись.

### Ресурс и наследование

- [ItemResource](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/item/ItemResource.java) представляет предмет и Data Components без количества. Равенство и hashCode учитывают предмет и компоненты. `of(ItemStack)` нормализует количество до единицы для непустого ресурса; `toStack()` и `toStack(int)` возвращают копию с заданным количеством (нулевое количество — EMPTY). `test(Predicate<ItemStack>)` передаёт внутренний стак; не мутировать его. Для фильтров использовать свойства ресурса или копию.
- [ItemStacksResourceHandler](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/item/ItemStacksResourceHandler.java) наследует `StacksResourceHandler<ItemStack, ItemResource>`; тот реализует ResourceHandler и ValueIOSerializable. Конструкторы Item принимают размер либо NonNullList<ItemStack>. FluidStacksResourceHandler наследует ту же общую основу, но дополнительно принимает capacity. Наследование Item-хранилища обосновано; точная сигнатура и конструкторы MachineItemStorage — A.5.5.
- [ResourceHandler](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/ResourceHandler.java) разделяет ресурс, количество и вместимость; int-методы чтения количества/вместимости — стандартные насыщаемые преобразования long-методов, не переопределять. Операции без индекса по умолчанию последовательно обходят индексы. Это не внешняя маршрутизация.

### Вместимость и фильтрация

- NeoForge ItemStacksResourceHandler.getCapacity(index, resource) возвращает для непустого ресурса минимум resource.getMaxStackSize() и Item.ABSOLUTE_MAX_STACK_SIZE; для EMPTY — абсолютный лимит. Поэтому кандидат для A.5.5: `Math.min(definition.capacity(), super.getCapacity(index, resource))`. Это уточняет применение требования A.5.3, не изменяя допустимый диапазон настроенной capacity.
- [StacksResourceHandler](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/StacksResourceHandler.java) проверяет индекс при getCapacityAsLong; для непустого ресурса с отрицательным результатом isValid возвращает 0; для EMPTY вызывает getCapacity без фильтра. Вместимость — оценка верхней границы, не свободное место и не гарантия вставки. По контракту ResourceHandler аргумент isValid должен быть непустым.
- insert проверяет индекс, непустой ресурс и неотрицательное количество, совместимость текущего ресурса, isValid, доступную вместимость. Изменяет состояние и создаёт snapshot только при положительном фактически вставленном количестве. extract проверяет индекс, ресурс и количество, совпадение ресурса и доступное количество, но не isValid. Изменение фильтра не лишает возможности извлечь ранее сохранённый ресурс. В обычных операциях не требуется повторять алгоритм базового класса. Порядок проверок определяется исходниками; дополнительные проверки и обработка граничных случаев — A.5.5.
- Отрицательные количества и EMPTY при insert/extract отклоняются базовыми [TransferPreconditions](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/TransferPreconditions.java). Не добавлять проверки внешних ролей и политик в storage.

### Транзакции и уведомления

- [Transaction](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/transaction/Transaction.java), [TransactionContext](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/transaction/TransactionContext.java), [SnapshotJournal](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/transaction/SnapshotJournal.java) и [TransactionManager](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/transaction/TransactionManager.java): изменения происходят непосредственно, до завершения транзакции видны как предварительные. Для каждого индекса собственный StackJournal; при первой мутации на соответствующей глубине сохраняется копия стака. Rollback восстанавливает snapshot; nested commit переносит ответственность родителю, окончательное уведомление только после root commit. Использовать переданный контекст; не подтверждать чужую транзакцию и не открывать новый root в делегируемой операции. Контекст привязан к потоку.
- StackJournal.onRootCommit вызывает onContentsChanged для каждого индекса с подтверждёнными изменениями, без сравнения итогового и исходного содержимого. Повторные изменения одного индекса в обычной корневой транзакции дают одно уведомление; разные индексы — отдельные уведомления. Откат и отсутствие фактических мутаций не дают уведомления. Вставка с обратным извлечением до исходного состояния всё же вызывает callback при commit. При исключении из обычного callback после root commit подтверждённое состояние не откатывается автоматически; TransactionManager агрегирует исключения обычных callbacks. Не утверждать гарантии при произвольной реентерабельности или Error.
- В Astral Space MachineFluidStorage делегирует onContentsChanged непосредственно changeListener. EnergyComponent сравнивает итоговый запас с исходным и подавляет уведомление при равенстве. Это реальное отличие, не основание молча менять Energy или Fluid. Предпочтение аналогу Fluid обсуждалось, но окончательная семантика Item — A.5.5.

### Прямые операции, копирование и восстановление

- Унаследованный set(index, resource, amount) — прямая нетранзакционная перезапись. Проверяет неотрицательность amount и запрещает EMPTY с положительным количеством; непустой ресурс с нулевым количеством фактически допустим (несмотря на неточность Javadoc). Не проверяет isValid/вместимость, не сохраняет snapshot, немедленно вызывает onContentsChanged даже при эквивалентном содержимом. Не смешивать прямое изменение с незавершённой транзакцией над хранилищем. [ResourceHandlerSlot](https://github.com/neoforged/NeoForge/blob/bef35d56255d4cb4a3aa58e1f4c27b41c61d3000/src/main/java/net/neoforged/neoforge/transfer/item/ResourceHandlerSlot.java) использует отдельный IndexModifier для записи, isValid для mayPlace и getCapacityAsInt для лимита GUI. Безопасный set и границы использования — открыто в A.5.5; точная интеграция GUI позднее.
- copyToList и конструктор со списком / protected setStacks копируют структуру списка поверхностно; изменяемые ItemStack могут остаться общими. StackJournal, напротив, использует ItemStack.copy() для snapshot. Безопасный снимок содержимого и предотвращение утечки изменяемых ссылок требуют явного контракта A.5.5.
- serialize сохраняет список под stacks; deserialize при успешном чтении заменяет его, обновляет размер журналов и не вызывает callback. При отсутствии прочитанного значения оставляет текущий список. Не гарантирует фиксированный размер, фильтрацию или индивидуальную вместимость. setStacks также способен менять размер. Нельзя считать унаследованное восстановление достаточным для соответствия фиксированному набору определений. В текущем Lava вызывается fluidStorage.deserialize; EnergyComponent.restoreStoredEnergy выполняет тихое ограниченное восстановление вне незавершённых транзакций. Для Item определить границу безопасного тихого восстановления в A.5.5, точный формат и обработку NBT — A.9.

### Результат и границы

Сохранить архитектурное разделение A.1–A.4 и принцип переиспользования NeoForge. Не вводить собственные журналы или менеджер предметных транзакций. Согласован именно аудит и его вывод о пригодности базового API; конкретные override, сигнатуры, политика прямой записи, копирование, семантика уведомлений и восстановление ещё требуют согласования в A.5.5. Сравнение проведено с MachineFluidStorage, его тестами, EnergyComponent, Lava и Coal на ревизии Astral Space [6bc3380](https://github.com/Igor098/astral-space/commit/6bc3380a59faf5c479efaf43babc3cdb6cf21fdf). Будущие проверки занести в единую матрицу на A.10.

## A.5.5. MachineItemStorage

Проектирование по блокам. Ниже только согласованные части контракта; не считать остальные методы утверждёнными.

### A.5.5.1. Структура класса, поля и конструкторы

Согласовано владельцем 2026-12-01. Пакет `ru.greatdragonx.astralspace.common.item.storage`. Основа — [MachineFluidStorage](https://github.com/Igor098/astral-space/blob/59f5f107573c8a820a981acecd42a6a777fa3948/src/main/java/ru/greatdragonx/astralspace/common/fluid/storage/MachineFluidStorage.java) и аудит A.5.4.

```java
public class MachineItemStorage extends ItemStacksResourceHandler {
    private final List<ItemSlotDefinition> definitions;
    private final Runnable changeListener;

    private record ValidatedDefinitions(
        List<ItemSlotDefinition> values
    ) {}
}
```

Схематическое объявление, не готовая реализация. На данном этапе класс не final, как Fluid; окончательное решение о возможности наследования открыто до A.5.5.8. Не объявлять дополнительных интерфейсов. Содержимое слотов и журналы предоставляет NeoForge. Не дублировать стаки, количества, размер, вместимости и транзакционные журналы отдельными полями; не хранить ссылки на мир, BlockEntity, политики/конфигурации портов. Список definitions неизменяем, сохраняет порядок. changeListener обязателен. Поиск и отсутствие дополнительного индекса — [A.5.5.2](#a552-определения-слотов-индексы-и-поиск).

Единственный публичный конструктор:

```java
public MachineItemStorage(
    List<ItemSlotDefinition> definitions,
    Runnable changeListener
)
```

Приватные технические сигнатуры по аналогу Fluid:

```java
private MachineItemStorage(
    @NonNull ValidatedDefinitions validated,
    @NonNull Runnable changeListener
)

private static @NonNull @Unmodifiable
List<ItemSlotDefinition> validateDefinitions(
    @NonNull List<ItemSlotDefinition> definitions
)
```

Публичный конструктор делегирует приватному через ValidatedDefinitions после validateDefinitions. Последовательность:

1. Проверить definitions на null (NullPointerException).
2. Отклонить пустой список (IllegalArgumentException).
3. Получить неизменяемую упорядоченную копию через List.copyOf; null-элементы отклоняются (NullPointerException).
4. Проверить уникальность исключительно ItemSlotId (повторение — IllegalArgumentException независимо от остальных полей определения).
5. Приватный конструктор вызывает `super(validated.values().size())` (в отличие от Fluid без технической capacity); сохраняет проверенный список без повторной валидации/копирования и проверяет changeListener на null (NullPointerException), сохраняет его.

Нет конструктора по умолчанию, необязательного callback или конструктора с готовыми стаками. После успешного создания число слотов равно числу определений, все слоты пусты, порядок сохранён, ID уникальны. Предикаты и callback при создании не вызываются; транзакция не требуется. Вместимость и фильтрация индивидуальны, точные методы — A.5.5.3. Сигнатуры и семантика поиска — A.5.5.2. Прямое изменение, копирование и восстановление остаются открытыми; не считать унаследованные методы безопасными без последующих контрактов.

### A.5.5.2. Определения слотов, индексы и поиск

Согласовано владельцем 2026-12-01. Основа — существующие MachineFluidStorage.findTankIndex, FluidPortHandler, FluidPortRouting, FluidPortRoutingValidator и LavaGeneratorBlockEntity на [ревизии 5526b57](https://github.com/Igor098/astral-space/commit/5526b5717cc0c3d1aa67b2e08fe9d4ae411dcb29).

Каждому определению соответствует ровно один внутренний слот. Индексация с нуля; индекс равен позиции определения в упорядоченном списке definitions. Инвариант: definitions.size() == size(). Соответствие ID и индекса стабильно на протяжении жизни экземпляра; пустые и заполненные слоты имеют одинаковые гарантии идентичности. Изменение содержимого и тихое восстановление не меняют соответствие, количество или порядок слотов. Динамическое добавление, удаление и перестановка слотов не предусмотрены. Механизм обеспечения инварианта при восстановлении — A.5.5.8.

Единственный новый публичный метод данного блока:

```java
public OptionalInt findSlotIndex(
    @NonNull ItemSlotId slotId
)
```

- Null → NullPointerException. Существующий ID → OptionalInt.of(внутренний индекс); отсутствующий → OptionalInt.empty().
- Сравнение по equals ItemSlotId, а не идентичности ссылки; регистр и точное значение сохраняются согласно A.5.1.
- Последовательный поиск по definitions, O(n). Не добавлять отдельную Map или поле индексов: это соответствует Fluid, где логический обработчик разрешает ID в индексы при создании, а последующие операции используют индексы. Точная внешняя индексация Item остаётся A.7.
- Поиск не зависит от содержимого, количества, роли, фильтра, вместимости и настроек портов. Не вызывает предикаты, callback, не меняет состояние, не открывает транзакцию.
- Не добавлять getDefinitions(), getDefinition(int), findDefinition(ItemSlotId) и другие публичные getters определений без подтверждённого сценария. Владелец формирует единую исходную конфигурацию и предоставляет её хранилищу и маршрутизации, как в Lava. Валидатор получает определения от владельца, а не из состояния хранилища. Точные сигнатуры маршрутизации — A.6; при конкретной необходимости дополнительных методов обсуждать отдельно.
- getResource(index) и getAmountAsLong(index) наследуются от NeoForge; некорректный индекс → IndexOutOfBoundsException. Не переопределять их только ради индексной проверки. Правила isValid, вместимости и операций передачи — A.5.5.3–4.

### A.5.5.3. Вместимость и фильтрация

Согласовано владельцем 2026-12-01. Основа — MachineFluidStorage, FluidPortHandler и MachineFluidStorageTest на [ревизии 5a8a796](https://github.com/Igor098/astral-space/commit/5a8a79645da8ce7a439026d8740bbc8f7fd934bf), а также статический аудит NeoForge A.5.4.

Переопределяются только два метода данного блока:

```java
@Override
protected int getCapacity(int index, @NonNull ItemResource resource)

@Override
public boolean isValid(int index, @NonNull ItemResource resource)
```

**Защищённый getCapacity.** Возвращает количественный предел без проверки фильтра:

```java
Math.min(this.definitions.get(index).capacity(), super.getCapacity(index, resource))
```

Для непустого ресурса результат — минимум настроенной вместимости, максимального размера стака фактического ItemResource (с учётом Data Components) и Item.ABSOLUTE_MAX_STACK_SIZE. Для EMPTY — минимум настроенной вместимости и абсолютного лимита Minecraft, общая оценочная вместимость. Ограничения платформы не дублировать и не задавать абсолютный лимит константой проекта; использовать super.getCapacity. Это конкретизация A.5.3 на основании A.5.4, не ограничение допустимых положительных значений capacity в определении. Некорректный индекс → IndexOutOfBoundsException; null resource при корректном индексе → NullPointerException. Не проверяет текущий ресурс, количество, свободное место, роль, внешние политики или acceptedItem.

**Публичный isValid.** Проверки в порядке: некорректный индекс → false; при корректном индексе null → NullPointerException; resource.isEmpty() → false. Во всех трёх случаях предикат не вызывается. Для корректного индекса и непустого ресурса ровно один вызов definitions.get(index).acceptedItem().test(resource); вернуть результат, исключение предиката передать вызывающему коду без преобразования в false. Не кешировать результат; фильтр может зависеть от изменяемого внешнего состояния. Не учитывать роль, текущий ресурс, количество, свободное место, внешний режим, маршрутизацию, политику, транзакции. Запрет EMPTY в isValid не означает запрет пустого состояния слота или его очистки. Это согласованное отличие от MachineFluidStorage, который передаёт ресурс предикату после проверки индекса; Fluid не изменять.

**Публичная вместимость.** getCapacityAsLong и getCapacityAsInt наследуются без переопределения. NeoForge сначала проверяет индекс (IndexOutOfBoundsException), затем для EMPTY вызывает getCapacity без isValid/предиката; для непустого ресурса проверяет isValid, при false возвращает 0, при true — getCapacity. Null при корректном индексе → NullPointerException. int-вариант использует стандартное насыщаемое преобразование long-варианта. Вместимость не равна свободному месту, не проверяет совпадение текущего ресурса и не гарантирует успешную вставку; значение может быть меньше текущего количества. Запрос общей вместимости применяется, в частности, ResourceHandlerSlot в GUI.

Сами запросы не меняют состояние хранилища, не открывают транзакцию и не вызывают changeListener. Предикат должен использовать ресурс без мутации его внутреннего стака (см. A.5.4). Проверка топливной пригодности принадлежит Coal, конкретная реализация — позднее. Операции передачи — A.5.5.4; уведомления, прямой set, защитное копирование и восстановление остаются открытыми.

## Оставшиеся контракты

A.5.5.4–A.5.5.9 и итоговая сверка A.5.6 ещё требуют проектирования. Предварительные направления остаются в [Item-архитектуре](item-system.md#хранилище-направление-a5); нерешённые детали — в [открытых вопросах](../../open-questions.md#предметная-подсистема-a5a10). Итоговые тестовые требования — в общей матрице на этапе A.10.
