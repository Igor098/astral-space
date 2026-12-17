package ru.greatdragonx.astralspace.common.machine.visual;

import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.model.data.ModelProperty;

import java.util.List;
import java.util.Map;

/**
 * Общие свойства визуальных данных механизмов.
 *
 * <p>Определяет типизированные ключи, используемые
 * блок-сущностями и клиентскими моделями для передачи
 * и получения визуального состояния механизма
 * через {@link ModelData}.</p>
 *
 * <p>Все свойства являются независимыми
 * и необязательными.</p>
 *
 * <p>Визуальные данные не определяют ресурсные
 * права, конфигурацию и рабочее состояние механизма,
 * а представляют их клиентскую проекцию.</p>
 *
 * @see ModelData
 * @see ModelProperty
 */
public final class MachineModelProperties {
    /**
     * Неизменяемый снимок отображаемых
     * ресурсных портов механизма.
     *
     * <p>Описывает визуально представленные порты
     * независимо от их физической доступности
     * и разрешённых ресурсных операций.</p>
     */
    public static final ModelProperty<List<VisualPort>> VISUAL_PORTS = new ModelProperty<>();

    /**
     * Неизменяемый снимок выбранных вариантов
     * сменных визуальных областей механизма.
     *
     * <p>Ключ определяет визуальную область,
     * значение — выбранный для неё вариант.</p>
     */
    public static final ModelProperty<Map<VisualSlotId, VisualVariantId>> VISUAL_VARIANTS =
        new ModelProperty<>();

    private MachineModelProperties() {}
}
