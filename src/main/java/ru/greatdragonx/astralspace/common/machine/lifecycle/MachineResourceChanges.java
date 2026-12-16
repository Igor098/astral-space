package ru.greatdragonx.astralspace.common.machine.lifecycle;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

/**
 * Накопитель изменений ресурсной инфраструктуры
 * механизма.
 *
 * <p>Собирает мировые позиции, требующие инвалидации
 * capabilities и уведомления соседних блоков,
 * в рамках одной операции согласования.</p>
 *
 * <p>Изменения каждого типа накапливаются независимо,
 * без дублирования позиций и с сохранением порядка
 * их добавления.</p>
 *
 * <p>Переданные мировые позиции сохраняются
 * в неизменяемом представлении. Получаемые снимки
 * не зависят от последующих изменений накопителя.</p>
 *
 * <p>Не выполняет публикацию изменений, не обращается
 * к игровому миру и не управляет жизненным циклом
 * ресурсной инфраструктуры.</p>
 *
 * <p>Предназначен для временного использования
 * в рамках одной операции согласования.
 * Не является потокобезопасным.</p>
 */
public final class MachineResourceChanges {
    /**
     * Мировые позиции, требующие инвалидации
     * capabilities.
     */
    private final Set<BlockPos> capabilityChanges = new ObjectLinkedOpenHashSet<>(4);

    /**
     * Мировые позиции, от которых необходимо
     * уведомить соседние блоки.
     */
    private final Set<BlockPos> neighborChanges = new ObjectLinkedOpenHashSet<>(4);

    /**
     * Регистрирует мировую позицию, требующую
     * инвалидации capabilities.
     *
     * <p>Повторное добавление той же позиции
     * не изменяет накопленное множество
     * и порядок его обхода.</p>
     *
     * @param pos мировая позиция ресурсного подключения
     * @throws NullPointerException если pos равен null
     */
    public void addCapabilityChange(@NonNull BlockPos pos) {
        Objects.requireNonNull(pos, "pos cannot be null");

        this.capabilityChanges.add(pos.immutable());
    }

    /**
     * Регистрирует мировую позицию, от которой
     * необходимо уведомить соседние блоки.
     *
     * <p>Не регистрирует инвалидацию capabilities
     * автоматически.</p>
     *
     * <p>Повторное добавление той же позиции
     * не изменяет накопленное множество
     * и порядок его обхода.</p>
     *
     * @param pos мировая позиция ресурсного подключения
     * @throws NullPointerException если pos равен null
     */
    public void addNeighborChange(@NonNull BlockPos pos) {
        Objects.requireNonNull(pos, "pos cannot be null");

        this.neighborChanges.add(pos.immutable());
    }

    /**
     * Возвращает неизменяемый снимок мировых позиций,
     * требующих инвалидации capabilities.
     *
     * <p>Сохраняет порядок добавления позиций.
     * Последующие изменения накопителя
     * не влияют на возвращённый снимок.</p>
     *
     * @return снимок позиций для инвалидации
     */
    public @NonNull @Unmodifiable Set<BlockPos> getCapabilityChanges() {
        return Collections.unmodifiableSet(new ObjectLinkedOpenHashSet<>(this.capabilityChanges));
    }

    /**
     * Возвращает неизменяемый снимок мировых позиций,
     * от которых необходимо уведомить соседние блоки.
     *
     * <p>Сохраняет порядок добавления позиций.
     * Последующие изменения накопителя
     * не влияют на возвращённый снимок.</p>
     *
     * @return снимок позиций для уведомления соседей
     */
    public @NonNull @Unmodifiable Set<BlockPos> getNeighborChanges() {
        return Collections.unmodifiableSet(new ObjectLinkedOpenHashSet<>(this.neighborChanges));
    }

    /**
     * Проверяет отсутствие накопленных изменений
     * ресурсной инфраструктуры.
     *
     * @return true, если оба множества изменений пусты
     */
    public boolean isEmpty() {
        return this.capabilityChanges.isEmpty() && this.neighborChanges.isEmpty();
    }
}
