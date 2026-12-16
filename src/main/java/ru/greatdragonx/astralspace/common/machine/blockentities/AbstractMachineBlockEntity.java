package ru.greatdragonx.astralspace.common.machine.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineResourceChanges;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeContext;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeParticipant;
import ru.greatdragonx.astralspace.common.machine.lifecycle.MachineRuntimeState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Базовый класс механизмов с управляемым жизненным
 * циклом ресурсной инфраструктуры.
 *
 * <p>Координирует открытие, закрытие и согласование
 * ориентации зарегистрированных ресурсных участников,
 * обеспечивая единый внешний допуск к ресурсным операциям.</p>
 *
 * <p>Владеет единственным {@link MachineRuntimeContext},
 * предоставляемым ресурсным участникам на протяжении
 * всего жизненного цикла экземпляра механизма.</p>
 *
 * <p>Координирует накопление и централизованную
 * публикацию изменений ресурсной инфраструктуры,
 * включая инвалидацию capabilities
 * и уведомление соседних блоков.</p>
 *
 * <p>При открытии и согласовании ориентации
 * публикует инвалидации capabilities после
 * завершения согласования всех участников,
 * а уведомления соседних блоков выполняет
 * после завершения защищённой lifecycle-операции.</p>
 *
 * <p>При штатном и аварийном закрытии runtime
 * публикует только инвалидации capabilities.</p>
 *
 * <p>При обычных ресурсных событиях обеспечивает
 * последовательную публикацию инвалидаций
 * capabilities и уведомлений соседних блоков
 * посредством общего контекста механизма.</p>
 *
 * <p>При возникновении ошибок lifecycle-операций
 * обеспечивает аварийную очистку ресурсной инфраструктуры
 * с сохранением первичного и дополнительных исключений.
 * Неуспешная очистка запрещает последующее открытие
 * runtime данного экземпляра.</p>
 *
 * <p>Ошибки уведомления соседних блоков
 * после успешной lifecycle-операции
 * не приводят к автоматическому аварийному
 * закрытию runtime механизма.</p>
 *
 * <p>Не управляет конкретными ресурсными хранилищами,
 * конфигурациями портов, производством, потреблением
 * или распределением ресурсов.</p>
 *
 * <p>Не поддерживает рекурсивное синхронное выполнение
 * lifecycle-операций.</p>
 *
 * @see MachineRuntimeContext
 * @see MachineRuntimeParticipant
 * @see MachineRuntimeState
 * @see MachineResourceChanges
 */
public abstract class AbstractMachineBlockEntity extends BlockEntity {
    /**
     * Текущее состояние общего runtime механизма.
     */
    private MachineRuntimeState runtimeState = MachineRuntimeState.CLOSED;

    /**
     * Признак окончательного завершения регистрации
     * ресурсных участников после начала обработки
     * первого onLoad.
     */
    private boolean participantRegistrationClosed = false;
    /**
     * Признак выполнения lifecycle-операции.
     * Используется для предотвращения рекурсивного
     * синхронного входа.
     */
    private boolean lifecycleOperationInProgress = false;
    /**
     * Признак запрета повторного открытия runtime
     * данного экземпляра после неуспешной очистки.
     */
    private boolean runtimeReopenBlocked = false;
    /**
     * Признак согласования ресурсных участников
     * с изменившейся ориентацией механизма.
     *
     * <p>Временно закрывает внешний ресурсный доступ
     * без изменения состояния {@link MachineRuntimeState#OPEN}.</p>
     */
    private boolean facingSynchronizationInProgress = false;

    /**
     * Единственный общий контекст ресурсных участников
     * данного экземпляра механизма.
     */
    private final MachineRuntimeContext runtimeContext;
    /**
     * Ресурсные участники в порядке их регистрации.
     *
     * <p>Открытие и согласование ориентации выполняются
     * в прямом порядке, закрытие — в обратном.</p>
     */
    private final List<MachineRuntimeParticipant> runtimeParticipants = new ArrayList<>();

    /**
     * Создаёт базовый экземпляр механизма
     * с закрытой ресурсной инфраструктурой.
     *
     * <p>Инициализирует общий контекст ресурсных участников,
     * не открывая runtime, не обращаясь к миру
     * и не вызывая операции контекста.</p>
     *
     * @param type       тип блочной сущности
     * @param pos        мировая позиция механизма
     * @param blockState начальное состояние блока
     */
    protected AbstractMachineBlockEntity(
        BlockEntityType<?> type,
        BlockPos pos,
        BlockState blockState
    )
    {
        super(type, pos, blockState);
        this.runtimeContext = new MachineRuntimeContext(
            this::hasServerContext,
            this::isMachineRuntimeOpen,
            this::isOwnerPresent,
            this::getBlockPos,
            this::getFacing,
            this::setChanged,
            this::publishResourceChanges
        );
    }

    /**
     * Обрабатывает загрузку экземпляра механизма
     * и открывает его ресурсную инфраструктуру
     * при наличии серверного контекста.
     *
     * <p>После вызова родительского метода окончательно
     * завершает регистрацию ресурсных участников
     * и проверяет обязательные зависимости механизма.</p>
     *
     * <p>Последовательно открывает участников
     * в порядке регистрации. Внешний ресурсный доступ
     * разрешается только после завершения подготовки
     * всех участников.</p>
     *
     * <p>Накапливает изменения ресурсной инфраструктуры
     * в процессе подготовки участников и публикует
     * собранные инвалидации capabilities после перехода
     * runtime в открытое состояние.</p>
     *
     * <p>При ошибке подготовки или инвалидации capabilities
     * выполняет аварийное закрытие всех участников,
     * открытие которых уже было начато, с последующей
     * попыткой публикации объединённых инвалидаций.</p>
     *
     * <p>После успешного открытия runtime и завершения
     * защищённой lifecycle-операции выполняет уведомление
     * соседних блоков для накопленных мировых позиций.</p>
     *
     * <p>Ошибка уведомления соседних блоков
     * не приводит к автоматическому аварийному
     * закрытию успешно открытого runtime.</p>
     *
     * <p>При аварийном закрытии дополнительные
     * уведомления соседних блоков не выполняются.</p>
     *
     * <p>Повторный вызов для открытого runtime
     * не приводит к повторной подготовке участников
     * и публикации ресурсных изменений.</p>
     *
     * @throws IllegalStateException при рекурсивном входе
     *                               или попытке повторного
     *                               открытия после
     *                               неуспешной очистки
     */
    @Override
    public final void onLoad() {
        this.ensureNoLifecycleOperation();
        MachineResourceChanges changes;
        this.lifecycleOperationInProgress = true;

        try {
            super.onLoad();
            this.participantRegistrationClosed = true;
            this.validateRuntimeDependencies();

            if (!this.hasServerContext()) {
                return;
            }

            if (this.runtimeState == MachineRuntimeState.OPEN) {
                return;
            }

            if (this.runtimeReopenBlocked) {
                throw new IllegalStateException(
                    "Machine runtime cannot be reopened after failed cleanup");
            }

            changes = new MachineResourceChanges();
            int startedParticipantCount = 0;

            this.runtimeState = MachineRuntimeState.OPENING;

            try {
                for (MachineRuntimeParticipant participant : this.runtimeParticipants) {
                    startedParticipantCount++;
                    participant.open(changes);
                }

                this.runtimeState = MachineRuntimeState.OPEN;
                this.invalidateCapabilities(changes.getCapabilityChanges());
            } catch (RuntimeException | Error exception) {
                Throwable failure = this.closeRuntimeParticipants(
                    startedParticipantCount,
                    changes,
                    exception
                );

                try {
                    this.invalidateCapabilities(changes.getCapabilityChanges());
                } catch (RuntimeException | Error cleanupException) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, cleanupException);
                }

                throwIfFailed(failure);
            }
        } finally {
            this.lifecycleOperationInProgress = false;
        }

        this.notifyNeighbors(changes.getNeighborChanges());
    }

    /**
     * Обрабатывает удаление экземпляра механизма.
     *
     * <p>Закрывает ресурсную инфраструктуру до вызова
     * соответствующего метода родительского класса.</p>
     *
     * <p>Вызов родительского метода выполняется
     * даже при возникновении ошибки закрытия.
     * Первичное исключение сохраняется, дополнительные
     * исключения присоединяются к нему как подавленные.</p>
     *
     * @throws IllegalStateException при рекурсивном входе
     *                               в lifecycle-операцию
     */
    @Override
    public final void setRemoved() {
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            Throwable failure = null;

            try {
                this.closeMachineRuntime();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            try {
                super.setRemoved();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            throwIfFailed(failure);
        } finally {
            this.lifecycleOperationInProgress = false;
        }
    }

    /**
     * Обрабатывает выгрузку чанка, содержащего механизм.
     *
     * <p>Закрывает ресурсную инфраструктуру до вызова
     * соответствующего метода родительского класса,
     * сохраняя ресурсы и конфигурацию механизма.</p>
     *
     * <p>После успешной очистки допускается последующее
     * штатное открытие runtime данного экземпляра.</p>
     *
     * <p>Вызов родительского метода выполняется
     * даже при возникновении ошибки закрытия.
     * Дополнительные исключения не заменяют первичное.</p>
     *
     * @throws IllegalStateException при рекурсивном входе
     *                               в lifecycle-операцию
     */
    @Override
    public final void onChunkUnloaded() {
        this.ensureNoLifecycleOperation();
        this.lifecycleOperationInProgress = true;

        try {
            Throwable failure = null;

            try {
                this.closeMachineRuntime();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            try {
                super.onChunkUnloaded();
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }

            throwIfFailed(failure);
        } finally {
            this.lifecycleOperationInProgress = false;
        }
    }

    /**
     * Обновляет состояние блока и при необходимости
     * согласовывает ориентацию ресурсных участников.
     *
     * <p>При неизменной горизонтальной ориентации
     * или закрытом runtime ограничивается обновлением
     * состояния блока.</p>
     *
     * <p>При изменении ориентации открытого механизма
     * временно закрывает внешний ресурсный доступ,
     * сохраняя состояние {@link MachineRuntimeState#OPEN}.</p>
     *
     * <p>Согласовывает участников в порядке регистрации
     * и накапливает изменения ресурсной инфраструктуры.
     * После завершения согласования восстанавливает
     * общий внешний допуск и публикует собранные
     * инвалидации capabilities.</p>
     *
     * <p>При ошибке согласования или инвалидации
     * capabilities выполняет аварийное закрытие
     * всех ресурсных участников с последующей
     * попыткой публикации объединённых инвалидаций.
     * Новое состояние блока не откатывается,
     * автоматическое повторное открытие не выполняется.</p>
     *
     * <p>После успешного согласования ориентации
     * и завершения защищённой lifecycle-операции
     * выполняет уведомление соседних блоков
     * для накопленных мировых позиций.</p>
     *
     * <p>Ошибка уведомления соседних блоков
     * не приводит к автоматическому аварийному
     * закрытию успешно согласованного runtime.</p>
     *
     * <p>При аварийном закрытии дополнительные
     * уведомления соседних блоков не выполняются.</p>
     *
     * @param blockState новое состояние блока
     * @throws NullPointerException  если состояние блока
     *                               равно {@code null}
     * @throws IllegalStateException при рекурсивном входе
     *                               в lifecycle-операцию
     */
    @Override
    @SuppressWarnings("deprecation")
    public final void setBlockState(
        @NonNull BlockState blockState
    )
    {
        Objects.requireNonNull(blockState, "blockState cannot be null");
        this.ensureNoLifecycleOperation();
        MachineResourceChanges changes;
        this.lifecycleOperationInProgress = true;

        try {
            Direction previousFacing = this.getFacing();
            super.setBlockState(blockState);
            Direction currentFacing = this.getFacing();

            if (previousFacing == currentFacing ||
                this.runtimeState == MachineRuntimeState.CLOSED)
            {
                return;
            }

            changes = new MachineResourceChanges();
            this.facingSynchronizationInProgress = true;

            try {
                for (MachineRuntimeParticipant participant : this.runtimeParticipants) {
                    participant.onFacingChanged(previousFacing, currentFacing, changes);
                }

                this.facingSynchronizationInProgress = false;
                this.invalidateCapabilities(changes.getCapabilityChanges());
            } catch (RuntimeException | Error exception) {
                Throwable failure = this.closeRuntimeParticipants(
                    this.runtimeParticipants.size(),
                    changes,
                    exception
                );

                try {
                    this.invalidateCapabilities(changes.getCapabilityChanges());
                } catch (RuntimeException | Error cleanupException) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, cleanupException);
                }

                throwIfFailed(failure);
            }

        } finally {
            this.facingSynchronizationInProgress = false;
            this.lifecycleOperationInProgress = false;
        }

        this.notifyNeighbors(changes.getNeighborChanges());
    }

    /**
     * Возвращает общий контекст ресурсных участников
     * данного экземпляра механизма.
     *
     * <p>Возвращаемый экземпляр контекста сохраняется
     * на протяжении всего жизненного цикла владельца.</p>
     *
     * @return общий контекст ресурсных участников
     */
    protected final @NonNull MachineRuntimeContext getRuntimeContext() {
        return this.runtimeContext;
    }

    /**
     * Возвращает текущее состояние общего runtime механизма.
     *
     * <p>Само по себе открытое состояние не гарантирует
     * доступность внешних ресурсных операций.</p>
     *
     * @return текущее состояние runtime
     * @see #isMachineRuntimeOpen()
     */
    protected final @NonNull MachineRuntimeState getMachineRuntimeState() {
        return this.runtimeState;
    }

    /**
     * Возвращает текущую горизонтальную ориентацию механизма.
     *
     * <p>Определяет направление по свойству
     * {@link BlockStateProperties#HORIZONTAL_FACING}
     * текущего состояния блока.</p>
     *
     * <p>При отсутствии данного свойства возвращает
     * {@link Direction#NORTH}.</p>
     *
     * @return текущая горизонтальная ориентация механизма
     */
    protected final @NonNull Direction getFacing() {
        BlockState state = this.getBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }

        return Direction.NORTH;
    }

    /**
     * Проверяет наличие серверного контекста механизма.
     *
     * <p>Серверный контекст считается доступным,
     * если владелец связан с серверным миром
     * и не отмечен как удалённый.</p>
     *
     * <p>Не проверяет состояние runtime, загруженность
     * чанка или фактическое присутствие данного
     * экземпляра блочной сущности в мире.</p>
     *
     * @return {@code true}, если серверный контекст доступен
     */
    protected final boolean hasServerContext() {
        return this.level instanceof ServerLevel && !this.isRemoved();
    }

    /**
     * Возвращает серверный уровень механизма.
     *
     * <p>Получение уровня допускается только в том случае,
     * если владелец связан с серверным миром
     * и не отмечен как удалённый.</p>
     *
     * <p>Не требует открытого ресурсного runtime,
     * не проверяет загруженность чанка или фактическое
     * присутствие данного экземпляра блок-сущности
     * в игровом мире.</p>
     *
     * <p>Предназначен для операций, выполнение которых
     * невозможно без серверного контекста.
     * Если отсутствие серверного контекста является
     * допустимой ситуацией, следует предварительно
     * использовать {@link #hasServerContext()}.</p>
     *
     * @return ненулевой серверный уровень механизма
     * @throws IllegalStateException если уровень отсутствует,
     *                               является клиентским
     *                               или владелец отмечен
     *                               как удалённый
     * @see #hasServerContext()
     */
    protected final @NonNull ServerLevel requireServerLevel() {
        if (!(this.level instanceof ServerLevel serverLevel) || this.isRemoved()) {
            throw new IllegalStateException("Machine server context is not available");
        }

        return serverLevel;
    }

    /**
     * Проверяет общий допуск к внешним ресурсным операциям.
     *
     * <p>Допуск разрешён только при открытом runtime,
     * наличии серверного контекста и отсутствии
     * выполняющегося согласования ориентации механизма.</p>
     *
     * <p>Не проверяет готовность конкретной ресурсной
     * подсистемы, доступность порта или действительность
     * отдельной физической привязки.</p>
     *
     * @return {@code true}, если общий внешний
     * ресурсный доступ разрешён
     */
    protected final boolean isMachineRuntimeOpen() {
        return this.hasServerContext() &&
            this.runtimeState == MachineRuntimeState.OPEN &&
            !this.facingSynchronizationInProgress;
    }

    /**
     * Регистрирует участника общего жизненного цикла механизма.
     *
     * <p>Участники сохраняются в порядке регистрации.
     * Повторная регистрация одного экземпляра запрещена.
     * Сравнение участников выполняется по идентичности
     * объектов, а не по их равенству.</p>
     *
     * <p>Регистрация допустима до окончательного завершения
     * регистрационного этапа при первом onLoad
     * и вне выполняющейся lifecycle-операции.</p>
     *
     * <p>Регистрация не открывает участника,
     * не изменяет состояние runtime и не обращается к миру.</p>
     *
     * @param participant регистрируемый ресурсный участник
     * @throws NullPointerException  если участник
     *                               равен {@code null}
     * @throws IllegalStateException если регистрация закрыта,
     *                               выполняется lifecycle-операция
     *                               или данный экземпляр
     *                               уже зарегистрирован
     */
    protected final void registerRuntimeParticipant(
        @NonNull MachineRuntimeParticipant participant
    )
    {
        Objects.requireNonNull(participant, "participant cannot be null");

        if (this.lifecycleOperationInProgress) {
            throw new IllegalStateException(
                "Cannot register runtime participant during lifecycle operation");
        }

        if (this.participantRegistrationClosed) {
            throw new IllegalStateException("Runtime participant registration is closed");
        }

        for (MachineRuntimeParticipant runtimeParticipant : this.runtimeParticipants) {
            if (participant == runtimeParticipant) {
                throw new IllegalStateException("Runtime participant is already registered");
            }
        }

        this.runtimeParticipants.add(participant);
    }

    /**
     * Проверяет наличие обязательных зависимостей механизма,
     * необходимых для открытия его ресурсной инфраструктуры.
     *
     * <p>Вызывается при обработке onLoad до проверки
     * возможности открытия серверного runtime,
     * в том числе при отсутствии серверного контекста.</p>
     *
     * <p>Базовая реализация не выполняет дополнительных
     * проверок. Наследники могут расширять проверку
     * собственными обязательными зависимостями,
     * вызывая родительскую реализацию.</p>
     *
     * <p>Метод не должен открывать или закрывать участников,
     * изменять состояние runtime или инициировать
     * другие lifecycle-операции.</p>
     */
    protected void validateRuntimeDependencies() {
        // Implementation in child
    }

    /**
     * Проверяет фактическое присутствие данного экземпляра
     * блочной сущности в серверном мире.
     *
     * <p>Проверяет серверный контекст, загруженность чанка
     * и идентичность блочной сущности, находящейся
     * по текущей позиции владельца.</p>
     *
     * <p>Не инициирует принудительную загрузку чанков
     * и не зависит от открытости runtime.</p>
     *
     * @return {@code true}, если по текущей позиции
     * в загруженном серверном мире находится
     * именно данный экземпляр владельца
     */
    private boolean isOwnerPresent() {
        if (!this.hasServerContext()) {
            return false;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }

        BlockPos pos = this.getBlockPos();
        int chunkX = pos.getX() >> 4;
        int chunkZ = pos.getZ() >> 4;

        if (!serverLevel.getChunkSource().hasChunk(chunkX, chunkZ)) {
            return false;
        }

        BlockEntity blockEntity = serverLevel.getBlockEntity(pos);
        return blockEntity == this;
    }

    /**
     * Централизованно публикует инвалидации capabilities
     * по переданным мировым позициям.
     *
     * <p>Обрабатывает позиции в порядке обхода
     * переданного множества независимо от типа ресурса
     * и текущего состояния runtime.</p>
     *
     * <p>При отсутствии серверного мира или затронутых
     * позиций завершает выполнение без дополнительных
     * операций. Незагруженные позиции пропускаются
     * без принудительной загрузки чанков.</p>
     *
     * <p>Ошибка обработки одной позиции не препятствует
     * попыткам обработки остальных позиций.
     * После завершения обхода пробрасывается первичное
     * исключение с накопленными подавленными исключениями.</p>
     *
     * @param positions множество мировых позиций,
     *                  требующих инвалидации capabilities
     * @throws NullPointerException если множество позиций
     *                              равно {@code null}
     */
    private void invalidateCapabilities(
        @NonNull Set<BlockPos> positions
    )
    {
        Objects.requireNonNull(positions, "positions cannot be null");

        if (positions.isEmpty()) {
            return;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }

        Throwable failure = null;

        for (BlockPos pos : positions) {
            try {
                int chunkX = pos.getX() >> 4;
                int chunkZ = pos.getZ() >> 4;

                if (serverLevel.getChunkSource().hasChunk(chunkX, chunkZ)) {
                    serverLevel.invalidateCapabilities(pos);
                }
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }
        }

        throwIfFailed(failure);
    }

    /**
     * Проверяет отсутствие выполняющейся lifecycle-операции.
     *
     * <p>Предотвращает рекурсивный синхронный вход
     * в операции управления жизненным циклом механизма.</p>
     *
     * @throws IllegalStateException если lifecycle-операция
     *                               уже выполняется
     */
    private void ensureNoLifecycleOperation() {
        if (this.lifecycleOperationInProgress) {
            throw new IllegalStateException(
                "Machine runtime lifecycle operation is already in progress");
        }
    }

    /**
     * Выполняет штатное закрытие общего runtime механизма.
     *
     * <p>Закрывает всех зарегистрированных участников
     * в обратном порядке и накапливает изменения
     * ресурсной инфраструктуры.</p>
     *
     * <p>После завершения закрытия публикует собранные
     * инвалидации capabilities. Дополнительные
     * уведомления соседних блоков не выполняются.</p>
     *
     * <p>Повторное закрытие уже закрытого runtime
     * не выполняет дополнительных операций.</p>
     *
     * <p>При ошибке очистки запрещает последующее открытие
     * runtime данного экземпляра. Накопленное исключение
     * пробрасывается после завершения всех попыток очистки
     * и публикации инвалидаций.</p>
     *
     * <p>Предполагает выполнение внутри lifecycle-операции
     * и самостоятельно не управляет защитой
     * от рекурсивного входа.</p>
     */
    private void closeMachineRuntime() {
        if (this.runtimeState == MachineRuntimeState.CLOSED) {
            return;
        }

        MachineResourceChanges changes = new MachineResourceChanges();

        Throwable failure = this.closeRuntimeParticipants(
            this.runtimeParticipants.size(),
            changes,
            null
        );

        try {
            this.invalidateCapabilities(changes.getCapabilityChanges());
        } catch (RuntimeException | Error exception) {
            this.runtimeReopenBlocked = true;
            failure = accumulateFailure(failure, exception);
        }

        throwIfFailed(failure);
    }

    /**
     * Централизованно уведомляет соседние блоки
     * об изменениях ресурсной инфраструктуры.
     *
     * <p>Обрабатывает позиции в порядке обхода
     * переданного множества независимо от типа ресурса.</p>
     *
     * <p>Уведомления выполняются только при наличии
     * серверного контекста, открытом runtime
     * и фактическом присутствии данного экземпляра
     * владельца в мире.</p>
     *
     * <p>Перед обработкой каждой позиции повторно
     * проверяет общий внешний ресурсный допуск
     * и актуальность владельца, поскольку уведомление
     * соседей может изменить состояние механизма.</p>
     *
     * <p>Пропускает позиции в незагруженных чанках.
     * Для уведомления использует штатный механизм
     * обновления соседних блоков Minecraft.</p>
     *
     * <p>Ошибка обработки одной позиции не препятствует
     * попыткам обработки остальных допустимых позиций.
     * После завершения обхода пробрасывается первичное
     * исключение с накопленными подавленными исключениями.</p>
     *
     * <p>Не изменяет состояние runtime и не выполняет
     * автоматического аварийного закрытия при ошибках
     * уведомления соседних блоков.</p>
     *
     * @param positions множество мировых позиций,
     *                  от которых необходимо уведомить
     *                  соседние блоки
     * @throws NullPointerException если множество позиций
     *                              равно {@code null}
     */
    private void notifyNeighbors(
        @NonNull Set<BlockPos> positions
    )
    {
        Objects.requireNonNull(positions, "positions cannot be null");

        if (positions.isEmpty()) {
            return;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return;
        }

        Throwable failure = null;

        for (BlockPos pos : positions) {
            try {
                if (!this.isMachineRuntimeOpen() || !this.isOwnerPresent()) {
                    break;
                }

                int chunkX = pos.getX() >> 4;
                int chunkZ = pos.getZ() >> 4;

                if (serverLevel.getChunkSource().hasChunk(chunkX, chunkZ)) {
                    serverLevel.updateNeighborsAt(pos, serverLevel.getBlockState(pos).getBlock());
                }
            } catch (RuntimeException | Error exception) {
                failure = accumulateFailure(failure, exception);
            }
        }

        throwIfFailed(failure);
    }

    /**
     * Централизованно публикует накопленные изменения
     * ресурсной инфраструктуры механизма.
     *
     * <p>Последовательно публикует инвалидации
     * capabilities и уведомления соседних блоков
     * для соответствующих множеств мировых позиций.</p>
     *
     * <p>При отсутствии накопленных изменений
     * завершает выполнение без дополнительных действий.</p>
     *
     * <p>Уведомления соседних блоков выполняются
     * только после успешной публикации инвалидаций
     * capabilities.</p>
     *
     * <p>Предназначен для обычных ресурсных событий
     * вне операций жизненного цикла механизма.</p>
     *
     * <p>Не изменяет состояние runtime, не выполняет
     * автоматического отката ресурсных изменений
     * и не инициирует аварийное закрытие механизма
     * при ошибках публикации.</p>
     *
     * @param changes накопитель изменений
     *                ресурсной инфраструктуры
     * @throws NullPointerException если changes
     *                              равен {@code null}
     */
    private void publishResourceChanges(
        @NonNull MachineResourceChanges changes
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        if (changes.isEmpty()) {
            return;
        }

        this.invalidateCapabilities(changes.getCapabilityChanges());
        this.notifyNeighbors(changes.getNeighborChanges());
    }

    /**
     * Закрывает указанное количество ресурсных участников
     * в порядке, обратном их регистрации.
     *
     * <p>Используется как при штатном закрытии,
     * так и при аварийной очистке полностью
     * или частично подготовленного runtime.</p>
     *
     * <p>Перед началом очистки переводит общий runtime
     * в состояние {@link MachineRuntimeState#CLOSING},
     * закрывая внешний ресурсный доступ.</p>
     *
     * <p>Ошибка закрытия одного участника не препятствует
     * очистке остальных участников и запрещает последующее
     * открытие runtime данного экземпляра.</p>
     *
     * <p>После завершения очистки гарантированно переводит
     * runtime в состояние {@link MachineRuntimeState#CLOSED}.</p>
     *
     * <p>Накапливает изменения ресурсной инфраструктуры,
     * не выполняя их самостоятельную публикацию
     * и не пробрасывая накопленные ошибки очистки.
     * Эти действия выполняются вызывающей операцией.</p>
     *
     * @param startedParticipantCount количество участников
     *                                с начала списка,
     *                                подлежащих закрытию
     * @param changes                 накопитель изменений
     *                                ресурсной инфраструктуры
     * @param primaryFailure          ранее возникшее первичное
     *                                исключение или {@code null}
     * @return первичное исключение с накопленными
     * подавленными исключениями или {@code null},
     * если ошибки отсутствуют
     * @throws NullPointerException     если changes
     *                                  равен {@code null}
     * @throws IllegalArgumentException если количество
     *                                  участников отрицательно
     *                                  или превышает количество
     *                                  зарегистрированных
     *                                  участников
     */
    private @Nullable Throwable closeRuntimeParticipants(
        int startedParticipantCount,
        @NonNull MachineResourceChanges changes,
        @Nullable Throwable primaryFailure
    )
    {
        Objects.requireNonNull(changes, "changes cannot be null");

        if (startedParticipantCount < 0) {
            throw new IllegalArgumentException("startedParticipantCount cannot be negative");
        }

        if (startedParticipantCount > this.runtimeParticipants.size()) {
            throw new IllegalArgumentException(
                "startedParticipantCount cannot exceed registered participant count");
        }

        this.runtimeState = MachineRuntimeState.CLOSING;
        Throwable failure = primaryFailure;

        try {
            for (int i = startedParticipantCount - 1; i >= 0; i--) {
                try {
                    MachineRuntimeParticipant participant = this.runtimeParticipants.get(i);
                    participant.close(changes);
                } catch (RuntimeException | Error exception) {
                    this.runtimeReopenBlocked = true;
                    failure = accumulateFailure(failure, exception);
                }
            }
        } finally {
            this.runtimeState = MachineRuntimeState.CLOSED;
        }

        return failure;
    }

    /**
     * Накапливает исключения, сохраняя исходное
     * первичное исключение.
     *
     * <p>При отсутствии первичного исключения возвращает
     * новое исключение. В противном случае присоединяет
     * новое исключение к первичному как подавленное.</p>
     *
     * <p>Не допускает присоединения исключения
     * к самому себе.</p>
     *
     * @param primary ранее накопленное первичное
     *                исключение или {@code null}
     * @param failure новое возникшее исключение
     * @return первичное исключение
     */
    private static @NonNull Throwable accumulateFailure(
        @Nullable Throwable primary,
        @NonNull Throwable failure
    )
    {
        if (primary == null) {
            return failure;
        }

        if (primary == failure) {
            return primary;
        }

        primary.addSuppressed(failure);
        return primary;
    }

    /**
     * Пробрасывает накопленное исключение после завершения
     * необходимых операций обработки или очистки.
     *
     * <p>Сохраняет исходный экземпляр непроверяемого
     * исключения, включая его причину, стек вызовов
     * и подавленные исключения.</p>
     *
     * <p>При отсутствии накопленного исключения
     * завершает выполнение без дополнительных действий.</p>
     *
     * @param failure накопленное исключение или {@code null}
     * @throws RuntimeException      накопленное исключение
     *                               соответствующего типа
     * @throws Error                 накопленная ошибка
     * @throws IllegalStateException если накоплено
     *                               неожиданное проверяемое
     *                               исключение
     */
    private static void throwIfFailed(
        @Nullable Throwable failure
    )
    {
        switch (failure) {
            case null -> {
            }
            case RuntimeException runtimeException -> throw runtimeException;
            case Error error -> throw error;
            default -> throw new IllegalStateException("Unexpected checked exception during machine runtime operation",
                failure
            );
        }
    }
}
