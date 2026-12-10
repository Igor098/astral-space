package ru.greatdragonx.astralspace.client.model.machine.port;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.MachineSide;
import ru.greatdragonx.astralspace.common.machine.visual.VisualPortType;
import ru.greatdragonx.astralspace.common.serialization.StrictCodecs;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Неизменяемое описание модели
 * ресурсного порта механизма.
 *
 * <p>Определяет идентификатор незапечённой
 * модели порта и множество логических сторон,
 * на которых может использоваться
 * его визуальное представление.</p>
 *
 * <p>Описание не определяет тип ресурса,
 * текущий режим порта, его физическую
 * доступность или разрешённые операции
 * передачи ресурсов.</p>
 *
 * <p>Не выполняет запекание модели
 * и размещение портов.</p>
 *
 * @param model идентификатор модели порта
 * @param sides поддерживаемые логические стороны
 * @see MachineSide
 * @see VisualPortType
 */
public record PortModelDefinition(
    @NonNull Identifier model, @NonNull Set<MachineSide> sides
)
{
    /**
     * Кодек списка логических сторон,
     * поддерживаемых моделью порта.
     *
     * <p>Отклоняет частично декодированные списки.</p>
     */
    private static final Codec<List<MachineSide>> SIDES_CODEC = StrictCodecs.rejectPartial(
        MachineSide.CODEC.listOf());

    /**
     * Кодек описания модели ресурсного порта.
     *
     * <p>Декодирует обязательный идентификатор
     * модели и список поддерживаемых
     * логических сторон.</p>
     *
     * <p>Проверяет допустимость конфигурации
     * согласно контракту {@link PortModelDefinition}.
     * Повторяющиеся стороны не допускаются.</p>
     *
     * <p>Некорректная конфигурация возвращается
     * в виде ошибки декодирования.
     * Частичные результаты не допускаются.</p>
     *
     * <p>При кодировании стороны упорядочиваются
     * согласно порядку объявления констант
     * {@link MachineSide}.</p>
     */
    public static final Codec<PortModelDefinition> CODEC = Codec.mapPair(
        Identifier.CODEC.fieldOf(
            "model"), SIDES_CODEC.fieldOf("sides")
    ).codec().comapFlatMap(
        PortModelDefinition::decode,
        PortModelDefinition::encode
    );

    /**
     * Создаёт описание модели ресурсного порта
     * и проверяет допустимость его конфигурации.
     *
     * <p>Создаёт неизменяемый снимок множества
     * поддерживаемых логических сторон.</p>
     *
     * <p>Множество должно содержать
     * хотя бы одну логическую сторону.</p>
     *
     * @param model идентификатор модели порта
     * @param sides поддерживаемые логические стороны
     * @throws NullPointerException     если любой аргумент
     *                                  равен {@code null}
     *                                  или множество
     *                                  содержит {@code null}
     * @throws IllegalArgumentException если множество
     *                                  сторон пусто
     */
    public PortModelDefinition {
        Objects.requireNonNull(model, "model cannot be null");
        sides = Set.copyOf(Objects.requireNonNull(sides, "sides cannot be null"));

        if (sides.isEmpty()) {
            throw new IllegalArgumentException("Port model sides cannot be empty");
        }
    }

    private static @NonNull Pair<Identifier, List<MachineSide>> encode(
        @NonNull PortModelDefinition definition
    )
    {
        List<MachineSide> sides = definition.sides().stream().sorted().toList();
        return Pair.of(definition.model(), sides);
    }

    private static @NonNull DataResult<PortModelDefinition> decode(
        @NonNull Pair<Identifier, List<MachineSide>> data
    )
    {
        Identifier model = data.getFirst();
        List<MachineSide> sides = data.getSecond();

        Set<MachineSide> uniqueSides = new HashSet<>(sides);
        if (uniqueSides.size() != sides.size()) {
            return DataResult.error(() -> "Port model sides must not contain duplicates");
        }

        try {
            return DataResult.success(new PortModelDefinition(model, uniqueSides));
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }
}
