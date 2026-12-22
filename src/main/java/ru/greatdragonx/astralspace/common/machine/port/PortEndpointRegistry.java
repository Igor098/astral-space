package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * Реестр физических привязок ресурсных портов.
 *
 * <p>Хранит не более одной актуальной физической
 * привязки для каждого логического порта.</p>
 *
 * <p>Переиспользует внешние обработчики при сохранении
 * мировой точки и обеспечивает необратимый отзыв
 * заменённых или удалённых привязок.</p>
 *
 * <p>Не определяет режимы, доступность портов
 * и физическую принадлежность точек самостоятельно.
 * Не управляет жизненным циклом механизма
 * и не публикует ресурсные изменения.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @param <H> тип обработчиков
 */
public final class PortEndpointRegistry<I extends PortId<?>, H> {
    private final Map<I, Binding> bindings = new HashMap<>();
    private final Function<I, H> delegateProvider;
    private final BiFunction<H, BooleanSupplier, H> handlerFactory;
    private final BooleanSupplier accessGate;
    private final BiPredicate<I, WorldPortPoint> endpointValidity;

    /**
     * Физическая привязка ресурсного порта
     * к мировой точке подключения.
     *
     * <p>Действительность привязки определяется
     * идентичностью объекта в реестре,
     * а не только идентификатором порта
     * и равенством мировой точки.</p>
     *
     * <p>Удаление или замена привязки
     * необратимо отзывает связанный
     * с ней внешний обработчик.</p>
     */
    private final class Binding {
        private final I portId;
        private final WorldPortPoint worldPoint;
        private final H handler;

        /**
         * Создаёт физическую привязку
         * с собственным внешним обработчиком.
         *
         * <p>Создание объекта не регистрирует
         * привязку и не делает её действительной.</p>
         *
         * @param portId     идентификатор ресурсного порта
         * @param worldPoint мировая точка подключения порта
         * @param delegate   логический обработчик порта
         * @throws NullPointerException если результат фабрики
         *                              равен {@code null}
         */
        private Binding(@NonNull I portId, @NonNull WorldPortPoint worldPoint, @NonNull H delegate)
        {
            this.portId = portId;
            this.worldPoint = worldPoint;
            this.handler = Objects.requireNonNull(
                PortEndpointRegistry.this.handlerFactory.apply(delegate,
                    this::isValid
                ),
                "handlerFactory returned null"
            );
        }

        /**
         * Проверяет текущую действительность
         * физической привязки.
         *
         * <p>Последовательно проверяет runtime-допуск,
         * идентичность зарегистрированной привязки
         * и действительность мировой точки.</p>
         *
         * <p>Отрицательный результат проверки
         * не изменяет состояние реестра.</p>
         *
         * @return true, если привязка действительна
         */
        private boolean isValid() {
            if (!PortEndpointRegistry.this.accessGate.getAsBoolean()) {
                return false;
            }

            if (PortEndpointRegistry.this.bindings.get(this.portId) != this) {
                return false;
            }

            return PortEndpointRegistry.this.endpointValidity.test(this.portId, this.worldPoint);
        }
    }

    /**
     * Создаёт реестр физических привязок
     * ресурсных портов.
     *
     * <p>Переданные зависимости используются
     * при создании обработчиков и динамической
     * проверке действительности привязок.</p>
     *
     * <p>Конструктор не вызывает переданные
     * зависимости.</p>
     *
     * @param delegateProvider источник логических
     *                         обработчиков портов
     * @param handlerFactory   фабрика новых внешних
     *                         обработчиков с собственной
     *                         проверкой действительности
     * @param accessGate       источник текущего
     *                         runtime-допуска
     * @param endpointValidity предикат действительности
     *                         физической точки порта
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     */
    public PortEndpointRegistry(
        @NonNull Function<I, H> delegateProvider,
        @NonNull BiFunction<H, BooleanSupplier, H> handlerFactory,
        @NonNull BooleanSupplier accessGate,
        @NonNull BiPredicate<I, WorldPortPoint> endpointValidity
    )
    {
        this.delegateProvider = Objects.requireNonNull(
            delegateProvider,
            "delegateProvider cannot be null"
        );
        this.handlerFactory = Objects.requireNonNull(
            handlerFactory,
            "handlerFactory cannot be null"
        );
        this.accessGate = Objects.requireNonNull(accessGate, "accessGate cannot be null");
        this.endpointValidity = Objects.requireNonNull(
            endpointValidity,
            "endpointValidity cannot be null"
        );
    }

    /**
     * Возвращает внешний обработчик указанного порта
     * или создаёт новую физическую привязку.
     *
     * <p>При совпадении мировой точки возвращает
     * ранее зарегистрированный обработчик без обращения
     * к переданным зависимостям.</p>
     *
     * <p>При изменении мировой точки создаёт новую
     * привязку и необратимо отзывает предыдущую
     * после успешного создания обработчика.</p>
     *
     * <p>Не проверяет доступность и предоставление
     * порта самостоятельно.</p>
     *
     * @param portId     идентификатор ресурсного порта
     * @param worldPoint мировая точка подключения порта
     * @return внешний обработчик порта
     * @throws NullPointerException  если любой аргумент
     *                               или результат фабрики
     *                               равен {@code null}
     * @throws IllegalStateException если логический
     *                               обработчик отсутствует
     */
    public @NonNull H getOrCreate(@NonNull I portId, @NonNull WorldPortPoint worldPoint)
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(worldPoint, "worldPoint cannot be null");

        Binding binding = this.bindings.get(portId);
        if (binding != null && binding.worldPoint.equals(worldPoint)) {
            return binding.handler;
        }

        H delegate = this.delegateProvider.apply(portId);
        if (delegate == null) {
            throw new IllegalStateException("Port handler is missing for port: " + portId);
        }

        Binding newBinding = new Binding(portId, worldPoint, delegate);
        this.bindings.put(portId, newBinding);

        return newBinding.handler;
    }

    /**
     * Необратимо отзывает физическую привязку
     * указанного ресурсного порта.
     *
     * <p>Не проверяет доступность порта.
     * Если привязка отсутствует,
     * состояние реестра не изменяется.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @throws NullPointerException если portId равен
     *                              {@code null}
     */
    public void revoke(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");

        this.bindings.remove(portId);
    }

    /**
     * Необратимо отзывает привязки портов,
     * мировые точки которых изменились
     * или отсутствуют.
     *
     * <p>Рассматривает только зарегистрированные
     * физические привязки независимо от доступности
     * и предоставления портов.</p>
     *
     * <p>Привязки с неизменившимися мировыми точками
     * сохраняются.</p>
     *
     * <p>Порядок обхода привязок не гарантируется.
     * При исключении ранее выполненные удаления
     * не отменяются.</p>
     *
     * @param resolvePort источник актуальной
     *                    мировой точки порта
     * @throws NullPointerException если resolvePort
     *                              или результат его вызова
     *                              равен {@code null}
     */
    public void revokeMoved(
        @NonNull Function<I, Optional<WorldPortPoint>> resolvePort
    )
    {
        Objects.requireNonNull(resolvePort, "resolvePort cannot be null");

        this.bindings.values().removeIf(binding -> {
            Optional<WorldPortPoint> currentPoint = Objects.requireNonNull(
                resolvePort.apply(binding.portId),
                "resolvePort returned null"
            );

            return currentPoint.filter(binding.worldPoint::equals).isEmpty();
        });
    }

    /**
     * Необратимо отзывает все зарегистрированные
     * физические привязки ресурсных портов.
     *
     * <p>Не вызывает переданные зависимости.
     * Повторное создание привязок не восстанавливает
     * действительность ранее выданных обработчиков.</p>
     */
    public void clear() {
        this.bindings.clear();
    }
}
