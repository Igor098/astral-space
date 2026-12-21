package ru.greatdragonx.astralspace.common.item.port;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;
import ru.greatdragonx.astralspace.common.item.storage.MachineItemStorage;
import ru.greatdragonx.astralspace.common.machine.port.PortPolicy;

import java.util.*;

/**
 * Представляет логический обработчик предметного
 * порта механизма.
 *
 * <p>Связывает политику предметных портов,
 * конфигурацию маршрутов и внутреннее
 * предметное хранилище.</p>
 *
 * <p>Предоставляет стабильное сопоставление
 * внешних индексов с внутренними слотами.
 * Сопоставление формируется при создании обработчика
 * и не изменяется при смене режима, доступности
 * порта или содержимого хранилища.</p>
 *
 * <p>Операции чтения напрямую делегируются
 * внутреннему хранилищу независимо от текущего
 * режима и доступности порта.</p>
 *
 * <p>Операции передачи предметов дополнительно
 * ограничиваются текущим режимом, доступностью
 * порта и соответствующим маршрутом.</p>
 *
 * <p>Фильтрация предметов, проверка вместимости
 * и изменение содержимого выполняются
 * посредством {@link MachineItemStorage}.</p>
 *
 * <p>Обработчик не создаёт собственных транзакций,
 * не управляет их завершением и не выполняет
 * самостоятельное уведомление об изменении содержимого.</p>
 *
 * <p>Не управляет физическими привязками,
 * предоставлением capability и жизненным циклом
 * механизма.</p>
 */
public final class ItemPortHandler implements ResourceHandler<ItemResource> {
    private final ItemPortId portId;
    private final PortPolicy<ItemPortId, ItemPortMode> policy;
    private final MachineItemStorage storage;
    private final ItemPortRoute route;
    private final List<ItemSlotId> slotIds;
    private final int[] slotIndices;

    /**
     * Создаёт логический обработчик предметного порта.
     *
     * <p>Получает зарегистрированный маршрут порта
     * и формирует неизменяемое сопоставление внешних
     * индексов с внутренними слотами хранилища.</p>
     *
     * <p>Идентификаторы слотов объединяются в порядке
     * INPUT, OUTPUT, SERVICE. Повторяющиеся идентификаторы
     * исключаются с сохранением первого появления.</p>
     *
     * <p>Пустой зарегистрированный маршрут допускается
     * и создаёт обработчик без доступных внешних индексов.</p>
     *
     * <p>При создании обработчика не проверяются
     * текущий режим, доступность порта, содержимое
     * хранилища и допустимость конкретных предметов.</p>
     *
     * @param portId  идентификатор предметного порта
     * @param policy  политика предметных портов
     * @param routing проверенная конфигурация маршрутов
     * @param storage внутреннее предметное хранилище
     * @throws NullPointerException     если любой обязательный
     *                                  аргумент равен {@code null}
     * @throws IllegalArgumentException если маршрут порта отсутствует
     *                                  или содержит идентификатор слота,
     *                                  отсутствующий в хранилище
     */
    public ItemPortHandler(
        @NonNull ItemPortId portId,
        @NonNull PortPolicy<ItemPortId, ItemPortMode> policy,
        @NonNull ItemPortRouting routing,
        @NonNull MachineItemStorage storage
    )
    {
        this.portId = Objects.requireNonNull(portId, "portId cannot be null");
        this.policy = Objects.requireNonNull(policy, "policy cannot be null");
        ItemPortRouting portRouting = Objects.requireNonNull(routing, "routing cannot be null");
        this.storage = Objects.requireNonNull(storage, "storage cannot be null");

        this.route =
            portRouting.findRoute(this.portId).orElseThrow(() -> new IllegalArgumentException(
                "Item port '%s' has no route".formatted(this.portId.value())));

        this.slotIds = collectSlotIds(this.route);
        this.slotIndices = resolveSlotIndices(this.slotIds);
    }

    /**
     * Возвращает количество внешних слотов,
     * представленных логическим обработчиком.
     *
     * <p>Учитываются все уникальные идентификаторы
     * из маршрутов INPUT, OUTPUT и SERVICE.</p>
     *
     * <p>Количество слотов не зависит от текущего
     * режима, доступности порта и содержимого
     * внутреннего хранилища.</p>
     *
     * @return количество внешних слотов
     */
    @Override
    public int size() {
        return this.slotIndices.length;
    }

    /**
     * Возвращает предметный ресурс соответствующего
     * внутреннего слота.
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * @param index внешний индекс слота
     * @return предметный ресурс внутреннего слота
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public @NonNull ItemResource getResource(int index) {
        int storageIndex = this.toStorageIndex(index);
        return this.storage.getResource(storageIndex);
    }

    /**
     * Возвращает количество предметов
     * в соответствующем внутреннем слоте.
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * @param index внешний индекс слота
     * @return количество предметов во внутреннем слоте
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public long getAmountAsLong(int index) {
        int storageIndex = this.toStorageIndex(index);
        return this.storage.getAmountAsLong(storageIndex);
    }

    /**
     * Возвращает вместимость соответствующего
     * внутреннего слота для указанного предметного ресурса.
     *
     * <p>Вместимость определяется внутренним хранилищем
     * с учётом определения слота, допустимости ресурса
     * и максимального размера его стака.</p>
     *
     * <p>Для пустого ресурса возвращается общая
     * оценка вместимости согласно контракту хранилища.</p>
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * @param index    внешний индекс слота
     * @param resource предметный ресурс
     * @return вместимость внутреннего слота
     * @throws NullPointerException      если resource равен {@code null}
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public long getCapacityAsLong(int index, @NonNull ItemResource resource)
    {
        int storageIndex = this.toStorageIndex(index);
        return this.storage.getCapacityAsLong(storageIndex, resource);
    }

    /**
     * Проверяет допустимость предметного ресурса
     * для соответствующего внутреннего слота.
     *
     * <p>Проверка напрямую делегируется
     * внутреннему хранилищу.</p>
     *
     * <p>Результат не определяет разрешение
     * на внешнюю вставку предметов и не зависит
     * от текущего режима или доступности порта.</p>
     *
     * <p>Пустой предметный ресурс считается
     * недопустимым.</p>
     *
     * @param index    внешний индекс слота
     * @param resource проверяемый предметный ресурс
     * @return {@code true}, если ресурс допустим
     * для внутреннего слота, иначе {@code false}
     * @throws NullPointerException      если resource равен {@code null}
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public boolean isValid(int index, @NonNull ItemResource resource)
    {
        int storageIndex = this.toStorageIndex(index);
        return this.storage.isValid(storageIndex, resource);
    }

    /**
     * Выполняет вставку предметного ресурса
     * в соответствующий внутренний слот.
     *
     * <p>Вставка разрешена только при доступном
     * предметном порте в режиме {@link ItemPortMode#INPUT},
     * если идентификатор слота присутствует
     * в маршруте вставки.</p>
     *
     * <p>При запрещённой операции возвращается ноль
     * без обращения к внутреннему хранилищу.</p>
     *
     * <p>Нулевое количество после проверки аргументов
     * и внешнего индекса возвращает ноль без обращения
     * к политике порта или хранилищу.</p>
     *
     * <p>Разрешённая операция делегируется внутреннему
     * хранилищу с использованием переданного
     * транзакционного контекста.</p>
     *
     * <p>Допустимость ресурса, совместимость содержимого
     * и доступная вместимость определяются хранилищем.
     * Частичная вставка допускается.</p>
     *
     * <p>Метод не создаёт собственных транзакций
     * и не управляет их завершением.</p>
     *
     * @param index       внешний индекс слота
     * @param resource    вставляемый предметный ресурс
     * @param amount      запрашиваемое количество предметов
     * @param transaction транзакционный контекст операции
     * @return фактически вставленное количество предметов
     * @throws NullPointerException      если resource или transaction
     *                                   равен {@code null}
     * @throws IllegalArgumentException  если ресурс пуст
     *                                   или количество отрицательно
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public int insert(
        int index,
        @NonNull ItemResource resource,
        int amount,
        @NonNull TransactionContext transaction
    )
    {
        Objects.requireNonNull(resource, "resource cannot be null");
        Objects.requireNonNull(transaction, "transaction cannot be null");
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        int storageIndex = this.toStorageIndex(index);

        if (amount == 0) {
            return 0;
        }

        if (!this.canInsert(index)) {
            return 0;
        }

        return this.storage.insert(storageIndex, resource, amount, transaction);
    }

    /**
     * Выполняет извлечение предметного ресурса
     * из соответствующего внутреннего слота.
     *
     * <p>Извлечение разрешено только при доступном
     * предметном порте и соответствии идентификатора
     * слота текущему маршруту:</p>
     *
     * <ul>
     *     <li>{@link ItemPortMode#OUTPUT} — маршрут
     *         обычного извлечения;</li>
     *     <li>{@link ItemPortMode#SERVICE} — маршрут
     *         сервисного извлечения.</li>
     * </ul>
     *
     * <p>При запрещённой операции возвращается ноль
     * без обращения к внутреннему хранилищу.</p>
     *
     * <p>Нулевое количество после проверки аргументов
     * и внешнего индекса возвращает ноль без обращения
     * к политике порта или хранилищу.</p>
     *
     * <p>Разрешённая операция делегируется внутреннему
     * хранилищу с использованием переданного
     * транзакционного контекста.</p>
     *
     * <p>Совместимость ресурса и доступное количество
     * определяются хранилищем. Частичное извлечение
     * допускается. Фильтр вставки предметов
     * дополнительно не проверяется.</p>
     *
     * <p>Метод не создаёт собственных транзакций
     * и не управляет их завершением.</p>
     *
     * @param index       внешний индекс слота
     * @param resource    извлекаемый предметный ресурс
     * @param amount      запрашиваемое количество предметов
     * @param transaction транзакционный контекст операции
     * @return фактически извлечённое количество предметов
     * @throws NullPointerException      если resource или transaction
     *                                   равен {@code null}
     * @throws IllegalArgumentException  если ресурс пуст
     *                                   или количество отрицательно
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    @Override
    public int extract(
        int index,
        @NonNull ItemResource resource,
        int amount,
        @NonNull TransactionContext transaction
    )
    {
        Objects.requireNonNull(resource, "resource cannot be null");
        Objects.requireNonNull(transaction, "transaction cannot be null");
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        int storageIndex = this.toStorageIndex(index);

        if (amount == 0) {
            return 0;
        }

        if (!this.canExtract(index)) {
            return 0;
        }

        return this.storage.extract(storageIndex, resource, amount, transaction);
    }

    /**
     * Формирует упорядоченный список уникальных
     * идентификаторов слотов предметного порта.
     *
     * <p>Идентификаторы собираются последовательно
     * из маршрутов INPUT, OUTPUT и SERVICE.</p>
     *
     * <p>Повторяющиеся идентификаторы исключаются
     * с сохранением первого появления.</p>
     *
     * <p>Полученный неизменяемый список определяет
     * порядок внешних индексов обработчика.</p>
     *
     * @param route маршрут предметного порта
     * @return неизменяемый список уникальных
     * идентификаторов слотов
     * @throws NullPointerException если route равен {@code null}
     */
    private static @NonNull @Unmodifiable List<ItemSlotId> collectSlotIds(
        @NonNull ItemPortRoute route
    )
    {
        Objects.requireNonNull(route, "route cannot be null");

        Set<ItemSlotId> slotIds = new LinkedHashSet<>();
        slotIds.addAll(route.inputSlots());
        slotIds.addAll(route.outputSlots());
        slotIds.addAll(route.serviceSlots());

        return List.copyOf(slotIds);
    }

    /**
     * Разрешает идентификаторы слотов
     * во внутренние индексы предметного хранилища.
     *
     * <p>Порядок элементов результирующего массива
     * соответствует порядку переданных идентификаторов.</p>
     *
     * <p>Каждый элемент массива определяет внутренний
     * индекс слота для соответствующего внешнего
     * индекса обработчика.</p>
     *
     * @param slotIds упорядоченные идентификаторы слотов
     * @return массив внутренних индексов хранилища
     * @throws NullPointerException     если slotIds равен {@code null}
     * @throws IllegalArgumentException если указанный слот
     *                                  отсутствует в хранилище
     */
    private int @NonNull [] resolveSlotIndices(
        @NonNull List<ItemSlotId> slotIds
    )
    {
        Objects.requireNonNull(slotIds, "slotIds cannot be null");
        int[] indices = new int[slotIds.size()];

        for (int index = 0; index < slotIds.size(); index++) {
            OptionalInt slotIndex = this.storage.findSlotIndex(slotIds.get(index));
            if (slotIndex.isEmpty()) {
                throw new IllegalArgumentException("Unknown item slot '%s'".formatted(slotIds.get(
                    index).value()));
            }
            indices[index] = slotIndex.getAsInt();
        }

        return indices;
    }

    /**
     * Преобразует внешний индекс предметного порта
     * во внутренний индекс хранилища.
     *
     * <p>Использует сопоставление, сформированное
     * при создании обработчика.</p>
     *
     * @param externalIndex внешний индекс слота
     * @return соответствующий внутренний индекс хранилища
     * @throws IndexOutOfBoundsException если внешний индекс
     *                                   находится за допустимыми границами
     */
    private int toStorageIndex(int externalIndex) {
        if (externalIndex < 0 || externalIndex >= this.slotIndices.length) {
            throw new IndexOutOfBoundsException("Invalid external item slot index: " +
                externalIndex);
        }

        return this.slotIndices[externalIndex];
    }

    /**
     * Проверяет разрешение на вставку предметов
     * через указанный внешний индекс.
     *
     * <p>Вставка разрешена, если порт доступен,
     * его текущий режим — INPUT, а идентификатор
     * слота присутствует в маршруте вставки.</p>
     *
     * <p>Доступность и текущий режим проверяются
     * при каждом вызове. При недоступном порте
     * текущий режим не запрашивается.</p>
     *
     * <p>Не проверяет содержимое, вместимость
     * и фильтр внутреннего слота.</p>
     *
     * @param externalIndex предварительно проверенный
     *                      внешний индекс слота
     * @return {@code true}, если вставка разрешена
     * политикой и маршрутизацией, иначе {@code false}
     */
    private boolean canInsert(int externalIndex) {
        ItemSlotId slotId = this.slotIds.get(externalIndex);

        if (!this.policy.isAvailable(this.portId)) {
            return false;
        }
        ItemPortMode mode = this.policy.getMode(this.portId);

        return mode == ItemPortMode.INPUT && this.route.inputSlots().contains(slotId);
    }

    /**
     * Проверяет разрешение на извлечение предметов
     * через указанный внешний индекс.
     *
     * <p>При доступном порте в режиме OUTPUT
     * идентификатор слота проверяется по маршруту
     * обычного извлечения.</p>
     *
     * <p>При доступном порте в режиме SERVICE
     * идентификатор слота проверяется по маршруту
     * сервисного извлечения.</p>
     *
     * <p>В остальных режимах извлечение запрещено.</p>
     *
     * <p>Доступность и текущий режим проверяются
     * при каждом вызове. При недоступном порте
     * текущий режим не запрашивается.</p>
     *
     * <p>Не проверяет содержимое, количество
     * и фильтр внутреннего слота.</p>
     *
     * @param externalIndex предварительно проверенный
     *                      внешний индекс слота
     * @return {@code true}, если извлечение разрешено
     * политикой и маршрутизацией, иначе {@code false}
     */
    private boolean canExtract(int externalIndex) {
        ItemSlotId slotId = this.slotIds.get(externalIndex);

        if (!this.policy.isAvailable(this.portId)) {
            return false;
        }

        ItemPortMode mode = this.policy.getMode(this.portId);

        return switch (mode) {
            case OUTPUT -> this.route.outputSlots().contains(slotId);
            case SERVICE -> this.route.serviceSlots().contains(slotId);
            default -> false;
        };
    }
}
