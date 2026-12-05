package ru.greatdragonx.astralspace.common.item.storage;

import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.NonNull;

import java.util.Objects;
import java.util.function.Predicate;

/**
 * Описывает неизменяемую конфигурацию одного
 * предметного слота механизма.
 *
 * <p>Определение содержит стабильный идентификатор,
 * производственную роль, настроенную вместимость
 * и правило допустимости предметов.</p>
 *
 * <p>Конфигурация отделена от текущего содержимого.
 * Количество и тип хранимых предметов находятся
 * в соответствующем {@link MachineItemStorage}.</p>
 *
 * <p>Вместимость должна быть строго положительной.
 * Эффективная вместимость слота дополнительно
 * ограничивается максимальным размером стака
 * конкретного ресурса и абсолютным ограничением
 * размера стака Minecraft.</p>
 *
 * <p>Правило {@code acceptedItem} определяет,
 * может ли слот хранить указанный предметный ресурс,
 * но не проверяет наличие свободного места.</p>
 *
 * <p>Производственная роль слота не является
 * ограничением внешнего порта. Маршрутизация
 * и разрешения внешних операций определяются
 * отдельно.</p>
 *
 * <p>Переданный предикат сохраняется по ссылке.
 * Определение не создаёт его защитную копию
 * и не гарантирует неизменность внешнего состояния,
 * от которого может зависеть результат проверки.</p>
 *
 * @param id           уникальный идентификатор слота
 * @param role         производственная роль слота
 * @param capacity     настроенная вместимость слота
 * @param acceptedItem правило допустимости предметов
 */
public record ItemSlotDefinition(
    @NonNull ItemSlotId id,
    @NonNull ItemSlotRole role,
    int capacity,
    @NonNull Predicate<ItemResource> acceptedItem
)
{
    /**
     * Создаёт определение предметного слота.
     *
     * <p>Проверяет обязательные параметры
     * и положительность настроенной вместимости.</p>
     *
     * <p>Предикат допустимости предметов сохраняется,
     * но не вызывается при создании определения.</p>
     *
     * <p>Конструктор не создаёт физическое хранилище
     * и не выделяет место для содержимого слота.</p>
     *
     * @throws NullPointerException     если {@code id},
     *                                  {@code role} или
     *                                  {@code acceptedItem}
     *                                  равен {@code null}
     * @throws IllegalArgumentException если
     *                                  {@code capacity}
     *                                  меньше либо равна нулю
     */
    public ItemSlotDefinition {
        Objects.requireNonNull(id, "id cannot be null");
        Objects.requireNonNull(role, "role cannot be null");
        Objects.requireNonNull(acceptedItem, "acceptedItem cannot be null");
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
    }
}
