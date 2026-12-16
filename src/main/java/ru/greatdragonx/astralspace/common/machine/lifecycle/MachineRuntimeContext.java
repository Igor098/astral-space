package ru.greatdragonx.astralspace.common.machine.lifecycle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Общий контекст взаимодействия ресурсных участников
 * с владельцем механизма.
 *
 * <p>Создаётся один раз для экземпляра механизма
 * и используется всеми его ресурсными участниками
 * на протяжении жизненного цикла владельца.</p>
 *
 * <p>Предоставляет операции получения актуального
 * состояния владельца, его пространственного положения,
 * маркировки изменений сохраняемого состояния
 * и централизованной публикации изменений ресурсной инфраструктуры.</p>
 *
 * <p>Операции контекста не являются снимками состояния.
 * Поставщики значений отражают актуальное состояние
 * владельца на момент вызова.</p>
 *
 * <p>Контекст не управляет жизненным циклом участников
 * и не предоставляет прямого доступа к экземпляру
 * владельца или его внутреннему состоянию.</p>
 *
 * @param serverContext            проверка наличия серверного
 *                                 контекста у неудалённого владельца
 * @param runtimeOpen              проверка общего допуска
 *                                 к внешним ресурсным операциям
 * @param ownerPresent             проверка присутствия именно данного
 *                                 экземпляра владельца в загруженной
 *                                 части серверного мира
 * @param origin                   поставщик текущей мировой позиции владельца
 * @param facing                   поставщик текущей горизонтальной
 *                                 ориентации владельца
 * @param markDirty                операция маркировки изменённого
 *                                 сохраняемого состояния владельца
 * @param resourceChangesPublisher операция централизованной
 *                                 публикации изменений
 *                                 ресурсной инфраструктуры
 *                                 при обычных ресурсных событиях
 */
public record MachineRuntimeContext(
    @NonNull BooleanSupplier serverContext,
    @NonNull BooleanSupplier runtimeOpen,
    @NonNull BooleanSupplier ownerPresent,
    @NonNull Supplier<BlockPos> origin,
    @NonNull Supplier<Direction> facing,
    @NonNull Runnable markDirty,
    @NonNull Consumer<MachineResourceChanges> resourceChangesPublisher
)
{
    /**
     * Создаёт общий контекст ресурсных участников механизма.
     *
     * <p>Проверяет наличие всех обязательных операций,
     * не вызывая их и не обращаясь к миру.</p>
     *
     * @throws NullPointerException если хотя бы одна
     *                              из обязательных операций
     *                              равна {@code null}
     */
    public MachineRuntimeContext {
        Objects.requireNonNull(serverContext, "serverContext cannot be null");
        Objects.requireNonNull(runtimeOpen, "runtimeOpen cannot be null");
        Objects.requireNonNull(ownerPresent, "ownerPresent cannot be null");
        Objects.requireNonNull(origin, "origin cannot be null");
        Objects.requireNonNull(facing, "facing cannot be null");
        Objects.requireNonNull(markDirty, "markDirty cannot be null");
        Objects.requireNonNull(resourceChangesPublisher, "resourceChangesPublisher cannot be null");
    }
}
