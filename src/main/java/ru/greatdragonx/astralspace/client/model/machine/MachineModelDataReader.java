package ru.greatdragonx.astralspace.client.model.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.neoforged.neoforge.model.data.ModelData;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.visual.MachineModelProperties;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Общий механизм чтения визуальных данных
 * из представления игрового мира.
 *
 * <p>Предоставляет доступ к снимкам ресурсных
 * портов и выбранных вариантов сменных
 * визуальных областей механизмов.</p>
 *
 * <p>При отсутствии соответствующих свойств
 * возвращает пустые неизменяемые коллекции.</p>
 *
 * <p>Не зависит от конкретных типов механизмов,
 * не интерпретирует визуальные данные
 * и не определяет отображаемую геометрию.</p>
 *
 * @see MachineModelProperties
 * @see ModelData
 */
public final class MachineModelDataReader {
    private MachineModelDataReader() {}

    /**
     * Читает снимок отображаемых ресурсных
     * портов механизма по указанной позиции.
     *
     * <p>При отсутствии соответствующего свойства
     * возвращает пустой неизменяемый список.</p>
     *
     * @param level представление игрового мира
     * @param pos   мировая позиция механизма
     * @return неизменяемый список визуальных портов
     * @throws NullPointerException если любой
     *                              аргумент равен {@code null}
     */
    public static @NonNull @Unmodifiable List<VisualPort> readVisualPorts(
        @NonNull BlockAndTintGetter level,
        @NonNull BlockPos pos
    )
    {
        Objects.requireNonNull(level, "level cannot be null");
        Objects.requireNonNull(pos, "pos cannot be null");

        ModelData data = level.getModelData(pos);
        List<VisualPort> ports = data.get(MachineModelProperties.VISUAL_PORTS);

        if (ports == null) {
            return Collections.emptyList();
        }

        return ports;
    }

    /**
     * Читает снимок выбранных вариантов сменных
     * визуальных областей механизма.
     *
     * <p>При отсутствии соответствующего свойства
     * возвращает пустую неизменяемую карту.</p>
     *
     * <p>Не определяет значения по умолчанию
     * для отдельных визуальных областей.</p>
     *
     * @param level представление игрового мира
     * @param pos   мировая позиция механизма
     * @return неизменяемая карта выбранных вариантов
     * @throws NullPointerException если любой
     *                              аргумент равен {@code null}
     */
    public static @NonNull @Unmodifiable Map<VisualSlotId, VisualVariantId> readVisualVariants(
        @NonNull BlockAndTintGetter level,
        @NonNull BlockPos pos
    )
    {
        Objects.requireNonNull(level, "level cannot be null");
        Objects.requireNonNull(pos, "pos cannot be null");

        ModelData data = level.getModelData(pos);
        Map<VisualSlotId, VisualVariantId> variants =
            data.get(MachineModelProperties.VISUAL_VARIANTS);

        if (variants == null) {
            return Collections.emptyMap();
        }

        return variants;
    }
}
