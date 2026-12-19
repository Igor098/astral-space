package ru.greatdragonx.astralspace.common.fluid.storage;

import net.minecraft.core.NonNullList;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.common.serialization.StrictCodecs;

import java.util.*;

/**
 * Управляет содержимым нескольких жидкостных
 * резервуаров одного механизма.
 *
 * <p>Хранилище основано на
 * {@link FluidStacksResourceHandler} и использует
 * предоставляемый NeoForge механизм транзакционных
 * операций с жидкостями.</p>
 *
 * <p>Каждый резервуар описывается отдельным
 * {@link FluidTankDefinition}, определяющим
 * его идентификатор, производственную роль,
 * вместимость и допустимые жидкости.</p>
 *
 * <p>Количество резервуаров определяется числом
 * переданных определений. Порядок определений
 * задаёт соответствие между их идентификаторами
 * и внутренними индексами хранилища.</p>
 *
 * <p>Количество резервуаров и соответствие между
 * их идентификаторами и индексами остаются
 * неизменными в течение всего времени
 * существования хранилища.</p>
 *
 * <p>При восстановлении сохранённого содержимого
 * допускается только полностью декодированный
 * список с количеством элементов,
 * соответствующим количеству определений.
 * Некорректные данные не изменяют
 * текущее содержимое хранилища.</p>
 *
 * <p>Восстановление выполняется без вызова
 * обработчика уведомления.</p>
 *
 * <p>Определения проверяются и защитно копируются
 * при создании объекта. Пустая конфигурация,
 * повторяющиеся идентификаторы и значения
 * {@code null} не допускаются.</p>
 *
 * <p>Вместимость и фильтрация жидкости определяются
 * индивидуально для каждого резервуара.
 * Резервуары не смешивают содержимое друг с другом
 * и сохраняют независимое состояние.</p>
 *
 * <p>При изменении содержимого вызывается переданный
 * обработчик уведомления. Момент вызова зависит
 * от правил изменения состояния и завершения
 * транзакций базового обработчика NeoForge.</p>
 *
 * <p>Компонент не определяет маршрутизацию
 * между жидкостными портами и резервуарами,
 * не применяет {@link FluidTankRole} как ограничение
 * внешнего доступа и не управляет настройками
 * {@link ru.greatdragonx.astralspace.common.fluid.port.FluidPortPolicy}.</p>
 *
 * <p>Компонент не определяет расположение
 * сохранённых данных в общей структуре NBT
 * механизма, не отвечает за синхронизацию
 * с клиентом или регистрацию Minecraft capabilities.</p>
 */
public final class MachineFluidStorage extends FluidStacksResourceHandler {
    private final List<FluidTankDefinition> definitions;
    private final Runnable changeListener;

    /**
     * Обёртка над предварительно проверенным
     * списком определений резервуаров.
     *
     * <p>Используется для разделения публичного
     * и приватного конструкторов хранилища
     * и исключения повторной валидации.</p>
     *
     * <p>Объект создаётся только после успешного
     * выполнения {@link #validateDefinitions(List)}.</p>
     *
     * @param values проверенный неизменяемый
     *               список определений резервуаров
     */
    private record ValidatedDefinitions(
        List<FluidTankDefinition> values
    ) {}

    /**
     * Создаёт хранилище из предварительно
     * проверенных определений резервуаров.
     *
     * <p>Количество внутренних резервуаров передаётся
     * базовому обработчику NeoForge.</p>
     *
     * <p>Индивидуальная вместимость определяется
     * переопределённым методом
     * {@link #getCapacity(int, FluidResource)}.
     * Значение вместимости, передаваемое базовому
     * конструктору, используется как начальное
     * техническое значение.</p>
     *
     * <p>Проверенный список сохраняется без
     * повторного копирования и валидации.</p>
     *
     * <p>Обработчик изменений сохраняется,
     * но не вызывается при создании объекта.</p>
     *
     * @param validated      проверенные определения
     *                       жидкостных резервуаров
     * @param changeListener обработчик изменения содержимого
     * @throws NullPointerException если
     *                              {@code changeListener}
     *                              равен {@code null}
     */
    private MachineFluidStorage(
        @NonNull ValidatedDefinitions validated,
        @NonNull Runnable changeListener
    )
    {
        super(validated.values().size(), 1);

        this.definitions = validated.values();
        this.changeListener = Objects.requireNonNull(
            changeListener,
            "changeListener cannot be null"
        );
    }

    /**
     * Создаёт многорезервуарное жидкостное хранилище.
     *
     * <p>Переданный список определений проверяется
     * и копируется перед инициализацией
     * базового обработчика NeoForge.</p>
     *
     * <p>Каждому определению назначается внутренний
     * индекс, соответствующий его положению
     * в исходном списке.</p>
     *
     * <p>Повторяющиеся идентификаторы резервуаров
     * запрещены, даже если остальные характеристики
     * соответствующих определений различаются.</p>
     *
     * <p>Обработчик изменений сохраняется,
     * но не вызывается при создании хранилища.</p>
     *
     * @param definitions    определения резервуаров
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
    public MachineFluidStorage(List<FluidTankDefinition> definitions, Runnable changeListener)
    {
        this(new ValidatedDefinitions(validateDefinitions(definitions)), changeListener);
    }

    /**
     * Возвращает максимальную вместимость
     * указанного жидкостного резервуара.
     *
     * <p>Вместимость определяется соответствующим
     * {@link FluidTankDefinition} и не зависит
     * от типа запрашиваемой жидкости.</p>
     *
     * <p>Метод не проверяет допустимость ресурса,
     * не изменяет содержимое резервуара
     * и не вызывает обработчик уведомления.</p>
     *
     * @param index    внутренний индекс резервуара
     * @param resource жидкостный ресурс, для которого
     *                 запрашивается вместимость
     * @return максимальная вместимость резервуара
     * @throws IndexOutOfBoundsException если
     *                                   {@code index}
     *                                   находится за пределами
     *                                   списка определений
     */
    @Override
    protected int getCapacity(int index, @NonNull FluidResource resource)
    {
        return this.definitions.get(index).capacity();
    }

    /**
     * Обрабатывает уведомление об изменении
     * содержимого жидкостного резервуара.
     *
     * <p>Вызывается базовым обработчиком NeoForge
     * в соответствии с его механизмом отслеживания
     * изменений содержимого.</p>
     *
     * <p>Делегирует уведомление сохранённому
     * {@code changeListener} без дополнительной
     * модификации состояния.</p>
     *
     * <p>Метод не выполняет операции вставки
     * или извлечения жидкости, не инициирует
     * новые транзакции и не управляет
     * непосредственно синхронизацией BlockEntity.</p>
     *
     * <p>При изменении нескольких резервуаров
     * обработчик может быть вызван отдельно
     * для каждого изменённого индекса.</p>
     *
     * @param index            индекс изменённого резервуара
     * @param previousContents содержимое резервуара
     *                         до изменения
     */
    @Override
    protected void onContentsChanged(int index, @NonNull FluidStack previousContents)
    {
        this.changeListener.run();
    }

    /**
     * Проверяет допустимость жидкостного ресурса
     * для указанного резервуара.
     *
     * <p>Допустимость определяется индивидуальным
     * предикатом {@link FluidTankDefinition#acceptedFluid()}.</p>
     *
     * <p>Для несуществующих индексов возвращается
     * {@code false} без вызова предиката.</p>
     *
     * <p>Пустой жидкостный ресурс не считается допустимым
     * содержимым резервуара. Для корректного индекса
     * значение {@code null} запрещено.
     * В обоих случаях предикат допустимости
     * не вызывается.</p>
     *
     * <p>Метод не проверяет свободную вместимость,
     * текущее количество жидкости, производственную
     * роль резервуара или ограничения внешних портов.</p>
     *
     * <p>Метод не изменяет содержимое хранилища
     * и не вызывает обработчик уведомления.</p>
     *
     * @param index    внутренний индекс резервуара
     * @param resource проверяемый жидкостный ресурс
     * @return {@code true}, если ресурс разрешён
     * для указанного резервуара;
     * иначе {@code false}
     * @throws NullPointerException если индекс корректен,
     *                              а resource равен
     *                              {@code null}
     */
    @Override
    public boolean isValid(int index, @NonNull FluidResource resource)
    {
        if (index < 0 || index >= this.definitions.size()) {
            return false;
        }

        Objects.requireNonNull(resource, "resource cannot be null");

        if (resource.isEmpty()) {
            return false;
        }

        FluidTankDefinition definition = this.definitions.get(index);
        return definition.acceptedFluid().test(resource);
    }

    /**
     * Определяет индекс жидкостного резервуара
     * по его логическому идентификатору.
     *
     * <p>Поиск выполняется последовательно
     * среди зарегистрированных определений
     * резервуаров.</p>
     *
     * <p>Возвращаемый индекс соответствует позиции
     * определения резервуара в исходном упорядоченном
     * списке определений и может использоваться
     * для обращения к резервуару через API хранилища.</p>
     *
     * <p>Индексация начинается с нуля.</p>
     *
     * <p>Если резервуар с указанным идентификатором
     * отсутствует, возвращается пустой
     * {@link OptionalInt}.</p>
     *
     * <p>Метод не изменяет состояние хранилища,
     * не проверяет содержимое резервуара
     * и не выполняет передачу жидкости.</p>
     *
     * @param tankId логический идентификатор резервуара
     * @return индекс найденного резервуара или пустой
     * {@link OptionalInt}, если резервуар отсутствует
     * @throws NullPointerException если tankId
     *                              равен {@code null}
     */
    public OptionalInt findTankIndex(
        @NonNull FluidTankId tankId
    )
    {
        Objects.requireNonNull(tankId, "tankId cannot be null");

        for (int index = 0; index < this.definitions.size(); index++) {
            FluidTankDefinition definition = this.definitions.get(index);
            if (definition.id().equals(tankId)) {
                return OptionalInt.of(index);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * Создаёт независимый снимок текущего
     * содержимого жидкостного хранилища.
     *
     * <p>Возвращаемый список имеет фиксированный
     * размер, соответствующий количеству резервуаров
     * хранилища, и сохраняет их исходный порядок.</p>
     *
     * <p>Каждый непустой стак жидкости копируется
     * посредством {@link FluidStack#copy()} с сохранением
     * жидкости, количества и компонентов данных.</p>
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
    public @NonNull NonNullList<FluidStack> copyToList() {
        NonNullList<FluidStack> list = NonNullList.withSize(this.size(), FluidStack.EMPTY);

        for (int index = 0; index < this.size(); index++) {
            list.set(index, this.stacks.get(index).copy());
        }

        return list;
    }

    /**
     * Выполняет тихое восстановление содержимого
     * жидкостного хранилища.
     *
     * <p>Содержимое декодируется посредством
     * унаследованного кодека NeoForge
     * во временный список стаков жидкости.
     * Частичные результаты декодирования
     * не допускаются.</p>
     *
     * <p>Количество восстановленных резервуаров должно
     * соответствовать количеству зарегистрированных
     * определений. Несовместимый размер и отсутствие
     * результата декодирования приводят к отказу
     * от применения восстановленного содержимого
     * с записью предупреждения в лог.</p>
     *
     * <p>Перед применением восстановленного содержимого
     * создаются независимые копии стаков жидкости.
     * Замена содержимого делегируется базовому
     * обработчику NeoForge.</p>
     *
     * <p>Восстановление не проверяет предикаты допустимости
     * и не ограничивает сохранённое количество жидкости
     * настроенной вместимостью резервуаров.</p>
     *
     * <p>Метод не вызывает обработчик уведомления,
     * не выполняет операции передачи жидкости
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

        Optional<NonNullList<FluidStack>> stacks = input.read(
            VALUE_IO_KEY,
            StrictCodecs.rejectPartial(this.codec)
        );

        if (stacks.isEmpty()) {
            AstralSpace.LOGGER.warn("Failed to decode fluid storage contents");
            return;
        }

        NonNullList<FluidStack> restoredStacks = stacks.get();

        if (restoredStacks.size() != this.definitions.size()) {
            AstralSpace.LOGGER.warn(
                "Invalid fluid storage size: expected {}, got {}",
                this.definitions.size(),
                restoredStacks.size()
            );
            return;
        }

        NonNullList<FluidStack> copy = NonNullList.withSize(
            restoredStacks.size(),
            FluidStack.EMPTY
        );

        for (int index = 0; index < restoredStacks.size(); index++) {
            copy.set(index, restoredStacks.get(index).copy());
        }

        super.setStacks(copy);
    }

    /**
     * Проверяет и копирует определения
     * жидкостных резервуаров.
     *
     * <p>Список должен содержать хотя бы одно
     * определение. Значения {@code null}
     * и повторяющиеся идентификаторы запрещены.</p>
     *
     * <p>Уникальность определяется исключительно
     * по {@link FluidTankId}, независимо от других
     * характеристик резервуаров.</p>
     *
     * <p>Возвращаемая коллекция является
     * неизменяемой независимой копией
     * с сохранением исходного порядка.</p>
     *
     * <p>Метод не создаёт резервуары
     * и не изменяет содержимое хранилища.</p>
     *
     * @param definitions исходные определения резервуаров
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
    private static @NonNull @Unmodifiable List<FluidTankDefinition> validateDefinitions(
        @NonNull List<FluidTankDefinition> definitions
    )
    {
        Objects.requireNonNull(definitions, "definitions cannot be null");

        if (definitions.isEmpty()) {
            throw new IllegalArgumentException("definitions cannot be empty");
        }

        List<FluidTankDefinition> validatedDefinitions = List.copyOf(definitions);
        Set<FluidTankId> uniqueTankIds = new HashSet<>();
        for (FluidTankDefinition definition : validatedDefinitions) {
            if (!uniqueTankIds.add(definition.id())) {
                throw new IllegalArgumentException("Duplicate fluid tank id: " +
                    definition.id().value());
            }
        }

        return validatedDefinitions;
    }
}
