package ru.greatdragonx.astralspace.common.item.storage;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.serialization.StrictCodecs;

import java.util.*;

/**
 * Многослотовое предметное хранилище механизма.
 *
 * <p>Хранилище создаётся на основании упорядоченного
 * списка неизменяемых определений
 * {@link ItemSlotDefinition}.</p>
 *
 * <p>Каждому определению соответствует один внутренний
 * слот со стабильным индексом. Количество слотов
 * и соответствие их идентификаторов индексам
 * не изменяются на протяжении жизни хранилища.</p>
 *
 * <p>Управление содержимым слотов, транзакциями
 * и откатом изменений делегируется базовому
 * обработчику {@link ItemStacksResourceHandler}.</p>
 *
 * <p>Хранилище определяет индивидуальную вместимость
 * слотов, допустимость предметных ресурсов
 * и обработку уведомлений об изменении содержимого.</p>
 *
 * <p>Производственная роль {@link ItemSlotRole}
 * не ограничивает внутренние операции хранилища.
 * Внешние ограничения определяются политиками
 * и маршрутизацией предметных портов.</p>
 *
 * <p>Хранилище обеспечивает защитное копирование
 * содержимого и тихое восстановление сохранённых
 * данных с сохранением фиксированного числа слотов.</p>
 *
 * <p>Компонент не управляет игровым миром,
 * производственным процессом, регистрацией capabilities
 * или синхронизацией с клиентом.</p>
 */
public final class MachineItemStorage extends ItemStacksResourceHandler {
    private final List<ItemSlotDefinition> definitions;
    private final Runnable changeListener;

    /**
     * Обёртка над предварительно проверенным
     * списком определений предметных слотов.
     *
     * <p>Используется для разделения публичного
     * и приватного конструкторов хранилища
     * и исключения повторной валидации.</p>
     *
     * <p>Объект создаётся только после успешного
     * выполнения {@link #validateDefinitions(List)}.</p>
     *
     * @param values проверенный неизменяемый
     *               список определений слотов
     */
    private record ValidatedDefinitions(
        List<ItemSlotDefinition> values
    ) {}

    /**
     * Создаёт хранилище из предварительно
     * проверенных определений предметных слотов.
     *
     * <p>Количество внутренних слотов передаётся
     * базовому обработчику NeoForge.</p>
     *
     * <p>Индивидуальная вместимость определяется
     * переопределённым методом
     * {@link #getCapacity(int, ItemResource)}.</p>
     *
     * <p>Проверенный список сохраняется без
     * повторного копирования и валидации.</p>
     *
     * <p>Обработчик изменений сохраняется,
     * но не вызывается при создании объекта.</p>
     *
     * @param validated      проверенные определения
     *                       предметных слотов
     * @param changeListener обработчик изменения содержимого
     * @throws NullPointerException если
     *                              {@code changeListener}
     *                              равен {@code null}
     */
    private MachineItemStorage(
        @NonNull ValidatedDefinitions validated,
        @NonNull Runnable changeListener
    )
    {
        super(validated.values().size());

        this.definitions = validated.values();
        this.changeListener = Objects.requireNonNull(
            changeListener,
            "changeListener cannot be null"
        );
    }

    /**
     * Создаёт многослотовое предметное хранилище.
     *
     * <p>Переданный список определений проверяется
     * и копируется перед инициализацией
     * базового обработчика NeoForge.</p>
     *
     * <p>Каждому определению назначается внутренний
     * индекс, соответствующий его положению
     * в исходном списке.</p>
     *
     * <p>Повторяющиеся идентификаторы слотов
     * запрещены, даже если остальные характеристики
     * соответствующих определений различаются.</p>
     *
     * <p>Все внутренние слоты первоначально пусты.
     * Предикаты допустимости предметов и обработчик
     * изменений при создании хранилища не вызываются.</p>
     *
     * @param definitions    определения слотов
     *                       в порядке внутренних индексов
     * @param changeListener обработчик изменения содержимого
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null}
     *                                  либо список содержит
     *                                  {@code null}
     * @throws IllegalArgumentException если список
     *                                  определений пуст
     *                                  или содержит
     *                                  повторяющиеся
     *                                  идентификаторы
     */
    public MachineItemStorage(
        List<ItemSlotDefinition> definitions,
        Runnable changeListener
    )
    {
        this(new ValidatedDefinitions(validateDefinitions(definitions)), changeListener);
    }

    /**
     * Возвращает эффективную вместимость
     * указанного предметного слота.
     *
     * <p>Вместимость определяется минимальным
     * значением между настроенной вместимостью
     * {@link ItemSlotDefinition} и вместимостью,
     * возвращаемой базовым обработчиком NeoForge.</p>
     *
     * <p>Для непустого ресурса учитывается максимальный
     * размер стака конкретного ресурса и абсолютное
     * ограничение размера стака Minecraft.</p>
     *
     * <p>Для пустого ресурса учитывается настроенная
     * вместимость слота и абсолютное ограничение
     * размера стака Minecraft.</p>
     *
     * <p>Метод не проверяет допустимость ресурса,
     * текущее содержимое слота или наличие
     * свободного места.</p>
     *
     * @param index    внутренний индекс слота
     * @param resource предметный ресурс, для которого
     *                 запрашивается вместимость
     * @return эффективная вместимость слота
     * @throws IndexOutOfBoundsException если
     *                                   {@code index}
     *                                   находится за пределами
     *                                   списка определений
     * @throws NullPointerException      если ресурс равен
     *                                   {@code null}
     *                                   при корректном индексе
     */
    @Override
    protected int getCapacity(
        int index,
        @NonNull ItemResource resource
    )
    {
        return Math.min(this.definitions.get(index).capacity(), super.getCapacity(index, resource));
    }

    /**
     * Обрабатывает уведомление об изменении
     * содержимого предметного слота.
     *
     * <p>Вызывается базовым обработчиком NeoForge
     * в соответствии с его механизмом отслеживания
     * изменений содержимого.</p>
     *
     * <p>Делегирует каждое полученное уведомление
     * сохранённому {@code changeListener}
     * без дополнительного сравнения содержимого.</p>
     *
     * <p>При обычных транзакционных операциях уведомления
     * выполняются после подтверждения корневой транзакции.
     * При прямой записи содержимого уведомление
     * выполняется непосредственно после изменения.</p>
     *
     * <p>При изменении нескольких слотов обработчик
     * может быть вызван отдельно для каждого
     * изменённого индекса.</p>
     *
     * <p>Метод не инициирует новые транзакции,
     * не выполняет передачу предметов
     * и не управляет непосредственно
     * синхронизацией BlockEntity.</p>
     *
     * @param index            индекс изменённого слота
     * @param previousContents содержимое слота
     *                         до изменения
     */
    @Override
    protected void onContentsChanged(
        int index,
        @NonNull ItemStack previousContents
    )
    {
        this.changeListener.run();
    }

    /**
     * Проверяет допустимость предметного ресурса
     * для указанного слота.
     *
     * <p>Допустимость определяется индивидуальным
     * предикатом {@link ItemSlotDefinition#acceptedItem()}.</p>
     *
     * <p>Для несуществующих индексов и пустых
     * предметных ресурсов возвращается
     * {@code false} без вызова предиката.</p>
     *
     * <p>Результат проверки не кешируется
     * и может зависеть от изменяемого внешнего
     * состояния, используемого предикатом.</p>
     *
     * <p>Метод не проверяет свободную вместимость,
     * текущее количество предметов, производственную
     * роль слота или ограничения внешних портов.</p>
     *
     * <p>Метод не изменяет содержимое хранилища
     * и не вызывает обработчик уведомления.</p>
     *
     * @param index    внутренний индекс слота
     * @param resource проверяемый предметный ресурс
     * @return {@code true}, если ресурс разрешён
     * для указанного слота;
     * иначе {@code false}
     * @throws NullPointerException если ресурс равен
     *                              {@code null}
     *                              при корректном индексе
     */
    @Override
    public boolean isValid(
        int index,
        @NonNull ItemResource resource
    )
    {
        if (index < 0 || index >= this.definitions.size()) {
            return false;
        }

        Objects.requireNonNull(resource, "resource cannot be null");

        if (resource.isEmpty()) {
            return false;
        }

        ItemSlotDefinition definition = this.definitions.get(index);
        return definition.acceptedItem().test(resource);
    }

    /**
     * Определяет индекс предметного слота
     * по его логическому идентификатору.
     *
     * <p>Поиск выполняется последовательно
     * среди зарегистрированных определений слотов.</p>
     *
     * <p>Возвращаемый индекс соответствует позиции
     * определения слота в исходном упорядоченном
     * списке определений и может использоваться
     * для обращения к слоту через API хранилища.</p>
     *
     * <p>Индексация начинается с нуля.</p>
     *
     * <p>Если слот с указанным идентификатором
     * отсутствует, возвращается пустой
     * {@link OptionalInt}.</p>
     *
     * <p>Метод не изменяет состояние хранилища,
     * не проверяет содержимое слота
     * и не выполняет передачу предметов.</p>
     *
     * @param slotId логический идентификатор слота
     * @return индекс найденного слота или пустой
     * {@link OptionalInt}, если слот отсутствует
     * @throws NullPointerException если slotId
     *                              равен {@code null}
     */
    public OptionalInt findSlotIndex(
        @NonNull ItemSlotId slotId
    )
    {
        Objects.requireNonNull(slotId, "slotId cannot be null");

        for (int index = 0; index < this.definitions.size(); index++) {
            ItemSlotDefinition definition = this.definitions.get(index);
            if (definition.id().equals(slotId)) {
                return OptionalInt.of(index);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * Создаёт независимый снимок текущего
     * содержимого предметного хранилища.
     *
     * <p>Возвращаемый список имеет фиксированный
     * размер, соответствующий количеству слотов
     * хранилища, и сохраняет их исходный порядок.</p>
     *
     * <p>Каждый непустой стак копируется посредством
     * {@link ItemStack#copy()} с сохранением предмета,
     * количества и компонентов данных.</p>
     *
     * <p>Изменения списка и скопированных непустых
     * стаков не изменяют содержимое хранилища.
     * Последующие изменения хранилища также
     * не изменяют ранее полученный снимок.</p>
     *
     * <p>Снимок отражает текущее видимое состояние,
     * включая предварительные изменения
     * в незавершённых транзакциях.</p>
     *
     * <p>Метод не вызывает предикаты допустимости,
     * обработчик уведомления и не открывает
     * новую транзакцию.</p>
     *
     * @return независимая копия содержимого хранилища
     */
    @Override
    public @NonNull NonNullList<ItemStack> copyToList() {
        NonNullList<ItemStack> list = NonNullList.withSize(size(), ItemStack.EMPTY);
        for (int index = 0; index < this.size(); index++) {
            list.set(index, this.stacks.get(index).copy());
        }

        return list;
    }

    /**
     * Выполняет тихое восстановление содержимого
     * предметного хранилища.
     *
     * <p>Содержимое декодируется посредством
     * унаследованного кодека NeoForge
     * во временный список предметных стаков.</p>
     *
     * <p>Количество восстановленных слотов должно
     * соответствовать количеству зарегистрированных
     * определений. Несовместимый размер и отсутствие
     * результата декодирования приводят к отказу
     * от применения восстановленного содержимого
     * с записью предупреждения в лог.</p>
     *
     * <p>Перед применением восстановленного содержимого
     * создаются независимые копии предметных стаков.
     * Замена содержимого делегируется базовому
     * обработчику NeoForge.</p>
     *
     * <p>Восстановление не проверяет предикаты допустимости
     * и не ограничивает сохранённое количество предметов
     * настроенной или эффективной вместимостью слотов.</p>
     *
     * <p>Метод не вызывает обработчик уведомления,
     * не выполняет операции передачи предметов
     * и не открывает новую транзакцию.</p>
     *
     * <p>Восстановление должно выполняться вне
     * незавершённых транзакций, затрагивающих
     * данное хранилище.</p>
     *
     * @param input источник сохранённых данных
     * @throws NullPointerException если input
     *                              равен {@code null}
     */
    @Override
    public void deserialize(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");

        Optional<NonNullList<ItemStack>> stacks = input.read(
            VALUE_IO_KEY,
            StrictCodecs.rejectPartial(this.codec)
        );

        if (stacks.isEmpty()) {
            AstralSpace.LOGGER.warn("Failed to decode item storage contents");
            return;
        }

        NonNullList<ItemStack> restoredStacks = stacks.get();

        if (restoredStacks.size() != this.definitions.size()) {
            AstralSpace.LOGGER.warn(
                "Invalid item storage size: expected {}, got {}",
                this.definitions.size(),
                restoredStacks.size()
            );
            return;
        }

        NonNullList<ItemStack> copy = NonNullList.withSize(restoredStacks.size(), ItemStack.EMPTY);
        for (int index = 0; index < restoredStacks.size(); index++) {
            copy.set(index, restoredStacks.get(index).copy());
        }

        super.setStacks(copy);
    }

    /**
     * Проверяет и копирует определения
     * предметных слотов.
     *
     * <p>Список должен содержать хотя бы одно
     * определение. Значения {@code null}
     * и повторяющиеся идентификаторы запрещены.</p>
     *
     * <p>Уникальность определяется исключительно
     * по {@link ItemSlotId}, независимо от других
     * характеристик слотов.</p>
     *
     * <p>Возвращаемая коллекция является
     * неизменяемой независимой копией
     * с сохранением исходного порядка.</p>
     *
     * <p>Метод не создаёт слоты, не вызывает
     * предикаты допустимости предметов
     * и не изменяет содержимое хранилища.</p>
     *
     * @param definitions исходные определения слотов
     * @return проверенная неизменяемая копия
     * списка определений
     * @throws NullPointerException     если список
     *                                  равен {@code null}
     *                                  или содержит
     *                                  {@code null}
     * @throws IllegalArgumentException если список пуст
     *                                  или содержит
     *                                  повторяющиеся
     *                                  идентификаторы
     */
    private static @NonNull @Unmodifiable List<ItemSlotDefinition> validateDefinitions(
        @NonNull List<ItemSlotDefinition> definitions
    )
    {
        Objects.requireNonNull(definitions, "definitions cannot be null");

        if (definitions.isEmpty()) {
            throw new IllegalArgumentException("definitions cannot be empty");
        }

        List<ItemSlotDefinition> validatedDefinitions = List.copyOf(definitions);
        Set<ItemSlotId> uniqueSlotIds = new HashSet<>();
        for (ItemSlotDefinition definition : validatedDefinitions) {
            if (!uniqueSlotIds.add(definition.id())) {
                throw new IllegalArgumentException(
                    "Duplicate item slot id: " + definition.id().value());
            }
        }

        return validatedDefinitions;
    }
}
