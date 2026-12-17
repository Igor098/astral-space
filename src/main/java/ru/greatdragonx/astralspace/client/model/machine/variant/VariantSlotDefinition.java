package ru.greatdragonx.astralspace.client.model.machine.variant;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.visual.VisualSlotId;
import ru.greatdragonx.astralspace.common.machine.visual.VisualVariantId;
import ru.greatdragonx.astralspace.common.serialization.StrictCodecs;

import java.util.Map;
import java.util.Objects;

/**
 * Неизменяемое описание сменной визуальной
 * области динамической модели механизма.
 *
 * <p>Определяет набор допустимых визуальных
 * вариантов, соответствующие им идентификаторы
 * моделей и вариант по умолчанию.</p>
 *
 * <p>Вариант по умолчанию обязательно должен
 * присутствовать среди объявленных вариантов.</p>
 *
 * <p>Описывает незапечённую геометрию,
 * не выполняет запекание моделей и не определяет
 * текущее визуальное состояние механизма.</p>
 *
 * @param defaultVariant идентификатор варианта
 *                       по умолчанию
 * @param variants       соответствие визуальных вариантов
 *                       идентификаторам моделей
 * @see VisualSlotId
 * @see VisualVariantId
 */
public record VariantSlotDefinition(
    VisualVariantId defaultVariant, Map<VisualVariantId, Identifier> variants
)
{
    /**
     * Кодек карты визуальных вариантов
     * и соответствующих им идентификаторов моделей.
     *
     * <p>Отклоняет частично декодированные карты.</p>
     */
    private static final Codec<Map<VisualVariantId, Identifier>> VARIANTS_CODEC =
        StrictCodecs.rejectPartial(Codec.unboundedMap(VisualVariantId.CODEC, Identifier.CODEC));

    /**
     * Кодек описания сменной визуальной области.
     *
     * <p>Декодирует обязательный вариант по умолчанию
     * и карту объявленных визуальных вариантов.</p>
     *
     * <p>Проверяет согласованность конфигурации
     * согласно контракту {@link VariantSlotDefinition}.
     * Некорректная конфигурация возвращается
     * в виде ошибки декодирования.</p>
     *
     * <p>Частично декодированные карты визуальных
     * вариантов не допускаются.</p>
     */
    public static final Codec<VariantSlotDefinition> CODEC =
        Codec.mapPair(VisualVariantId.CODEC.fieldOf("default"), VARIANTS_CODEC.fieldOf("variants"))
            .codec()
            .comapFlatMap(VariantSlotDefinition::decode, VariantSlotDefinition::encode);

    /**
     * Создаёт описание сменной визуальной области
     * и проверяет согласованность её конфигурации.
     *
     * <p>Создаёт неизменяемый снимок переданной
     * карты визуальных вариантов.</p>
     *
     * <p>Карта должна содержать хотя бы один вариант
     * и обязательно включать вариант по умолчанию.</p>
     *
     * @param defaultVariant идентификатор варианта
     *                       по умолчанию
     * @param variants       соответствие визуальных вариантов
     *                       идентификаторам моделей
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null}
     *                                  или карта содержит
     *                                  {@code null}
     * @throws IllegalArgumentException если карта пуста
     *                                  или не содержит
     *                                  вариант по умолчанию
     */
    public VariantSlotDefinition {
        Objects.requireNonNull(defaultVariant, "defaultVariant cannot be null");
        variants = Map.copyOf(Objects.requireNonNull(variants, "variants cannot be null"));

        if (variants.isEmpty()) {
            throw new IllegalArgumentException("Visual variants cannot be empty");
        }

        if (!variants.containsKey(defaultVariant)) {
            throw new IllegalArgumentException("Default visual variant is not defined: " +
                defaultVariant.value());
        }
    }

    private static @NonNull Pair<VisualVariantId, Map<VisualVariantId, Identifier>> encode(
        @NonNull VariantSlotDefinition definition
    )
    {
        return Pair.of(definition.defaultVariant(), definition.variants());
    }

    private static @NonNull DataResult<VariantSlotDefinition> decode(
        @NonNull Pair<VisualVariantId, Map<VisualVariantId, Identifier>> data
    )
    {
        try {
            return DataResult.success(new VariantSlotDefinition(data.getFirst(), data.getSecond()));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}
