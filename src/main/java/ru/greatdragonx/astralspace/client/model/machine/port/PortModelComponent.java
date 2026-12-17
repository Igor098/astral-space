package ru.greatdragonx.astralspace.client.model.machine.port;

import com.mojang.math.Transformation;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.neoforged.neoforge.client.model.ComposedModelState;
import org.joml.Matrix4f;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayout;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortLayoutPreset;
import ru.greatdragonx.astralspace.common.machine.visual.layout.PortPlacement;

import java.util.*;

/**
 * Компонент динамической модели механизма,
 * отвечающий за визуальные ресурсные порты.
 *
 * <p>Хранит заранее запечённую геометрию
 * поддерживаемых типов портов для объявленных
 * логических сторон и шаблонов размещения.</p>
 *
 * <p>Использует {@link PortLayout} для расчёта
 * размещения визуальных портов и определения
 * отображаемых частей модели.</p>
 *
 * <p>Не зависит от конкретных типов механизмов,
 * не управляет передачей ресурсов
 * и не выполняет повторное запекание геометрии
 * при изменении визуального состояния.</p>
 *
 * <p>Поддерживает отсутствие визуальных портов.</p>
 *
 * @see PortModelDefinition
 * @see PortModelKey
 * @see PortLayout
 */
public final class PortModelComponent {
    private static final PortLayout PORT_LAYOUT = new PortLayout();
    /**
     * Неизменяемое соответствие ключей размещения
     * визуальных портов заранее запечённым
     * частям модели.
     */
    private final Map<PortModelKey, BlockModelPart> portModels;
    /**
     * Неизменяемое соответствие поддерживаемых
     * типов визуальных портов логическим сторонам,
     * для которых подготовлена геометрия.
     */
    private final Map<VisualPortType, Set<MachineSide>> supportedSides;

    /**
     * Результат разрешения визуальных ресурсных
     * портов динамической модели механизма.
     *
     * <p>Содержит выбранные запечённые части
     * модели и соответствующие им ключи
     * геометрического размещения.</p>
     *
     * <p>Каждой выбранной части соответствует
     * один уникальный ключ запечённой модели.</p>
     *
     * <p>Ключи могут использоваться при формировании
     * ключа геометрии динамической модели.</p>
     *
     * @param parts        выбранные запечённые части модели
     * @param selectedKeys ключи выбранных частей модели
     */
    public record ResolvedPorts(
        @NonNull List<BlockModelPart> parts, @NonNull Set<PortModelKey> selectedKeys
    )
    {
        /**
         * Создаёт неизменяемый результат разрешения
         * визуальных ресурсных портов.
         *
         * <p>Создаёт неизменяемые снимки переданных
         * коллекций и проверяет соответствие
         * количества выбранных частей количеству
         * их ключей.</p>
         *
         * @param parts        выбранные запечённые части модели
         * @param selectedKeys ключи выбранных частей модели
         * @throws NullPointerException     если любой аргумент
         *                                  равен {@code null}
         *                                  или коллекции
         *                                  содержат {@code null}
         * @throws IllegalArgumentException если количество
         *                                  частей не совпадает
         *                                  с количеством ключей
         */
        public ResolvedPorts {
            parts = List.copyOf(Objects.requireNonNull(parts, "parts cannot be null"));
            selectedKeys = Set.copyOf(Objects.requireNonNull(
                selectedKeys,
                "selectedKeys cannot be null"
            ));

            if (parts.size() != selectedKeys.size()) {
                throw new IllegalArgumentException(
                    "Resolved parts count must match selected port keys count");
            }
        }
    }

    private PortModelComponent(
        @NonNull Map<PortModelKey, BlockModelPart> portModels,
        @NonNull Map<VisualPortType, Set<MachineSide>> supportedSides
    )
    {
        this.portModels = Map.copyOf(Objects.requireNonNull(
            portModels,
            "portModels cannot be null"
        ));
        this.supportedSides = Map.copyOf(Objects.requireNonNull(
            supportedSides,
            "supportedSides cannot be null"
        ));
    }

    /**
     * Разрешает визуальные ресурсные порты
     * согласно переданному визуальному состоянию
     * механизма.
     *
     * <p>Порты неподдерживаемых типов и порты,
     * расположенные на неподдерживаемых для
     * соответствующего типа сторонах,
     * игнорируются до расчёта размещения.</p>
     *
     * <p>Поддерживаемые порты группируются
     * по логическим сторонам, после чего
     * их размещение определяется посредством
     * {@link PortLayout}.</p>
     *
     * <p>Запечённые части возвращаются в порядке
     * объявления констант {@link MachineSide}
     * и рассчитанного размещения портов
     * на каждой стороне.</p>
     *
     * <p>Результат содержит только фактически
     * выбранные части и соответствующие им ключи.
     * Повторное запекание моделей не выполняется.</p>
     *
     * @param visualPorts визуальные порты механизма
     * @return неизменяемый результат разрешения портов
     * @throws NullPointerException          если visualPorts
     *                                       равен {@code null}
     *                                       или содержит
     *                                       {@code null}
     * @throws IllegalArgumentException      если поддерживаемые
     *                                       порты одной стороны
     *                                       имеют повторяющиеся
     *                                       идентификаторы
     * @throws UnsupportedOperationException если сторона
     *                                       содержит более
     *                                       двух поддерживаемых
     *                                       портов
     * @throws IllegalStateException         если отсутствует
     *                                       ожидаемая запечённая
     *                                       часть модели порта
     */
    public @NonNull ResolvedPorts resolve(
        @NonNull List<VisualPort> visualPorts
    )
    {
        Objects.requireNonNull(visualPorts, "visualPorts cannot be null");

        Map<MachineSide, List<VisualPort>> portsBySide = new EnumMap<>(MachineSide.class);
        for (VisualPort port : visualPorts) {
            Objects.requireNonNull(port, "Visual port cannot be null");

            if (!this.isSupported(port)) {
                continue;
            }

            portsBySide.computeIfAbsent(port.side(), side -> new ArrayList<>()).add(port);
        }

        List<BlockModelPart> parts = new ArrayList<>();
        Set<PortModelKey> selectedKeys = new HashSet<>();

        for (MachineSide side : MachineSide.values()) {
            List<VisualPort> sidePorts = portsBySide.getOrDefault(side, List.of());
            List<PortPlacement> placements = PORT_LAYOUT.arrange(sidePorts);

            for (PortPlacement placement : placements) {
                PortModelKey key = PortModelKey.fromPlacement(placement);
                BlockModelPart part = this.portModels.get(key);

                if (part == null) {
                    throw new IllegalStateException("Missing baked port model for key: " + key);
                }

                parts.add(part);
                selectedKeys.add(key);
            }
        }

        return new ResolvedPorts(parts, selectedKeys);
    }

    /**
     * Создаёт компонент визуальных ресурсных портов
     * посредством предварительного запекания
     * всех поддерживаемых частей модели.
     *
     * <p>Геометрия подготавливается для каждой
     * комбинации объявленного типа порта,
     * поддерживаемой логической стороны
     * и шаблона размещения, предоставляемого
     * {@link PortLayout}.</p>
     *
     * <p>При запекании учитывается переданное
     * состояние модели механизма и локальное
     * преобразование размещаемого порта.</p>
     *
     * <p>Пустая конфигурация создаёт компонент
     * без визуальных ресурсных портов.</p>
     *
     * @param baker       инфраструктура запекания моделей
     * @param modelState  состояние модели механизма
     * @param definitions описания моделей портов
     * @return компонент с запечённой геометрией
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     *                              или карта содержит
     *                              {@code null}
     */
    public static @NonNull PortModelComponent bake(
        @NonNull ModelBaker baker,
        @NonNull ModelState modelState,
        @NonNull Map<VisualPortType, PortModelDefinition> definitions
    )
    {
        Objects.requireNonNull(baker, "baker cannot be null");
        Objects.requireNonNull(modelState, "modelState cannot be null");
        Objects.requireNonNull(definitions, "definitions cannot be null");

        Map<VisualPortType, PortModelDefinition> snapshot = Map.copyOf(definitions);
        Map<PortModelKey, BlockModelPart> portModels = new HashMap<>();
        Map<VisualPortType, Set<MachineSide>> supportedSides = new EnumMap<>(VisualPortType.class);
        List<PortLayoutPreset> presets = PORT_LAYOUT.supportedPresets();

        for (VisualPortType type : VisualPortType.values()) {
            PortModelDefinition definition = snapshot.get(type);
            if (definition == null) {
                continue;
            }

            supportedSides.put(type, definition.sides());

            for (MachineSide side : MachineSide.values()) {
                if (!definition.sides().contains(side)) {
                    continue;
                }

                for (PortLayoutPreset preset : presets) {
                    PortModelKey key = new PortModelKey(type, side, preset);
                    ModelState portModelState = createPortModelState(modelState, key);
                    BlockModelPart part = SimpleModelWrapper.bake(
                        baker,
                        definition.model(),
                        portModelState
                    );

                    portModels.put(key, part);
                }
            }
        }

        return new PortModelComponent(portModels, supportedSides);
    }

    private boolean isSupported(@NonNull VisualPort port) {
        Set<MachineSide> sides = this.supportedSides.get(port.type());

        return sides != null && sides.contains(port.side());
    }

    /**
     * Формирует состояние модели визуального порта,
     * объединяя общую ориентацию механизма
     * с локальным поворотом, смещением
     * и масштабированием порта.
     *
     * @param modelState состояние модели механизма
     * @param key        ключ размещения визуального порта
     * @return состояние модели размещаемого порта
     */
    private static @NonNull ModelState createPortModelState(
        @NonNull ModelState modelState,
        @NonNull PortModelKey key
    )
    {
        Matrix4f matrix = new Matrix4f();
        switch (key.side()) {
            case BACK -> {
            }
            case FRONT -> matrix.rotateY((float) Math.toRadians(180.0));
            case LEFT -> matrix.rotateY((float) Math.toRadians(90));
            case RIGHT -> matrix.rotateY((float) Math.toRadians(-90));
            case TOP -> matrix.rotateX((float) Math.toRadians(-90));
            case BOTTOM -> matrix.rotateX((float) Math.toRadians(90));
        }

        PortLayoutPreset preset = key.preset();
        matrix.translate(preset.offsetU(), preset.offsetV(), 1.0f);
        matrix.scale(preset.scale(), preset.scale(), 1.0f);

        Transformation transformation = new Transformation(matrix);
        return new ComposedModelState(modelState, transformation);
    }
}
