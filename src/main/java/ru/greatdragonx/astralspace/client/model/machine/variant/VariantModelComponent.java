package ru.greatdragonx.astralspace.client.model.machine.variant;

import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;

import java.util.*;

/**
 * Компонент динамической модели механизма,
 * отвечающий за сменные визуальные области.
 *
 * <p>Хранит заранее запечённую геометрию
 * всех объявленных визуальных вариантов
 * и обеспечивает выбор отображаемых частей
 * согласно визуальному состоянию механизма.</p>
 *
 * <p>Не зависит от конкретных типов механизмов
 * и не выполняет повторное запекание геометрии
 * при изменении визуального состояния.</p>
 *
 * <p>Поддерживает отсутствие сменных
 * визуальных областей.</p>
 *
 * @see VariantSlotDefinition
 * @see VisualSlotId
 * @see VisualVariantId
 */
public final class VariantModelComponent {
    /**
     * Неизменяемый список запечённых визуальных областей,
     * упорядоченных по строковым значениям
     * их идентификаторов.
     */
    private final List<BakedSlot> slots;

    /**
     * Результат разрешения сменных визуальных
     * областей динамической модели механизма.
     *
     * <p>Содержит выбранные запечённые части
     * модели и соответствие визуальных областей
     * фактически выбранным вариантам.</p>
     *
     * <p>Каждой разрешённой области соответствует
     * ровно одна запечённая часть модели.</p>
     *
     * <p>Идентификаторы выбранных вариантов
     * могут использоваться при формировании
     * ключа геометрии динамической модели.</p>
     *
     * @param parts            выбранные запечённые части модели
     * @param selectedVariants фактически выбранные
     *                         варианты визуальных областей
     */
    public record ResolvedVariants(
        List<BlockModelPart> parts, Map<VisualSlotId, VisualVariantId> selectedVariants
    )
    {
        /**
         * Создаёт неизменяемый результат разрешения
         * сменных визуальных областей.
         *
         * <p>Создаёт неизменяемые снимки переданных
         * коллекций и проверяет соответствие
         * количества выбранных частей количеству
         * разрешённых визуальных областей.</p>
         *
         * @param parts            выбранные запечённые части модели
         * @param selectedVariants фактически выбранные
         *                         визуальные варианты
         * @throws NullPointerException     если любой аргумент
         *                                  равен {@code null}
         *                                  или коллекции
         *                                  содержат {@code null}
         * @throws IllegalArgumentException если количество
         *                                  частей не совпадает
         *                                  с количеством
         *                                  выбранных вариантов
         */
        public ResolvedVariants {
            parts = List.copyOf(Objects.requireNonNull(parts, "parts cannot be null"));
            selectedVariants = Map.copyOf(Objects.requireNonNull(
                selectedVariants,
                "selectedVariants cannot be null"
            ));

            if (parts.size() != selectedVariants.size()) {
                throw new IllegalArgumentException(
                    "Resolved parts count must match selected variants count");
            }
        }
    }

    /**
     * Запечённое представление сменной
     * визуальной области модели.
     *
     * @param slotId         идентификатор визуальной области
     * @param defaultVariant вариант по умолчанию
     * @param variants       соответствие идентификаторов
     *                       вариантов запечённым частям модели
     */
    private record BakedSlot(
        VisualSlotId slotId,
        VisualVariantId defaultVariant,
        Map<VisualVariantId, BlockModelPart> variants
    ) {}

    private VariantModelComponent(@NonNull List<BakedSlot> slots) {
        this.slots = List.copyOf(Objects.requireNonNull(slots, "slots cannot be null"));
    }

    /**
     * Разрешает сменные визуальные области
     * согласно переданному визуальному состоянию
     * механизма.
     *
     * <p>Для каждой объявленной визуальной области
     * выбирается ровно один запечённый вариант.</p>
     *
     * <p>Если запрошенный вариант отсутствует
     * или не объявлен для соответствующей области,
     * используется вариант по умолчанию.</p>
     *
     * <p>Необъявленные визуальные области
     * игнорируются.</p>
     *
     * <p>Запечённые части возвращаются в порядке
     * строковых значений идентификаторов областей.
     * Результат содержит фактически выбранные,
     * а не запрошенные варианты.</p>
     *
     * <p>Не выполняет повторное запекание моделей
     * и не изменяет визуальное состояние механизма.</p>
     *
     * @param visualVariants запрошенные варианты
     *                       визуальных областей
     * @return неизменяемый результат разрешения
     * визуальных областей
     * @throws NullPointerException если visualVariants
     *                              равен {@code null}
     */
    public @NonNull ResolvedVariants resolve(
        @NonNull Map<VisualSlotId, VisualVariantId> visualVariants
    )
    {
        Objects.requireNonNull(visualVariants, "visualVariants cannot be null");

        List<BlockModelPart> parts = new ArrayList<>();
        Map<VisualSlotId, VisualVariantId> selectedVariants = new HashMap<>();

        for (BakedSlot slot : this.slots) {
            VisualVariantId selectedVariant = visualVariants.get(slot.slotId());
            if (selectedVariant == null || !slot.variants().containsKey(selectedVariant)) {
                selectedVariant = slot.defaultVariant();
            }

            BlockModelPart part = slot.variants().get(selectedVariant);
            parts.add(part);
            selectedVariants.put(slot.slotId(), selectedVariant);
        }

        return new ResolvedVariants(parts, selectedVariants);
    }

    /**
     * Создаёт компонент сменных визуальных областей
     * посредством запекания всех объявленных вариантов.
     *
     * <p>Для всех частей используется переданное
     * состояние модели, определяющее их общую
     * геометрическую трансформацию.</p>
     *
     * <p>Визуальные области упорядочиваются
     * по строковым значениям их идентификаторов.
     * Подготовленные коллекции являются неизменяемыми.</p>
     *
     * <p>Пустая конфигурация создаёт компонент
     * без сменных визуальных областей.</p>
     *
     * @param baker       инфраструктура запекания моделей
     * @param modelState  состояние модели
     * @param definitions описания визуальных областей
     * @return компонент с запечённой геометрией
     * @throws NullPointerException если любой аргумент
     *                              равен {@code null}
     *                              или карта содержит
     *                              {@code null}
     */
    public static @NonNull VariantModelComponent bake(
        @NonNull ModelBaker baker,
        @NonNull ModelState modelState,
        @NonNull Map<VisualSlotId, VariantSlotDefinition> definitions
    )
    {
        Objects.requireNonNull(baker, "baker cannot be null");
        Objects.requireNonNull(modelState, "modelState cannot be null");

        Map<VisualSlotId, VariantSlotDefinition> snapshot = Map.copyOf(Objects.requireNonNull(definitions,
            "definitions cannot be null"
        ));

        List<Map.Entry<VisualSlotId, VariantSlotDefinition>> entries =
            new ArrayList<>(snapshot.entrySet());
        entries.sort(Map.Entry.comparingByKey(Comparator.comparing(VisualSlotId::value)));

        List<BakedSlot> bakedSlots = new ArrayList<>();

        for (Map.Entry<VisualSlotId, VariantSlotDefinition> entry : entries) {
            VisualSlotId slotId = entry.getKey();
            VariantSlotDefinition definition = entry.getValue();

            Map<VisualVariantId, BlockModelPart> bakedVariants = new HashMap<>();

            for (Map.Entry<VisualVariantId, Identifier> variantEntry : definition.variants()
                .entrySet()) {
                VisualVariantId variantId = variantEntry.getKey();
                Identifier modelId = variantEntry.getValue();

                BlockModelPart part = SimpleModelWrapper.bake(baker, modelId, modelState);
                bakedVariants.put(variantId, part);
            }

            bakedSlots.add(new BakedSlot(
                slotId,
                definition.defaultVariant(),
                Map.copyOf(bakedVariants)
            ));
        }

        return new VariantModelComponent(bakedSlots);
    }
}
