package ru.greatdragonx.astralspace.common.machine.port;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;

import java.util.*;

/**
 * Отслеживает предоставляемые физические точки
 * ресурсных портов механизма.
 *
 * <p>Хранит последний согласованный снимок
 * предоставляемых точек и накапливает изменения
 * при его обновлении или закрытии.</p>
 *
 * <p>Не определяет доступность портов самостоятельно,
 * не управляет физическими привязками
 * и не публикует ресурсные изменения.</p>
 *
 * @param <I> тип идентификаторов ресурсных портов
 * @see MachineResourceChanges
 */
public final class PortExposureTracker<I extends PortId<?>> {
    private final List<I> portIds;
    private final Set<I> knownPortIds;

    private Map<I, WorldPortPoint> exposedPorts = Map.of();

    /**
     * Создаёт компонент отслеживания предоставления
     * ресурсных портов.
     *
     * <p>Сохраняет порядок переданных идентификаторов.
     * Повторяющиеся идентификаторы не допускаются.
     * Пустой список допустим.</p>
     *
     * <p>Начальный снимок предоставляемых
     * точек является пустым.</p>
     *
     * @param portIds идентификаторы известных портов
     *                в порядке их декларации
     * @throws NullPointerException     если список или
     *                                  его элемент равен
     *                                  {@code null}
     * @throws IllegalArgumentException если идентификатор
     *                                  порта повторяется
     */
    public PortExposureTracker(@NonNull List<I> portIds) {
        this.portIds = List.copyOf(Objects.requireNonNull(portIds, "portIds cannot be null"));

        Set<I> knownPorts = new HashSet<>();

        for (I portId : this.portIds) {
            if (!knownPorts.add(portId)) {
                throw new IllegalArgumentException("Duplicate port ID: " + portId.value());
            }
        }

        this.knownPortIds = Set.copyOf(knownPorts);
    }

    /**
     * Возвращает мировую точку порта
     * из последнего согласованного снимка.
     *
     * <p>Не вычисляет актуальную доступность порта
     * и не изменяет состояние снимка.</p>
     *
     * @param portId идентификатор ресурсного порта
     * @return мировая точка предоставляемого порта
     * либо пустой Optional, если порт неизвестен
     * или отсутствует в снимке
     * @throws NullPointerException если portId равен
     *                              {@code null}
     */
    public @NonNull Optional<WorldPortPoint> getExposedPoint(
        @NonNull I portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        return Optional.ofNullable(this.exposedPorts.get(portId));
    }

    /**
     * Согласует снимок предоставляемых мировых
     * точек ресурсных портов.
     *
     * <p>Сравнивает предыдущий и текущий снимки
     * в порядке декларации портов.
     * Регистрирует изменения прежних и новых
     * мировых точек.</p>
     *
     * <p>После обработки всех портов добавляет
     * дополнительные позиции только в множество
     * изменений capabilities.</p>
     *
     * <p>Новый неизменяемый снимок сохраняется
     * только после успешного накопления всех изменений.
     * При исключении ранее добавленные изменения
     * не откатываются.</p>
     *
     * <p>Не публикует накопленные изменения
     * самостоятельно.</p>
     *
     * @param current                       полный актуальный
     *                                      снимок предоставления
     * @param additionalCapabilityPositions дополнительные
     *                                      позиции инвалидации
     *                                      capabilities
     * @param changes                       накопитель ресурсных
     *                                      изменений
     * @throws NullPointerException     если любой аргумент,
     *                                  идентификатор, мировая
     *                                  точка или дополнительная
     *                                  позиция равны {@code null}
     * @throws IllegalArgumentException если текущий снимок
     *                                  содержит неизвестный
     *                                  идентификатор порта
     */
    public void synchronize(
        @NonNull Map<I, WorldPortPoint> current,
        @NonNull Set<BlockPos> additionalCapabilityPositions,
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(current, "current cannot be null");
        Objects.requireNonNull(
            additionalCapabilityPositions,
            "additionalCapabilityPositions cannot be null"
        );
        Objects.requireNonNull(changes, "changes cannot be null");

        Map<I, WorldPortPoint> currentSnapshot = Map.copyOf(current);

        for (I portId : currentSnapshot.keySet()) {
            if (!this.knownPortIds.contains(portId)) {
                throw new IllegalArgumentException("Unknown port ID: " + portId.value());
            }
        }

        for (I portId : this.portIds) {
            WorldPortPoint previousPoint = this.exposedPorts.get(portId);
            WorldPortPoint currentPoint = currentSnapshot.get(portId);

            if (Objects.equals(previousPoint, currentPoint)) {
                continue;
            }

            if (previousPoint != null) {
                addPointChanges(previousPoint, changes);
            }

            if (currentPoint != null) {
                addPointChanges(currentPoint, changes);
            }
        }

        for (BlockPos position : additionalCapabilityPositions) {
            changes.addCapabilityChange(position);
        }

        this.exposedPorts = currentSnapshot;
    }

    /**
     * Регистрирует изменения для всех ранее
     * предоставляемых мировых точек и очищает снимок.
     *
     * <p>Использует последний согласованный снимок
     * независимо от текущей доступности портов.</p>
     *
     * <p>При ошибке обработки одной точки
     * продолжает обработку остальных точек.
     * Дополнительные исключения сохраняются
     * как suppressed.</p>
     *
     * <p>Снимок очищается до повторного выброса
     * первого исключения.</p>
     *
     * <p>Не отзывает физические привязки
     * и не публикует накопленные изменения.
     * Повторное закрытие пустого снимка
     * не добавляет изменений.</p>
     *
     * @param changes накопитель ресурсных изменений
     * @throws NullPointerException если changes равен
     *                              {@code null}
     */
    public void close(@NonNull MachineResourceChanges changes) {
        Objects.requireNonNull(changes, "changes cannot be null");

        Throwable failure = null;

        for (I portId : this.portIds) {
            WorldPortPoint point = this.exposedPorts.get(portId);

            try {
                if (point != null) {
                    addPointChanges(point, changes);
                }
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }
        }

        this.exposedPorts = Map.of();

        throwIfFailed(failure);
    }

    /**
     * Регистрирует инвалидацию capabilities
     * и уведомление соседних блоков
     * для указанной мировой точки.
     *
     * @param point   мировая точка порта
     * @param changes накопитель ресурсных изменений
     */
    private static void addPointChanges(
        @NonNull WorldPortPoint point,
        @NonNull MachineResourceChanges changes
    )
    {
        changes.addCapabilityChange(point.worldPos());
        changes.addNeighborChange(point.worldPos());
    }

    /**
     * Накапливает исключения, сохраняя исходное
     * первичное исключение.
     *
     * <p>При отсутствии первичного исключения возвращает
     * новое исключение. В противном случае присоединяет
     * новое исключение к первичному как подавленное.</p>
     *
     * <p>Не допускает присоединения исключения
     * к самому себе.</p>
     *
     * @param primary ранее накопленное первичное
     *                исключение или {@code null}
     * @param failure новое возникшее исключение
     * @return первичное исключение
     */
    private static @NonNull Throwable accumulateFailure(
        @Nullable Throwable primary,
        @NonNull Throwable failure
    )
    {
        if (primary == null) {
            return failure;
        }

        if (primary == failure) {
            return primary;
        }

        primary.addSuppressed(failure);
        return primary;
    }

    /**
     * Пробрасывает накопленное исключение после завершения
     * необходимых операций обработки или очистки.
     *
     * <p>Сохраняет исходный экземпляр непроверяемого
     * исключения, включая его причину, стек вызовов
     * и подавленные исключения.</p>
     *
     * <p>При отсутствии накопленного исключения
     * завершает выполнение без дополнительных действий.</p>
     *
     * @param failure накопленное исключение или {@code null}
     * @throws RuntimeException      накопленное исключение
     *                               соответствующего типа
     * @throws Error                 накопленная ошибка
     * @throws IllegalStateException если накоплено
     *                               неожиданное проверяемое
     *                               исключение
     */
    private static void throwIfFailed(
        @Nullable Throwable failure
    )
    {
        switch (failure) {
            case null -> {
            }
            case RuntimeException runtimeException -> throw runtimeException;
            case Error error -> throw error;
            default -> throw new IllegalStateException("Unexpected checked exception during machine runtime operation",
                failure
            );
        }
    }
}
