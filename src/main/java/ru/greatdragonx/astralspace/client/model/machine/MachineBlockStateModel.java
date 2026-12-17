package ru.greatdragonx.astralspace.client.model.machine;

import com.mojang.math.Quadrant;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.DynamicBlockStateModel;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;
import ru.greatdragonx.astralspace.client.model.machine.port.PortModelComponent;
import ru.greatdragonx.astralspace.client.model.machine.port.PortModelDefinition;
import ru.greatdragonx.astralspace.client.model.machine.port.PortModelKey;
import ru.greatdragonx.astralspace.client.model.machine.variant.VariantModelComponent;
import ru.greatdragonx.astralspace.client.model.machine.variant.VariantSlotDefinition;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPort;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;
import ru.greatdragonx.astralspace.common.serialization.StrictCodecs;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Общая динамическая модель механизма.
 *
 * <p>Объединяет обязательную запечённую
 * модель корпуса, сменные визуальные области
 * и визуальные ресурсные порты.</p>
 *
 * <p>Получает визуальное состояние механизма
 * посредством {@link MachineModelDataReader}
 * и делегирует разрешение отображаемых частей
 * соответствующим компонентам модели.</p>
 *
 * <p>Формирует ключ геометрии на основании
 * фактически выбранных частей модели.</p>
 *
 * <p>Не зависит от конкретных типов механизмов,
 * не управляет их рабочим состоянием
 * и не выполняет повторное запекание геометрии
 * при изменении визуального состояния.</p>
 *
 * @see DynamicBlockStateModel
 * @see VariantModelComponent
 * @see PortModelComponent
 */
public final class MachineBlockStateModel implements DynamicBlockStateModel {
    /**
     * Обязательная запечённая часть модели,
     * представляющая корпус механизма.
     */
    private final BlockModelPart body;
    private final VariantModelComponent variantComponent;
    private final PortModelComponent portComponent;

    /**
     * Объединённый результат разрешения
     * динамических частей модели механизма.
     *
     * @param variants разрешённые сменные области
     * @param ports    разрешённые визуальные порты
     */
    private record ResolvedGeometry(
        VariantModelComponent.@NonNull ResolvedVariants variants,
        PortModelComponent.@NonNull ResolvedPorts ports
    ) {}

    /**
     * Ключ фактически отображаемой геометрии
     * динамической модели механизма.
     *
     * <p>Учитывает идентичность запечённой модели,
     * состояние блока и фактически выбранные
     * динамические части.</p>
     *
     * <p>Не зависит от визуальных данных,
     * не влияющих на результирующую геометрию.</p>
     *
     * @param model            экземпляр запечённой модели
     * @param state            состояние блока
     * @param selectedVariants выбранные варианты
     *                         визуальных областей
     * @param selectedPortKeys ключи выбранных
     *                         моделей портов
     */
    private record GeometryKey(
        @NonNull MachineBlockStateModel model,
        @NonNull BlockState state,
        @NonNull Map<VisualSlotId, VisualVariantId> selectedVariants,
        @NonNull Set<PortModelKey> selectedPortKeys
    ) {}

    /**
     * Незапечённое описание общей
     * динамической модели механизма.
     *
     * <p>Определяет обязательную модель корпуса,
     * общую ориентацию механизма, сменные
     * визуальные области и модели
     * ресурсных портов.</p>
     *
     * <p>Предоставляет кодек конфигурации,
     * регистрирует зависимости ресурсных моделей
     * и создаёт запечённую динамическую модель.</p>
     *
     * <p>Поддерживает отсутствие сменных
     * визуальных областей и ресурсных портов.</p>
     *
     * @param body         идентификатор модели корпуса
     * @param rotationY    общий поворот модели
     *                     вокруг вертикальной оси
     * @param variantSlots описания сменных
     *                     визуальных областей
     * @param ports        описания моделей ресурсных портов
     * @see MachineBlockStateModel
     * @see CustomUnbakedBlockStateModel
     */
    public record Unbaked(
        @NonNull Identifier body,
        @NonNull Quadrant rotationY,
        @NonNull Map<VisualSlotId, VariantSlotDefinition> variantSlots,
        @NonNull Map<VisualPortType, PortModelDefinition> ports
    ) implements CustomUnbakedBlockStateModel
    {
        /**
         * Кодек карты описаний сменных
         * визуальных областей механизма.
         *
         * <p>Отклоняет частично декодированные
         * карты определений.</p>
         */
        private static final Codec<Map<VisualSlotId, VariantSlotDefinition>> VARIANT_SLOTS_CODEC =
            StrictCodecs.rejectPartial(Codec.unboundedMap(
                VisualSlotId.CODEC,
                VariantSlotDefinition.CODEC
            ));

        /**
         * Кодек карты описаний моделей
         * визуальных ресурсных портов.
         *
         * <p>Отклоняет частично декодированные
         * карты определений.</p>
         */
        private static final Codec<Map<VisualPortType, PortModelDefinition>> PORTS_CODEC =
            StrictCodecs.rejectPartial(Codec.unboundedMap(
                VisualPortType.CODEC,
                PortModelDefinition.CODEC
            ));

        /**
         * Кодек незапечённого описания общей
         * динамической модели механизма.
         *
         * <p>Декодирует обязательную модель корпуса
         * и общий поворот механизма.</p>
         *
         * <p>Описания сменных визуальных областей
         * и моделей ресурсных портов необязательны.
         * При отсутствии соответствующих полей
         * используются пустые карты.</p>
         *
         * <p>Частичные результаты декодирования
         * незапечённого описания модели
         * не допускаются, в том числе при ошибках
         * декодирования необязательных полей.</p>
         */
        public static final MapCodec<Unbaked> CODEC = StrictCodecs.rejectPartialMapCodec(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                Identifier.CODEC.fieldOf("body").forGetter(Unbaked::body),
                Quadrant.CODEC.fieldOf("rotation_y").forGetter(Unbaked::rotationY),
                VARIANT_SLOTS_CODEC.optionalFieldOf("variant_slots", Map.of())
                    .forGetter(Unbaked::variantSlots),
                PORTS_CODEC.optionalFieldOf("ports", Map.of()).forGetter(Unbaked::ports)
            ).apply(instance, Unbaked::new)));

        /**
         * Идентификатор загрузчика общей
         * динамической модели механизма.
         */
        public static final Identifier ID = Identifier.fromNamespaceAndPath(
            AstralSpace.MOD_ID,
            "machine_dynamic"
        );


        /**
         * Создаёт незапечённое описание
         * динамической модели механизма.
         *
         * <p>Все компоненты являются обязательными.
         * Создаёт неизменяемые снимки карт
         * сменных областей и моделей портов.</p>
         *
         * <p>Пустые карты допустимы.</p>
         *
         * <p>Не проверяет существование
         * указанных ресурсных моделей.</p>
         *
         * @param body         идентификатор модели корпуса
         * @param rotationY    общий поворот модели
         * @param variantSlots описания сменных областей
         * @param ports        описания моделей ресурсных портов
         * @throws NullPointerException если любой аргумент
         *                              равен {@code null}
         *                              или карты содержат
         *                              {@code null}
         */
        public Unbaked {
            Objects.requireNonNull(body, "body cannot be null");
            Objects.requireNonNull(rotationY, "rotationY cannot be null");
            variantSlots = Map.copyOf(Objects.requireNonNull(
                variantSlots,
                "variantSlots cannot be null"
            ));
            ports = Map.copyOf(Objects.requireNonNull(ports, "ports cannot be null"));
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public @NonNull MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
            return CODEC;
        }

        /**
         * {@inheritDoc}
         *
         * <p>Регистрирует модель корпуса,
         * модели всех объявленных вариантов
         * сменных визуальных областей
         * и модели всех объявленных типов
         * визуальных ресурсных портов.</p>
         *
         * <p>Не выполняет непосредственное
         * запекание моделей.</p>
         */
        @Override
        public void resolveDependencies(
            ResolvableModel.@NonNull Resolver resolver
        )
        {
            resolver.markDependency(this.body);

            for (VariantSlotDefinition definition : this.variantSlots.values()) {
                for (Identifier modelId : definition.variants().values()) {
                    resolver.markDependency(modelId);
                }
            }

            for (PortModelDefinition definition : this.ports.values()) {
                resolver.markDependency(definition.model());
            }
        }

        /**
         * {@inheritDoc}
         *
         * <p>Формирует общее состояние модели
         * согласно заданной ориентации механизма.</p>
         *
         * <p>Выполняет запекание корпуса
         * и создаёт компоненты сменных
         * визуальных областей и ресурсных портов
         * с заранее подготовленной геометрией.</p>
         *
         * @throws NullPointerException если baker
         *                              равен {@code null}
         */
        @Override
        public @NonNull MachineBlockStateModel bake(
            @NonNull ModelBaker baker
        )
        {
            Objects.requireNonNull(baker, "baker cannot be null");

            ModelState modelState = BlockModelRotation.get(this.rotationY.rotationY);
            BlockModelPart body = SimpleModelWrapper.bake(baker, this.body, modelState);
            VariantModelComponent variants = VariantModelComponent.bake(
                baker,
                modelState,
                this.variantSlots
            );
            PortModelComponent ports = PortModelComponent.bake(baker, modelState, this.ports);

            return new MachineBlockStateModel(body, variants, ports);
        }
    }

    private MachineBlockStateModel(
        @NonNull BlockModelPart body,
        @NonNull VariantModelComponent variantComponent,
        @NonNull PortModelComponent portComponent
    )
    {
        this.body = Objects.requireNonNull(body, "body cannot be null");
        this.variantComponent = Objects.requireNonNull(
            variantComponent,
            "variantComponent cannot be null"
        );
        this.portComponent = Objects.requireNonNull(portComponent, "portComponent cannot be null");
    }

    /**
     * {@inheritDoc}
     *
     * <p>Добавляет в переданный список корпус
     * механизма, выбранные сменные части
     * и выбранные модели ресурсных портов
     * в указанном порядке.</p>
     *
     * <p>Не очищает переданный список
     * и не выполняет повторное запекание
     * геометрии.</p>
     */
    @Override
    public void collectParts(
        @NonNull BlockAndTintGetter level,
        @NonNull BlockPos pos,
        @NonNull BlockState state,
        @NonNull RandomSource random,
        @NonNull List<BlockModelPart> parts
    )
    {
        Objects.requireNonNull(parts, "parts cannot be null");
        ResolvedGeometry geometry = this.resolveGeometry(level, pos);

        parts.add(this.body);
        parts.addAll(geometry.variants().parts());
        parts.addAll(geometry.ports().parts());
    }

    /**
     * {@inheritDoc}
     *
     * <p>Использует спрайт частиц
     * запечённой модели корпуса механизма.</p>
     */
    @Override
    public @NonNull TextureAtlasSprite particleIcon() {
        return this.body.particleIcon();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Формирует ключ на основании
     * идентичности запечённой модели,
     * состояния блока и фактически выбранных
     * динамических частей.</p>
     *
     * <p>Использует тот же алгоритм разрешения
     * визуального состояния, что и
     * {@link #collectParts}.</p>
     */
    @Override
    public @NonNull Object createGeometryKey(
        @NonNull BlockAndTintGetter level,
        @NonNull BlockPos pos,
        @NonNull BlockState state,
        @NonNull RandomSource random
    )
    {
        Objects.requireNonNull(state, "state cannot be null");

        ResolvedGeometry geometry = this.resolveGeometry(level, pos);
        return new GeometryKey(
            this,
            state,
            geometry.variants().selectedVariants(),
            geometry.ports().selectedKeys()
        );
    }

    /**
     * Разрешает динамические части модели
     * согласно визуальному состоянию механизма
     * по указанной позиции.
     *
     * <p>Использует общий алгоритм разрешения
     * для построения геометрии
     * и формирования её ключа.</p>
     *
     * @param level представление игрового мира
     * @param pos   мировая позиция механизма
     * @return разрешённые динамические части модели
     */
    private @NonNull ResolvedGeometry resolveGeometry(
        @NonNull BlockAndTintGetter level,
        @NonNull BlockPos pos
    )
    {
        Map<VisualSlotId, VisualVariantId> visualVariants =
            MachineModelDataReader.readVisualVariants(level, pos);

        VariantModelComponent.ResolvedVariants variants = this.variantComponent.resolve(
            visualVariants);

        List<VisualPort> visualPorts = MachineModelDataReader.readVisualPorts(level, pos);

        PortModelComponent.ResolvedPorts resolvedPorts = this.portComponent.resolve(visualPorts);

        return new ResolvedGeometry(variants, resolvedPorts);
    }
}
