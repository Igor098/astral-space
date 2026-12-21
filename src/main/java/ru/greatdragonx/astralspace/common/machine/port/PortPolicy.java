package ru.greatdragonx.astralspace.common.machine.port;

import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Определяет правила доступа и допустимые режимы
 * работы ресурсных портов механизма.
 *
 * <p>Политика отвечает за определение эффективного
 * режима порта, его текущей доступности
 * и допустимости изменения режима.</p>
 *
 * <p>Доступность порта не зависит от возможности
 * изменения его режима.</p>
 *
 * <p>Политика не изменяет конфигурацию портов,
 * не выполняет передачу ресурсов, не определяет
 * маршрутизацию и не управляет физическими
 * привязками.</p>
 *
 * <p>Разрешения вычисляются при каждом обращении
 * без кеширования результатов.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @param <M> тип режимов работы портов
 */
public interface PortPolicy<I extends PortId<M>, M extends Enum<M> & PortMode> {
    /**
     * Возвращает эффективный режим указанного порта
     * независимо от его текущей доступности.
     *
     * <p>Для неизвестного идентификатора возвращается
     * режим отказа, заданный реализации политики.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return эффективный режим порта, не равный {@code null}
     * @throws NullPointerException если portId равен {@code null}
     */
    @NonNull M getMode(@NonNull I portId);

    /**
     * Проверяет текущую доступность ресурсного порта.
     *
     * <p>Доступность определяется независимо от режима
     * порта и возможности его изменения.</p>
     *
     * <p>Для неизвестного идентификатора возвращает
     * {@code false}.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return {@code true}, если порт известен и доступен
     * @throws NullPointerException если portId равен {@code null}
     */
    boolean isAvailable(@NonNull I portId);

    /**
     * Проверяет допустимость установки указанного
     * режима ресурсного порта.
     *
     * <p>Проверка не зависит от текущей доступности
     * порта и его эффективного режима.</p>
     *
     * <p>Для фиксированных портов и неизвестных
     * идентификаторов возвращает {@code false}.</p>
     *
     * <p>Метод не изменяет конфигурацию порта.</p>
     *
     * @param portId  идентификатор ресурсного порта
     * @param newMode запрашиваемый режим порта
     * @return {@code true}, если установка режима разрешена
     * @throws NullPointerException если один из аргументов
     *                              равен {@code null}
     */
    boolean canChangeMode(@NonNull I portId, @NonNull M newMode);

    /**
     * Проверяет разрешение на приём ресурса
     * через указанный порт.
     *
     * <p>Приём разрешён, если порт доступен
     * и его эффективный режим разрешает вставку.</p>
     *
     * <p>Если порт недоступен, его режим
     * не запрашивается.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return {@code true}, если политика разрешает
     * приём ресурса
     * @throws NullPointerException если portId равен {@code null}
     */
    default boolean allowsInsert(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return isAvailable(portId) && getMode(portId).allowsInsert();
    }

    /**
     * Проверяет разрешение на выдачу ресурса
     * через указанный порт.
     *
     * <p>Выдача разрешена, если порт доступен
     * и его эффективный режим разрешает извлечение.</p>
     *
     * <p>Если порт недоступен, его режим
     * не запрашивается.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return {@code true}, если политика разрешает
     * выдачу ресурса
     * @throws NullPointerException если portId равен {@code null}
     */
    default boolean allowsExtract(@NonNull I portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return isAvailable(portId) && getMode(portId).allowsExtract();
    }
}
