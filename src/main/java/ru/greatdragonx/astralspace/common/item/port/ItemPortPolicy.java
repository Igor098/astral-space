package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Определяет правила доступа и допустимые режимы работы
 * предметных портов механизма.
 *
 * <p>Политика отвечает за определение текущего режима порта,
 * его доступности и возможности изменения конфигурации.</p>
 *
 * <p>Поддерживаются четыре режима:
 * {@link ItemPortMode#INPUT},
 * {@link ItemPortMode#OUTPUT},
 * {@link ItemPortMode#DISABLED} и
 * {@link ItemPortMode#SERVICE}.
 * Одновременная вставка и извлечение предметов
 * через один порт не допускаются.</p>
 *
 * <p>Политика может использоваться как механизмами
 * с фиксированными портами, так и механизмами
 * с пользовательской настройкой режимов.</p>
 *
 * <p>Доступность порта не зависит от возможности
 * изменения его режима.</p>
 *
 * <p>Для неизвестных идентификаторов реализации должны
 * возвращать {@link ItemPortMode#DISABLED} из
 * {@link #getMode(ItemPortId)} и {@code false}
 * из {@link #isAvailable(ItemPortId)} и
 * {@link #canChangeMode(ItemPortId, ItemPortMode)}.</p>
 *
 * <p>Политика не выполняет передачу предметов,
 * не управляет предметным хранилищем, не определяет
 * маршруты доступа к слотам и не изменяет настройки
 * портов самостоятельно.</p>
 *
 * <p>Проверки разрешений должны выполняться непосредственно
 * при предметных операциях, чтобы ранее полученные
 * обработчики не могли обойти изменившиеся ограничения.</p>
 */
public interface ItemPortPolicy {
    /**
     * Возвращает текущий эффективный режим
     * указанного предметного порта.
     *
     * <p>Режим определяет допустимые операции с предметами,
     * но сам по себе не гарантирует физическую
     * доступность порта.</p>
     *
     * <p>Для неизвестного идентификатора реализация должна
     * возвращать {@link ItemPortMode#DISABLED}.</p>
     *
     * @param portId идентификатор предметного порта
     * @return текущий режим порта;
     * {@link ItemPortMode#DISABLED},
     * если порт неизвестен
     * @throws NullPointerException если {@code portId == null}
     */
    ItemPortMode getMode(@NonNull ItemPortId portId);

    /**
     * Проверяет текущую доступность предметного порта.
     *
     * <p>Доступность может зависеть от состояния механизма,
     * наличия необходимых компонентов, формирования
     * мультиблочной структуры и других условий.</p>
     *
     * <p>Метод не проверяет текущий режим порта.
     * Порт в режиме {@link ItemPortMode#DISABLED}
     * может оставаться физически доступным.</p>
     *
     * <p>Для неизвестного идентификатора реализация должна
     * возвращать {@code false}.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если порт существует
     * и в данный момент доступен;
     * иначе {@code false}
     * @throws NullPointerException если {@code portId == null}
     */
    boolean isAvailable(@NonNull ItemPortId portId);

    /**
     * Проверяет возможность изменения режима предметного порта.
     *
     * <p>Для портов с фиксированным режимом метод должен
     * возвращать {@code false}, даже если запрошенный режим
     * совпадает с текущим.</p>
     *
     * <p>Для настраиваемых портов результат определяется
     * набором допустимых режимов конкретного механизма.</p>
     *
     * <p>Проверка не зависит от текущей физической
     * доступности порта.</p>
     *
     * <p>Метод не изменяет состояние порта.
     * Изменение конфигурации выполняется отдельно
     * после соответствующей проверки.</p>
     *
     * <p>Для неизвестного идентификатора реализация должна
     * возвращать {@code false}.</p>
     *
     * @param portId  идентификатор предметного порта
     * @param newMode запрашиваемый режим работы порта
     * @return {@code true}, если изменение режима разрешено;
     * иначе {@code false}
     * @throws NullPointerException если {@code portId}
     *                              или {@code newMode}
     *                              равен {@code null}
     */
    boolean canChangeMode(
        @NonNull ItemPortId portId,
        @NonNull ItemPortMode newMode
    );

    /**
     * Проверяет возможность вставки предметов
     * через указанный порт.
     *
     * <p>Вставка разрешена только при одновременном
     * выполнении двух условий:</p>
     *
     * <ul>
     *   <li>Порт доступен согласно {@link #isAvailable(ItemPortId)}.</li>
     *   <li>Текущий режим разрешает вставку предметов.</li>
     * </ul>
     *
     * <p>Метод не учитывает маршрутизацию, содержимое
     * предметного хранилища и ограничения отдельных слотов.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если вставка предметов разрешена;
     * иначе {@code false}
     * @throws NullPointerException если {@code portId == null}
     */
    default boolean allowsInsert(@NonNull ItemPortId portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return isAvailable(portId) && getMode(portId).allowsInsert();
    }

    /**
     * Проверяет возможность извлечения предметов
     * через указанный порт.
     *
     * <p>Извлечение разрешено только при одновременном
     * выполнении двух условий:</p>
     *
     * <ul>
     *   <li>Порт доступен согласно {@link #isAvailable(ItemPortId)}.</li>
     *   <li>Текущий режим разрешает извлечение предметов.</li>
     * </ul>
     *
     * <p>Метод не определяет маршруты извлечения
     * для режимов {@link ItemPortMode#OUTPUT}
     * и {@link ItemPortMode#SERVICE}, не учитывает
     * содержимое хранилища и ограничения отдельных слотов.</p>
     *
     * @param portId идентификатор предметного порта
     * @return {@code true}, если извлечение предметов разрешено;
     * иначе {@code false}
     * @throws NullPointerException если {@code portId == null}
     */
    default boolean allowsExtract(@NonNull ItemPortId portId) {
        Objects.requireNonNull(portId, "portId cannot be null");
        return isAvailable(portId) && getMode(portId).allowsExtract();
    }
}
