package ru.greatdragonx.astralspace.common.item.port;

import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.item.storage.ItemSlotId;

import java.util.List;
import java.util.Objects;

/**
 * Описывает маршруты логического предметного порта
 * к внутренним слотам механизма.
 *
 * <p>Для каждого активного режима порта определяется
 * отдельный упорядоченный список идентификаторов слотов:</p>
 *
 * <ul>
 *     <li>INPUT — слоты для вставки предметов;</li>
 *     <li>OUTPUT — слоты для обычного извлечения предметов;</li>
 *     <li>SERVICE — входные слоты для сервисного извлечения.</li>
 * </ul>
 *
 * <p>Режим DISABLED не имеет собственного списка слотов.</p>
 *
 * <p>Списки являются неизменяемыми, сохраняют исходный
 * порядок идентификаторов и могут быть пустыми.</p>
 *
 * <p>Маршрут не проверяет существование слотов,
 * их роли, уникальность идентификаторов
 * и соответствие разрешённым режимам порта.
 * Эти проверки выполняет {@link ItemPortRoutingValidator}.</p>
 *
 * <p>Маршрут не хранит содержимое слотов, не определяет
 * текущий режим или доступность порта и не выполняет
 * операции передачи предметов.</p>
 *
 * @param inputSlots   идентификаторы слотов для вставки
 * @param outputSlots  идентификаторы слотов для обычного извлечения
 * @param serviceSlots идентификаторы слотов для сервисного извлечения
 */
public record ItemPortRoute(
    @NonNull List<ItemSlotId> inputSlots,
    @NonNull List<ItemSlotId> outputSlots,
    @NonNull List<ItemSlotId> serviceSlots
)
{
    /**
     * Создаёт неизменяемое описание маршрутов
     * предметного порта.
     *
     * <p>Каждый переданный список защитно копируется
     * с сохранением порядка идентификаторов.</p>
     *
     * <p>Пустые списки и повторяющиеся идентификаторы
     * допускаются. Семантическая проверка маршрутов
     * на данном этапе не выполняется.</p>
     *
     * @throws NullPointerException если любой список
     *                              или его элемент равен {@code null}
     */
    public ItemPortRoute {
        inputSlots = List.copyOf(Objects.requireNonNull(inputSlots, "inputSlots cannot be null"));

        outputSlots = List.copyOf(Objects.requireNonNull(
            outputSlots,
            "outputSlots cannot be null"
        ));

        serviceSlots = List.copyOf(Objects.requireNonNull(
            serviceSlots,
            "serviceSlots cannot be null"
        ));
    }
}
