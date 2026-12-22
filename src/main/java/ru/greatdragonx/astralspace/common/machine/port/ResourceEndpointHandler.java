package ru.greatdragonx.astralspace.common.machine.port;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Декоратор ресурсного обработчика,
 * контролирующий актуальность физической
 * точки подключения механизма.
 *
 * <p>Перед обращением к делегату проверяет
 * действительность физической привязки
 * через переданный {@link BooleanSupplier}.</p>
 *
 * <p>При недействительной привязке возвращает
 * нейтральные значения без обращения к делегату.</p>
 *
 * <p>Не кэширует результат проверки актуальности.
 * Управление жизненным циклом физической привязки
 * является ответственностью владельца обработчика.</p>
 *
 * <p>Не содержит собственного хранилища,
 * политики портов, маршрутизации и логики
 * управления транзакциями.</p>
 *
 * @param <R> тип передаваемого ресурса
 * @see ResourceHandler
 */
public final class ResourceEndpointHandler<R extends Resource> implements ResourceHandler<R> {
    private final ResourceHandler<R> delegate;
    private final BooleanSupplier validity;
    private final R emptyResource;

    /**
     * Создаёт декоратор ресурсного обработчика
     * с динамической проверкой физической привязки.
     *
     * <p>Конструктор не обращается к делегату
     * и не выполняет проверку актуальности.</p>
     *
     * @param delegate      обработчик, которому делегируются
     *                      ресурсные операции
     * @param validity      источник актуального состояния
     *                      физической привязки
     * @param emptyResource пустой ресурс, возвращаемый
     *                      при недействительной привязке
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null}
     * @throws IllegalArgumentException если переданный
     *                                  ресурс не является пустым
     */
    public ResourceEndpointHandler(
        @NonNull ResourceHandler<R> delegate,
        @NonNull BooleanSupplier validity,
        @NonNull R emptyResource
    )
    {
        this.delegate = Objects.requireNonNull(delegate, "delegate cannot be null");
        this.validity = Objects.requireNonNull(validity, "validity cannot be null");
        this.emptyResource = Objects.requireNonNull(emptyResource, "emptyResource cannot be null");

        if (!emptyResource.isEmpty()) {
            throw new IllegalArgumentException("emptyResource must be empty");
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>При действительной физической привязке
     * возвращает количество доступных индексов делегата.</p>
     *
     * <p>При недействительной привязке возвращает
     * {@code 0} без обращения к делегату.</p>
     *
     * <p>Количество доступных индексов может изменяться
     * при изменении действительности физической привязки.</p>
     */
    @Override
    public int size() {
        if (!this.validity.getAsBoolean()) {
            return 0;
        }

        return this.delegate.size();
    }

    /**
     * {@inheritDoc}
     *
     * <p>При действительной физической привязке
     * возвращает ресурс делегата
     * по указанному индексу.</p>
     *
     * <p>При недействительной привязке возвращает
     * {@code emptyResource} без обращения
     * к делегату и проверки индекса.</p>
     */
    @Override
    public @NonNull R getResource(int index) {
        if (!this.validity.getAsBoolean()) {
            return this.emptyResource;
        }

        return this.delegate.getResource(index);
    }

    /**
     * {@inheritDoc}
     *
     * <p>При действительной физической привязке
     * возвращает количество ресурса делегата
     * по указанному индексу.</p>
     *
     * <p>При недействительной привязке возвращает
     * {@code 0L} без обращения к делегату
     * и проверки индекса.</p>
     */
    @Override
    public long getAmountAsLong(int index) {
        if (!this.validity.getAsBoolean()) {
            return 0L;
        }

        return this.delegate.getAmountAsLong(index);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет обязательность ресурса
     * независимо от действительности физической привязки.</p>
     *
     * <p>При действительной привязке возвращает
     * вместимость по указанному индексу
     * для ресурса.</p>
     *
     * <p>При недействительной привязке возвращает
     * {@code 0L} без обращения к делегату
     * и проверки индекса.</p>
     *
     * @throws NullPointerException если ресурс равен {@code null}
     */
    @Override
    public long getCapacityAsLong(int index, @NonNull R resource) {
        Objects.requireNonNull(resource, "resource cannot be null");

        if (!this.validity.getAsBoolean()) {
            return 0L;
        }

        return this.delegate.getCapacityAsLong(index, resource);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет обязательность ресурса
     * независимо от действительности физической привязки.</p>
     *
     * <p>При действительной привязке делегирует
     * проверку допустимости ресурса
     * для указанного индекса.</p>
     *
     * <p>При недействительной привязке возвращает
     * {@code false} без обращения к делегату
     * и проверки индекса.</p>
     *
     * @throws NullPointerException если ресурс равен {@code null}
     */
    @Override
    public boolean isValid(int index, @NonNull R resource) {
        Objects.requireNonNull(resource, "resource cannot be null");

        if (!this.validity.getAsBoolean()) {
            return false;
        }

        return this.delegate.isValid(index, resource);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет корректность ресурса, количества
     * и транзакционного контекста независимо
     * от действительности физической привязки.</p>
     *
     * <p>Нулевой запрос после проверки аргументов
     * возвращает {@code 0} без проверки актуальности,
     * индекса и обращения к делегату.</p>
     *
     * <p>При недействительной физической привязке
     * возвращает {@code 0} без делегирования
     * и проверки индекса.</p>
     *
     * <p>При действительной привязке передаёт
     * делегату исходный индекс, ресурс,
     * количество и транзакционный контекст,
     * возвращая полученный результат без изменений.</p>
     *
     * <p>Проверка индекса, разрешения на вставку,
     * допустимости ресурса и доступной вместимости
     * является ответственностью делегата.</p>
     *
     * @throws NullPointerException     если ресурс
     *                                  или транзакционный контекст
     *                                  равен {@code null}
     * @throws IllegalArgumentException если ресурс пуст
     *                                  или количество отрицательное
     */
    @Override
    public int insert(
        int index,
        @NonNull R resource,
        int amount,
        @NonNull TransactionContext transaction
    )
    {
        Objects.requireNonNull(resource, "resource cannot be null");
        Objects.requireNonNull(transaction, "transaction cannot be null");
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        if (amount == 0) {
            return 0;
        }

        if (!this.validity.getAsBoolean()) {
            return 0;
        }

        return this.delegate.insert(index, resource, amount, transaction);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Проверяет корректность ресурса, количества
     * и транзакционного контекста независимо
     * от действительности физической привязки.</p>
     *
     * <p>Нулевой запрос после проверки аргументов
     * возвращает {@code 0} без проверки актуальности,
     * индекса и обращения к делегату.</p>
     *
     * <p>При недействительной физической привязке
     * возвращает {@code 0} без делегирования
     * и проверки индекса.</p>
     *
     * <p>При действительной привязке передаёт
     * делегату исходный индекс, ресурс,
     * количество и транзакционный контекст,
     * возвращая полученный результат без изменений.</p>
     *
     * <p>Проверка индекса, разрешения на извлечение,
     * совместимости ресурса и доступного количества
     * является ответственностью делегата.</p>
     *
     * @throws NullPointerException     если ресурс
     *                                  или транзакционный контекст
     *                                  равен {@code null}
     * @throws IllegalArgumentException если ресурс пуст
     *                                  или количество отрицательное
     */
    @Override
    public int extract(
        int index,
        @NonNull R resource,
        int amount,
        @NonNull TransactionContext transaction
    )
    {
        Objects.requireNonNull(resource, "resource cannot be null");
        Objects.requireNonNull(transaction, "transaction cannot be null");
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        if (amount == 0) {
            return 0;
        }

        if (!this.validity.getAsBoolean()) {
            return 0;
        }

        return this.delegate.extract(index, resource, amount, transaction);
    }
}
