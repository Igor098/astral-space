package ru.greatdragonx.astralspace.common.energy.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.common.energy.*;
import ru.greatdragonx.astralspace.common.energy.component.EnergyComponent;
import ru.greatdragonx.astralspace.common.energy.generation.GenerationProcess;
import ru.greatdragonx.astralspace.common.energy.generation.GeneratorConfiguration;
import ru.greatdragonx.astralspace.common.energy.generation.PersistentGenerationProcess;
import ru.greatdragonx.astralspace.common.energy.port.EnergyPortId;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlMode;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControlSerializer;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneControllable;
import ru.greatdragonx.astralspace.common.machine.redstone.RedstoneController;

import java.util.*;

/**
 * Базовая блок-сущность механизма,
 * предназначенного для производства энергии.
 *
 * <p>Расширяет общую энергетическую подсистему
 * механизмами производства, распределения
 * и выдачи энергии, независимыми от конкретного
 * способа её получения.</p>
 *
 * <p>Управление жизненным циклом, энергетическим
 * хранилищем, политикой портов, логическими
 * обработчиками и физическими привязками
 * обеспечивается родительскими классами.</p>
 *
 * <p>Данный класс отвечает за:</p>
 *
 * <ul>
 *     <li>выполнение производственного тика;</li>
 *     <li>распределение выдаваемой энергии
 *     между доступными выходными портами;</li>
 *     <li>активную и пассивную выдачу энергии
 *     в рамках единого бюджета передачи;</li>
 *     <li>учёт фактических показателей
 *     производства и передачи энергии;</li>
 *     <li>редстоун-контроль производства;</li>
 *     <li>сохранение и восстановление
 *     специализированного состояния генератора.</li>
 * </ul>
 *
 * <h2>Производственный процесс</h2>
 *
 * <p>Конкретный способ производства энергии
 * определяется реализацией {@link GenerationProcess}.
 * Наследник обязан однократно привязать
 * производственный процесс после инициализации
 * необходимых ему компонентов.</p>
 *
 * <p>Привязка должна быть выполнена до загрузки,
 * сохранения или открытия runtime механизма.</p>
 *
 * <p>Базовый генератор самостоятельно проверяет
 * общие условия производства, сохраняет полную
 * порцию произведённой энергии и уведомляет
 * производственный процесс об успешном
 * завершении производственного тика.</p>
 *
 * <h2>Энергетическая подсистема</h2>
 *
 * <p>Генератор поддерживает только внешнюю
 * выдачу энергии. Приём энергии через
 * энергетические порты не поддерживается.</p>
 *
 * <p>Все выходные порты используют единое
 * энергетическое хранилище, бюджет передачи,
 * распределитель и контроллер выдачи энергии.</p>
 *
 * <p>Специализированные контроллеры используют
 * общую политику энергетических портов,
 * предоставляемую родительским классом.</p>
 *
 * <p>Согласование доступных выходных портов
 * выполняется посредством
 * {@link #synchronizeEnergyTransferPorts()}
 * по запросу энергетического участника.</p>
 *
 * <p>Производство и фактическая передача энергии
 * требуют готовности серверной энергетической
 * подсистемы.</p>
 *
 * <h2>Готовность конструкции</h2>
 *
 * <p>Готовность конструкции определяется
 * независимо от готовности runtime механизма.</p>
 *
 * <p>Потеря готовности конструкции блокирует
 * производство и передачу энергии, но сама
 * по себе не закрывает runtime, не сбрасывает
 * энергетический запас, настройки портов
 * и состояние производственного процесса.</p>
 *
 * <h2>Редстоун-контроль</h2>
 *
 * <p>Редстоун-контроль ограничивает исключительно
 * производство энергии. При запрете производства
 * накопленная энергия остаётся доступной
 * для активной и пассивной выдачи через
 * разрешённые энергетические порты.</p>
 *
 * <h2>Сохранение состояния</h2>
 *
 * <p>Энергетический запас и настройки портов
 * сохраняются родительским классом.</p>
 *
 * <p>Генератор дополнительно сохраняет режим
 * редстоун-контроля и состояние производственного
 * процесса, если он реализует
 * {@link PersistentGenerationProcess}.</p>
 *
 * <p>Бюджет передачи, текущая статистика
 * и состояние распределителя не сериализуются.</p>
 *
 * <p>Горячее восстановление сериализуемого
 * состояния работающего серверного генератора
 * не поддерживается.</p>
 *
 * <h2>Ответственность наследников</h2>
 *
 * <p>Наследники определяют конкретный производственный
 * процесс, его ресурсы, дополнительные состояния,
 * визуальное представление, пользовательский
 * интерфейс и особенности конструкции.</p>
 *
 * <p>Дополнительные участники жизненного цикла
 * регистрируются посредством API общего
 * координатора механизма.</p>
 *
 * <p>При расширении проверки зависимостей
 * и сериализации наследники обязаны вызывать
 * соответствующую реализацию родительского класса.</p>
 *
 * <p>Регистрация блока, блок-сущности,
 * энергетических capabilities и серверного
 * ticker выполняется за пределами данного класса.</p>
 *
 * <p>Серверные операции рассчитаны на выполнение
 * в игровом потоке. Независимый многопоточный
 * доступ и реентерабельное разрушение генератора
 * из выполняемых энергетических операций
 * не поддерживаются.</p>
 *
 * @see AbstractEnergyMachineBlockEntity
 * @see GeneratorConfiguration
 * @see GenerationProcess
 * @see PersistentGenerationProcess
 * @see EnergyOutputController
 * @see RedstoneControllable
 */
public abstract class AbstractGeneratorBlockEntity extends
    AbstractEnergyMachineBlockEntity implements RedstoneControllable
{
    /**
     * Ключ секции сериализуемого состояния
     * производственного процесса.
     */
    private static final String GENERATION_PROCESS_KEY = "generation_process";

    /**
     * Неизменяемая конфигурация генератора,
     * определяющая энергетические характеристики,
     * правила и топологию энергетических портов.
     */
    private final GeneratorConfiguration configuration;

    /**
     * Менеджер распределения общего объёма
     * выдаваемой энергии между доступными
     * энергетическими портами генератора.
     */
    private final EnergyDistributionManager distribution;

    /**
     * Единый бюджет выдачи энергии за игровой тик.
     *
     * <p>Используется всеми энергетическими портами
     * независимо от способа передачи энергии:
     * активной выдачи (Push) или пассивного
     * извлечения (Pull).</p>
     */
    private final EnergyTransferBudget outputBudget;

    /**
     * Компонент учёта фактически переданной энергии.
     *
     * <p>Предоставляет итоговую скорость передачи
     * за предыдущий завершённый игровой тик.</p>
     */
    private final EnergyTransferTracker transferTracker;

    /**
     * Контроллер выдачи энергии, объединяющий
     * энергетическое хранилище, политику портов,
     * распределение энергии, бюджет передачи
     * и учёт фактически выполненных операций.
     */
    private final EnergyOutputController outputController;

    /**
     * Компонент транзакционной активной выдачи
     * энергии во внешние энергетические хранилища.
     */
    private final EnergyPushTransfer pushTransfer;

    /**
     * Контроллер редстоун-управления генератором,
     * хранящий выбранный режим и определяющий
     * возможность производства энергии
     * по актуальному редстоун-сигналу.
     */
    private final RedstoneController redstoneController;

    /**
     * Производственный процесс конкретного генератора.
     *
     * <p>До выполнения однократной привязки
     * имеет значение {@code null}.</p>
     *
     * <p>После привязки не допускает замены
     * другим производственным процессом.</p>
     */
    private @Nullable GenerationProcess generationProcess;

    /**
     * Количество энергии, фактически сохранённой
     * в рамках последнего выполненного
     * серверного производственного тика, в FE/t.
     *
     * <p>Сбрасывается перед обработкой
     * очередного серверного тика.</p>
     *
     * <p>Не является накопительным счётчиком
     * и не сериализуется.</p>
     */
    private int currentProductionRate = 0;

    /**
     * Инициализирует общую энергетическую
     * и специализированную генераторную подсистемы.
     *
     * <p>Передаёт родительскому классу ёмкость
     * энергетического хранилища, правила
     * и топологию энергетических портов.</p>
     *
     * <p>Использует созданные родительским классом
     * энергетический компонент и политику портов
     * для сборки выходной подсистемы генератора.</p>
     *
     * <p>Создаёт менеджер распределения энергии,
     * общий бюджет передачи, трекер, контроллер
     * выдачи и компонент активной передачи энергии.</p>
     *
     * <p>При наличии объявленных энергетических
     * портов однократно привязывает операции
     * внешней передачи энергии посредством
     * {@link EnergyPortDispatcher}.</p>
     *
     * <p>Входной контроллер не создаётся,
     * поскольку генератор не поддерживает
     * внешний приём энергии.</p>
     *
     * <p>Дополнительно создаёт контроллер
     * редстоун-управления.</p>
     *
     * <p>Конструктор не открывает runtime,
     * не обращается к внешним энергетическим
     * capabilities и не запускает производство.</p>
     *
     * <p>Наследник обязан самостоятельно создать
     * конкретный производственный процесс
     * и однократно привязать его через
     * {@link #bindGenerationProcess(GenerationProcess)}
     * после инициализации необходимых компонентов.</p>
     *
     * @param type          тип блок-сущности
     * @param pos           мировая позиция блок-сущности
     * @param blockState    начальное состояние блока
     * @param configuration конфигурация генератора
     * @throws NullPointerException     если обязательный
     *                                  ссылочный аргумент
     *                                  равен null
     * @throws IllegalArgumentException если конфигурация
     *                                  не соответствует
     *                                  контракту общей
     *                                  энергетической подсистемы
     */
    protected AbstractGeneratorBlockEntity(
        @NonNull BlockEntityType<?> type,
        @NonNull BlockPos pos,
        @NonNull BlockState blockState,
        @NonNull GeneratorConfiguration configuration
    )
    {
        super(
            type,
            pos,
            blockState,
            Objects.requireNonNull(configuration, "configuration cannot be null")
                .energy()
                .energyCapacity(),
            configuration.portRules(),
            configuration.topology()
        );

        this.configuration = configuration;

        EnergyOutputFactory.Result outputConfig = EnergyOutputFactory.create(
            this.getEnergyComponent(),
            this.getEnergyPortRules().portIds(),
            this.getEnergyPortPolicy(),
            this.configuration.energy().maxOutputPerTick(),
            this::getCurrentGameTime
        );
        this.distribution = outputConfig.distribution();
        this.outputBudget = outputConfig.outputBudget();
        this.transferTracker = outputConfig.transferTracker();
        this.outputController = outputConfig.outputController();
        this.pushTransfer = outputConfig.pushTransfer();

        if (!this.getEnergyPortRules().portIds().isEmpty()) {
            EnergyPortDispatcher dispatcher = new EnergyPortDispatcher(
                this.getEnergyComponent(),
                null,
                this.outputController
            );
            this.bindEnergyPortOperations(dispatcher);
        }

        this.redstoneController = new RedstoneController(
            this::isEnergyRuntimeReady,
            this::readRedstoneSignal,
            this::setChanged
        );
    }

    /**
     * Адаптирует серверный тик генератора к контракту
     * {@link BlockEntityTicker}.
     *
     * <p>Делегирует выполнение общего алгоритма серверного
     * тика переданному экземпляру генератора.</p>
     *
     * <p>Параметры уровня, позиции и состояния блока
     * предусмотрены контрактом Minecraft и непосредственно
     * не используются. Алгоритм тика работает с актуальным
     * контекстом самой блок-сущности.</p>
     *
     * <p>Предназначен для регистрации серверных тикеров
     * генераторов, наследующих данный класс.</p>
     *
     * @param level       уровень механизма
     * @param pos         позиция блока
     * @param state       состояние блока
     * @param blockEntity экземпляр генератора
     * @see #serverTick()
     */
    public static void serverTick(
        @NonNull Level level,
        @NonNull BlockPos pos,
        @NonNull BlockState state,
        @NonNull AbstractGeneratorBlockEntity blockEntity
    )
    {
        blockEntity.serverTick();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Возвращает текущий сохранённый режим
     * редстоун-управления генератором.</p>
     *
     * <p>Доступен независимо от готовности
     * серверной энергетической подсистемы
     * и конструкции генератора.</p>
     *
     * @return текущий режим редстоун-контроля
     */
    @Override
    public final @NonNull RedstoneControlMode getRedstoneControlMode() {
        return this.redstoneController.getRedstoneControlMode();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Делегирует изменение режима
     * контроллеру редстоун-управления.</p>
     *
     * <p>Изменение допускается только при готовой
     * серверной энергетической подсистеме.</p>
     *
     * <p>При фактическом изменении режима
     * блок-сущность помечается как изменённая.
     * Повторная установка текущего режима
     * не вызывает дополнительного уведомления.</p>
     *
     * <p>Изменение режима не влияет на настройки
     * и физические привязки энергетических портов,
     * накопленную энергию и бюджет её передачи.</p>
     *
     * @param mode запрашиваемый режим редстоун-контроля
     * @return {@code true}, если режим был изменён;
     * {@code false}, если изменение не выполнено
     * @throws NullPointerException если {@code mode}
     *                              равен {@code null}
     */
    @Override
    public final boolean changeRedstoneControlMode(
        @NonNull RedstoneControlMode mode
    )
    {
        return this.redstoneController.changeRedstoneControlMode(mode);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Определяет наличие актуального
     * редстоун-сигнала через контроллер
     * редстоун-управления.</p>
     *
     * <p>Результат не кэшируется между вызовами.</p>
     *
     * <p>При закрытой серверной энергетической
     * подсистеме возвращает {@code false}
     * без чтения редстоун-сигнала из мира.</p>
     *
     * @return {@code true}, если доступен
     * активный редстоун-сигнал; иначе {@code false}
     */
    @Override
    public final boolean hasRedstoneSignal() {
        return this.redstoneController.hasRedstoneSignal();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Определяет, запрещает ли текущий режим
     * редстоун-контроля производство энергии
     * с учётом актуального редстоун-сигнала.</p>
     *
     * <p>Запрет производства не ограничивает
     * активную и пассивную выдачу
     * ранее накопленной энергии.</p>
     *
     * <p>Метод не определяет общую готовность
     * генератора к производству энергии.</p>
     *
     * <p>При закрытой серверной энергетической
     * подсистеме возвращает {@code false}.</p>
     *
     * @return {@code true}, если производство
     * запрещено редстоун-контролем;
     * иначе {@code false}
     */
    @Override
    public final boolean isRedstoneBlockingOperation() {
        return this.redstoneController.isRedstoneBlockingOperation();
    }

    /**
     * Проверяет, была ли произведена энергия
     * в последнем обработанном серверном тике.
     *
     * <p>Результат определяется на основании
     * текущего показателя производства энергии.</p>
     *
     * <p>Не выполняет повторную проверку условий
     * производства, готовности конструкции,
     * редстоун-сигнала и производственного процесса.</p>
     *
     * <p>При закрытой серверной энергетической
     * подсистеме возвращает {@code false}.</p>
     *
     * @return {@code true}, если текущий показатель
     * производства энергии положительный;
     * иначе {@code false}
     * @see #getCurrentProductionRate()
     */
    public final boolean isProducingEnergy() {
        return this.getCurrentProductionRate() > 0;
    }

    /**
     * Возвращает текущую скорость производства
     * энергии генератором.
     *
     * <p>Показатель соответствует количеству
     * энергии, фактически сохранённой
     * в энергетическом хранилище в рамках
     * последнего обработанного серверного тика.</p>
     *
     * <p>Сбрасывается перед обработкой очередного
     * серверного тика и обновляется после
     * успешного сохранения полной порции
     * произведённой энергии.</p>
     *
     * <p>При изменении готовности конструкции
     * или режима редстоун-контроля показатель
     * самостоятельно не пересчитывается
     * и может сохранять предыдущее значение
     * до следующего серверного тика.</p>
     *
     * <p>При закрытой серверной энергетической
     * подсистеме возвращает {@code 0}.</p>
     *
     * @return текущая скорость производства
     * энергии в FE/t
     */
    public final int getCurrentProductionRate() {
        if (!this.isEnergyRuntimeReady()) {
            return 0;
        }

        return this.currentProductionRate;
    }

    /**
     * Возвращает фактическую скорость
     * выдачи энергии генератором.
     *
     * <p>Показатель определяется как суммарное
     * количество энергии, переданной
     * через все энергетические порты
     * за предыдущий завершённый игровой тик.</p>
     *
     * <p>Учитывает подтверждённые операции
     * активной выдачи (Push) и пассивного
     * извлечения (Pull).</p>
     *
     * <p>Пробные и отменённые транзакции,
     * а также передачи текущего игрового тика
     * не учитываются в возвращаемом значении.</p>
     *
     * <p>Если в предыдущем игровом тике
     * подтверждённые передачи отсутствовали,
     * возвращает {@code 0}.</p>
     *
     * <p>При закрытой серверной энергетической
     * подсистеме возвращает {@code 0}
     * без обращения к игровому времени.</p>
     *
     * @return фактическая скорость выдачи энергии
     * за предыдущий игровой тик в FE/t
     */
    public final int getCurrentTransferRate() {
        if (!this.isEnergyRuntimeReady()) {
            return 0;
        }

        long currentTick = this.getCurrentGameTime();
        return this.transferTracker.getCurrentTransferRate(currentTick);
    }

    /**
     * {@inheritDoc}
     *
     * <p>После проверки зависимостей общей
     * энергетической подсистемы проверяет наличие
     * обязательного производственного процесса.</p>
     *
     * <p>Производственный процесс должен быть
     * привязан независимо от наличия внешних
     * энергетических портов и серверного мира.</p>
     *
     * <p>Наследники, добавляющие собственные обязательные
     * зависимости, должны вызывать родительскую
     * реализацию.</p>
     *
     * @throws IllegalStateException если операции
     *                               объявленных энергетических
     *                               портов или производственный
     *                               процесс не привязаны
     * @see #bindGenerationProcess(GenerationProcess)
     */
    @Override
    protected void validateRuntimeDependencies() {
        super.validateRuntimeDependencies();
        this.requireGenerationProcess();
    }

    /**
     * {@inheritDoc}
     *
     * <p>Обновляет набор доступных выходных
     * энергетических портов посредством
     * контроллера выдачи энергии.</p>
     *
     * <p>Контроллер согласовывает доступные порты
     * с менеджером распределения энергии
     * на основании актуальной политики.</p>
     *
     * <p>Не требует готовности внешнего runtime
     * и не обращается к текущему игровому времени.</p>
     *
     * <p>Не выполняет фактическую передачу энергии,
     * не изменяет энергетический запас и не
     * инвалидирует capabilities самостоятельно.</p>
     *
     * @see EnergyOutputController#refreshAvailablePorts()
     */
    @Override
    protected void synchronizeEnergyTransferPorts() {
        this.outputController.refreshAvailablePorts();
    }

    /**
     * {@inheritDoc}
     *
     * <p>После сохранения общего энергетического
     * состояния сохраняет специализированное
     * состояние генератора:</p>
     *
     * <ul>
     *     <li>режим редстоун-контроля;</li>
     *     <li>состояние производственного процесса,
     *     если он реализует
     *     {@link PersistentGenerationProcess}.</li>
     * </ul>
     *
     * <p>Состояние производственного процесса
     * сохраняется в отдельной дочерней секции
     * generation_process.</p>
     *
     * <p>Для процессов, не реализующих контракт
     * сериализации, отдельная секция не создаётся.</p>
     *
     * <p>Бюджет передачи, текущая статистика,
     * состояние распределителя и готовность
     * конструкции не сериализуются данным классом.</p>
     *
     * <p>Не требует готовности runtime, но требует
     * предварительной привязки производственного
     * процесса.</p>
     *
     * <p>Наследники, сохраняющие дополнительное
     * состояние, обязаны вызывать данную реализацию.</p>
     *
     * @param output контекст сохранения
     *               сериализуемого состояния
     * @throws NullPointerException  если output равен null
     * @throws IllegalStateException если производственный
     *                               процесс не привязан
     */
    @Override
    protected void saveAdditional(@NonNull ValueOutput output) {
        Objects.requireNonNull(output, "output cannot be null");
        GenerationProcess process = this.requireGenerationProcess();

        super.saveAdditional(output);

        RedstoneControlSerializer.save(output, this.redstoneController.getRedstoneControlMode());

        if (process instanceof PersistentGenerationProcess persistentProcess) {
            ValueOutput processOutput = output.child(GENERATION_PROCESS_KEY);
            persistentProcess.saveState(processOutput);
        }
    }

    /**
     * {@inheritDoc}
     *
     * <p>После восстановления общего энергетического
     * состояния восстанавливает режим редстоун-контроля
     * и состояние сериализуемого производственного
     * процесса.</p>
     *
     * <p>Для процесса, реализующего
     * {@link PersistentGenerationProcess},
     * восстановление выполняется независимо
     * от наличия дочерней секции generation_process.</p>
     *
     * <p>При отсутствии корректной дочерней секции
     * процессу предоставляется пустой контекст
     * восстановления, позволяющий применить
     * предусмотренное им начальное состояние.</p>
     *
     * <p>Восстановление режима редстоун-контроля
     * выполняется без обычных уведомлений
     * об изменении конфигурации.</p>
     *
     * <p>Не открывает runtime, не запускает
     * производственный процесс, не выполняет
     * передачу энергии и не согласовывает порты.</p>
     *
     * <p>Первоначальное согласование энергетической
     * подсистемы выполняется при штатном открытии
     * общего runtime механизма.</p>
     *
     * <p>Горячее восстановление состояния
     * работающего серверного генератора
     * не поддерживается.</p>
     *
     * <p>Наследники, восстанавливающие дополнительное
     * состояние, обязаны вызывать данную реализацию.</p>
     *
     * @param input контекст восстановления
     *              сериализуемого состояния
     * @throws NullPointerException  если input равен null
     * @throws IllegalStateException если производственный
     *                               процесс не привязан
     */
    @Override
    protected void loadAdditional(@NonNull ValueInput input) {
        Objects.requireNonNull(input, "input cannot be null");
        GenerationProcess process = this.requireGenerationProcess();

        super.loadAdditional(input);

        RedstoneControlMode mode = RedstoneControlSerializer.load(input);
        this.redstoneController.restoreMode(mode);

        if (process instanceof PersistentGenerationProcess persistentProcess) {
            ValueInput processInput = input.childOrEmpty(GENERATION_PROCESS_KEY);
            persistentProcess.restoreState(processInput);
        }
    }

    /**
     * Читает актуальный редстоун-сигнал,
     * поступающий на генератор.
     *
     * <p>Базовая реализация проверяет наличие
     * сигнала от соседних блоков относительно
     * позиции блок-сущности генератора.</p>
     *
     * <p>При отсутствии серверного мира
     * возвращает {@code false}.</p>
     *
     * <p>Наследники могут переопределить метод
     * для использования других источников
     * редстоун-сигнала, например специального
     * управляющего порта многоблочной конструкции.</p>
     *
     * <p>Реализация должна предоставлять актуальное
     * состояние сигнала и не изменять режим
     * редстоун-контроля, энергетическое хранилище
     * и состояние производственного процесса.</p>
     *
     * @return {@code true}, если присутствует
     * активный редстоун-сигнал; иначе {@code false}
     */
    protected boolean readRedstoneSignal() {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }

        return serverLevel.hasNeighborSignal(this.getBlockPos());
    }

    /**
     * Уведомляет наследника о результате
     * производства энергии в текущем
     * серверном тике.
     *
     * <p>Вызывается после штатного завершения
     * попытки производства независимо от того,
     * была произведена энергия или нет.</p>
     *
     * <p>При успешном производстве вызывается
     * после сохранения полной порции энергии,
     * обновления показателя производства
     * и уведомления производственного процесса
     * о завершении производственного тика.</p>
     *
     * <p>Уведомление выполняется до возможного
     * второго прохода активной выдачи энергии.</p>
     *
     * <p>Метод может вызываться несколько
     * последовательных игровых тиков
     * с одним и тем же значением параметра.</p>
     *
     * <p>Не является уведомлением исключительно
     * об изменении состояния производства.</p>
     *
     * <p>Базовая реализация не выполняет
     * дополнительных операций.</p>
     *
     * <p>Наследники могут использовать метод
     * для обновления производственного
     * и визуального состояния генератора,
     * не изменяя общий алгоритм производства
     * и передачи энергии.</p>
     *
     * @param producing {@code true}, если в текущем
     *                  серверном тике успешно произведена
     *                  энергия; иначе {@code false}
     */
    protected void onProductionStateUpdated(boolean producing) {}

    /**
     * Выполняет один серверный тик генератора.
     *
     * <p>При закрытой серверной энергетической
     * подсистеме завершает выполнение без изменения
     * состояния и вызова производственного процесса.</p>
     *
     * <p>При готовой энергетической подсистеме
     * выполняет следующие операции:</p>
     *
     * <ol>
     *     <li>проверяет наличие обязательного
     *     производственного процесса;</li>
     *     <li>сбрасывает показатель текущей
     *     скорости производства энергии;</li>
     *     <li>выполняет первый проход активной
     *     выдачи накопленной энергии;</li>
     *     <li>выполняет попытку производства
     *     полной порции энергии;</li>
     *     <li>уведомляет наследника о результате
     *     производства;</li>
     *     <li>при успешном производстве и наличии
     *     остатка общего бюджета выполняет
     *     второй проход активной выдачи энергии.</li>
     * </ol>
     *
     * <p>Первый проход активной выдачи позволяет
     * освободить место в энергетическом хранилище
     * до проверки возможности производства.</p>
     *
     * <p>Второй проход позволяет передать
     * потребителям только что произведённую
     * энергию в пределах оставшегося бюджета.</p>
     *
     * <p>Оба прохода активной выдачи и внешние
     * операции пассивного извлечения используют
     * единый бюджет передачи текущего игрового тика.</p>
     *
     * <p>Запрет производства редстоун-контролем
     * не препятствует первому проходу выдачи
     * ранее накопленной энергии.</p>
     *
     * <p>При неготовой конструкции производство
     * и передача энергии блокируются соответствующими
     * проверками готовности и доступности портов.</p>
     *
     * <p>Метод должен вызываться серверным ticker
     * один раз за игровой тик. Самостоятельная
     * регистрация ticker и защита от повторного
     * вызова в пределах одного игрового тика
     * не выполняются.</p>
     *
     * <p>Выполнение всего серверного тика
     * не является единой транзакцией.
     * Исключения производственного процесса
     * и других компонентов передаются
     * вызывающему коду.</p>
     *
     * @throws IllegalStateException если производственный
     *                               процесс не привязан
     *                               либо нарушен инвариант
     *                               производства энергии
     */
    protected final void serverTick() {
        if (!this.isEnergyRuntimeReady()) {
            return;
        }
        this.requireGenerationProcess();
        this.currentProductionRate = 0;

        this.pushEnergyToNeighbors();

        boolean producing = this.tryProduceEnergy();
        this.onProductionStateUpdated(producing);

        if (producing) {
            long currentGameTime = this.getCurrentGameTime();
            int remainingBudget = this.outputBudget.getRemaining(currentGameTime);

            if (remainingBudget > 0) {
                this.pushEnergyToNeighbors();
            }
        }
    }

    /**
     * Однократно привязывает конкретный
     * производственный процесс к генератору.
     *
     * <p>Метод предназначен для вызова наследником
     * после создания всех компонентов, необходимых
     * производственному процессу.</p>
     *
     * <p>Привязка должна быть выполнена до вызова
     * методов загрузки, сохранения и открытия
     * серверной энергетической подсистемы.</p>
     *
     * <p>Повторная привязка запрещена независимо
     * от того, передаётся тот же экземпляр
     * производственного процесса или другой.</p>
     *
     * <p>Метод не запускает производственный процесс,
     * не выполняет восстановление его состояния
     * и не открывает энергетическую подсистему.</p>
     *
     * @param generationProcess производственный процесс
     *                          конкретного генератора
     * @throws NullPointerException  если переданный
     *                               процесс равен {@code null}
     * @throws IllegalStateException если производственный
     *                               процесс уже привязан
     */
    protected final void bindGenerationProcess(
        @NonNull GenerationProcess generationProcess
    )
    {
        Objects.requireNonNull(generationProcess, "generationProcess cannot be null");
        if (this.generationProcess != null) {
            throw new IllegalStateException("Generation process is already bound");
        }

        this.generationProcess = generationProcess;
    }

    /**
     * Возвращает обязательный производственный
     * процесс генератора.
     *
     * <p>Используется внутренними операциями,
     * выполнение которых требует предварительной
     * инициализации производственного процесса.</p>
     *
     * <p>Отсутствие производственного процесса
     * рассматривается как нарушение контракта
     * инициализации генератора.</p>
     *
     * @return привязанный производственный процесс
     * @throws IllegalStateException если производственный
     *                               процесс не привязан
     */
    private @NonNull GenerationProcess requireGenerationProcess() {
        if (this.generationProcess == null) {
            throw new IllegalStateException("Generation process is not bound");
        }

        return this.generationProcess;
    }

    /**
     * Выполняет попытку производства энергии
     * за один производственный тик.
     *
     * <p>Перед подготовкой производственного
     * процесса последовательно проверяет:</p>
     *
     * <ol>
     *     <li>готовность конструкции генератора;</li>
     *     <li>наличие свободного места
     *     для полной порции производимой энергии;</li>
     *     <li>разрешение производства
     *     редстоун-контролем.</li>
     * </ol>
     *
     * <p>Если любое из общих условий не выполнено,
     * производственный процесс не подготавливается
     * и энергия не производится.</p>
     *
     * <p>После успешной проверки общих условий
     * вызывает {@link GenerationProcess#prepareProductionTick()}.</p>
     *
     * <p>Если производственный процесс не готов
     * к производству, завершает выполнение
     * без записи произведённой энергии.</p>
     *
     * <p>При успешной подготовке сохраняет
     * полную порцию производимой энергии
     * в общем энергетическом хранилище.</p>
     *
     * <p>Фактическое количество сохранённой энергии
     * должно совпадать с заданной производительностью.
     * Частичное производство рассматривается
     * как нарушение внутреннего инварианта
     * генератора.</p>
     *
     * <p>После успешного сохранения полной порции
     * обновляет показатель текущего производства
     * и однократно вызывает
     * {@link GenerationProcess#onProductionTickCompleted()}.</p>
     *
     * <p>Не проверяет остаток бюджета выдачи энергии.
     * Производство может выполняться при полностью
     * исчерпанном бюджете передачи, если
     * в хранилище достаточно свободного места.</p>
     *
     * <p>Подготовка, сохранение энергии
     * и завершение производственного тика
     * не объединяются в общую транзакцию.
     * При нарушении инварианта или возникновении
     * исключения ранее выполненные изменения
     * автоматически не откатываются.</p>
     *
     * <p>Предназначен для внутреннего вызова
     * при обработке серверного тика
     * с готовой энергетической подсистемой.</p>
     *
     * @return {@code true}, если производственный
     * тик успешно завершён; {@code false},
     * если производство было пропущено
     * @throws IllegalStateException если производственный
     *                               процесс не привязан
     *                               либо фактически сохранено
     *                               непредусмотренное
     *                               количество энергии
     */
    private boolean tryProduceEnergy() {
        if (!this.isStructureReady()) {
            return false;
        }

        int generationPerTick = this.configuration.energy().generationPerTick();

        long capacity = this.getEnergyCapacity();
        long storedEnergy = this.getStoredEnergy();
        long freeSpace = capacity - storedEnergy;

        if (freeSpace < generationPerTick) {
            return false;
        }

        if (this.isRedstoneBlockingOperation()) {
            return false;
        }

        GenerationProcess process = this.requireGenerationProcess();
        if (!process.prepareProductionTick()) {
            return false;
        }

        EnergyComponent component = this.getEnergyComponent();
        int producedEnergy = component.storeProducedEnergy(generationPerTick);

        if (producedEnergy != generationPerTick) {
            throw new IllegalStateException(
                "Unexpected energy production amount: expected %d FE, but stored %d FE".formatted(
                    generationPerTick,
                    producedEnergy
                ));
        }

        this.currentProductionRate = producedEnergy;
        process.onProductionTickCompleted();

        return true;
    }

    /**
     * Определяет наблюдаемую возможность
     * приёма энергии внешним энергетическим
     * обработчиком.
     *
     * <p>Выполняет пробную вставку энергии
     * в количестве, равном максимальному
     * общему бюджету выдачи генератора
     * за игровой тик.</p>
     *
     * <p>Пробная вставка выполняется внутри
     * отдельной корневой транзакции,
     * которая не подтверждается.</p>
     *
     * <p>При закрытии транзакции изменения
     * транзакционного состояния внешнего
     * энергетического обработчика откатываются.</p>
     *
     * <p>Полученное количество используется
     * как наблюдение потенциального
     * спроса внешнего потребителя,
     * а не как фактически переданная энергия.</p>
     *
     * <p>Не извлекает энергию из хранилища
     * генератора, не расходует его бюджет
     * передачи и не регистрирует фактическую
     * выдачу энергии.</p>
     *
     * <p>Проба не ограничивается текущим
     * запасом энергии генератора
     * или остатком его бюджета передачи.</p>
     *
     * <p>Результат не гарантирует возможность
     * передачи того же количества энергии
     * при последующей фактической операции.</p>
     *
     * <p>Корректность отката зависит от соблюдения
     * внешним энергетическим обработчиком
     * транзакционного контракта NeoForge.</p>
     *
     * @param target внешний энергетический обработчик
     * @return количество энергии, принятое
     * в рамках пробной транзакции
     * @throws NullPointerException если {@code target}
     *                              равен {@code null}
     */
    private int probeEnergyAcceptance(
        @NonNull EnergyHandler target
    )
    {
        Objects.requireNonNull(target, "target cannot be null");

        int maxOutputPerTick = this.configuration.energy().maxOutputPerTick();

        try (Transaction transaction = Transaction.openRoot()) {
            return target.insert(maxOutputPerTick, transaction);
        }
    }

    /**
     * Формирует упорядоченный список энергетических
     * портов, доступных для выдачи энергии
     * в текущем игровом тике.
     *
     * <p>Исходный порядок определяется порядком
     * объявления портов в конфигурации генератора.</p>
     *
     * <p>В результирующий список включаются
     * только порты, для которых текущая
     * политика разрешает извлечение энергии.</p>
     *
     * <p>Начальная позиция обхода циклически
     * смещается на значение, вычисляемое
     * по номеру текущего игрового тика
     * и количеству доступных портов.</p>
     *
     * <p>Ротация позволяет изменять порядок
     * обслуживания портов между игровыми тиками
     * и не отдавать постоянный приоритет
     * одному и тому же порту.</p>
     *
     * <p>Метод не распределяет энергетические
     * квоты и не изменяет общий бюджет
     * передачи энергии.</p>
     *
     * <p>Возвращаемый список является
     * отдельной изменяемой коллекцией.</p>
     *
     * @param currentTick текущий игровой тик
     * @return список доступных для выдачи энергии
     * портов с циклически смещённым порядком обхода
     */
    private @NonNull List<EnergyPortId> getRotatedOutputPorts(
        long currentTick
    )
    {
        List<EnergyPortId> ports = new ArrayList<>();
        for (EnergyPortId portId : this.getEnergyPortRules().portIds()) {
            if (this.getEnergyPortPolicy().allowsExtract(portId)) {
                ports.add(portId);
            }
        }

        if (ports.isEmpty()) {
            return ports;
        }

        int shift = Math.floorMod(currentTick, ports.size());
        Collections.rotate(ports, -shift);

        return ports;
    }

    /**
     * Выполняет поиск энергетического
     * обработчика соседнего потребителя
     * для указанного энергетического порта.
     *
     * <p>Перед поиском проверяет готовность
     * серверной энергетической подсистемы
     * и разрешение выдачи энергии
     * через указанный порт.</p>
     *
     * <p>Разрешает логический порт в мировую
     * точку подключения с учётом текущей
     * ориентации генератора.</p>
     *
     * <p>Позиция соседнего потребителя определяется
     * смещением мировой позиции порта
     * в направлении его внешней стороны.</p>
     *
     * <p>Энергетическая capability запрашивается
     * со стороны соседнего блока, обращённой
     * к физической точке подключения
     * генератора.</p>
     *
     * <p>Если чанк соседнего блока не загружен,
     * возвращает {@code null} без его
     * принудительной загрузки.</p>
     *
     * <p>Результат поиска не кэшируется.
     * Каждый вызов выполняет новый запрос
     * энергетической capability, что позволяет
     * учитывать изменения состояния соседнего
     * потребителя между пробной и фактической
     * передачей энергии.</p>
     *
     * <p>Получение обработчика не гарантирует,
     * что соседний потребитель способен
     * принять положительное количество энергии.</p>
     *
     * @param portId идентификатор энергетического порта
     * @return энергетический обработчик
     * соседнего потребителя или {@code null},
     * если передача через данный порт недоступна
     * @throws NullPointerException если {@code portId}
     *                              равен {@code null}
     */
    private @Nullable EnergyHandler getNeighborEnergyHandler(
        @NonNull EnergyPortId portId
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");

        if (!this.isEnergyRuntimeReady()) {
            return null;
        }

        if (!this.getEnergyPortPolicy().allowsExtract(portId)) {
            return null;
        }

        if (!(this.level instanceof ServerLevel serverLevel)) {
            return null;
        }

        Optional<WorldPortPoint> pointOptional = this.resolveEnergyPort(portId);
        if (pointOptional.isEmpty()) {
            return null;
        }

        WorldPortPoint point = pointOptional.get();

        BlockPos neighborPos = point.worldPos().relative(point.outwardFace());

        if (!serverLevel.getChunkSource().hasChunk(
            neighborPos.getX() >> 4,
            neighborPos.getZ() >> 4
        ))
        {
            return null;
        }

        Direction neighborSide = point.outwardFace().getOpposite();

        return serverLevel.getCapability(Capabilities.Energy.BLOCK, neighborPos, neighborSide);
    }

    /**
     * Выполняет один проход активной выдачи
     * энергии соседним потребителям.
     *
     * <p>При закрытой серверной энергетической
     * подсистеме завершает выполнение
     * без дополнительных операций.</p>
     *
     * <p>Проход состоит из двух последовательных
     * этапов: обнаружения потенциального
     * спроса и фактической передачи энергии.</p>
     *
     * <h4>Обнаружение спроса</h4>
     *
     * <p>Формирует список доступных выходных
     * портов с учётом ротации порядка обхода
     * в текущем игровом тике.</p>
     *
     * <p>Для каждого порта запрашивает
     * энергетический обработчик соседнего
     * потребителя и выполняет пробную
     * транзакционную вставку энергии.</p>
     *
     * <p>Положительные результаты пробных
     * вставок передаются менеджеру распределения
     * энергии в качестве актуального
     * наблюдения Push-доступности портов.</p>
     *
     * <p>Обнаружение спроса выполняется
     * независимо от текущего запаса энергии
     * и остатка общего бюджета передачи.</p>
     *
     * <p>Отсутствие доступных потребителей
     * также передаётся менеджеру распределения
     * посредством пустого набора наблюдений.</p>
     *
     * <h4>Фактическая передача энергии</h4>
     *
     * <p>Последовательно обходит доступные
     * выходные порты в сформированном порядке.</p>
     *
     * <p>Перед каждой операцией повторно
     * проверяет готовность серверной
     * энергетической подсистемы, наличие
     * накопленной энергии, остаток бюджета
     * передачи и разрешение выдачи энергии
     * через соответствующий порт.</p>
     *
     * <p>Энергетический обработчик соседнего
     * потребителя запрашивается повторно,
     * независимо от результата предыдущей
     * пробной операции.</p>
     *
     * <p>Фактическая передача выполняется
     * посредством компонента активной выдачи
     * энергии в отдельной корневой транзакции
     * для каждого порта.</p>
     *
     * <p>Транзакция подтверждается только
     * при положительном количестве
     * переданной энергии.</p>
     *
     * <p>При исчерпании запаса энергии
     * или общего бюджета передачи
     * дальнейший обход прекращается.</p>
     *
     * <h4>Ограничения</h4>
     *
     * <p>Все операции активной выдачи
     * используют единый энергетический
     * буфер и общий бюджет передачи,
     * разделяемый с пассивным извлечением.</p>
     *
     * <p>Один проход не представляет собой
     * общую транзакцию для всех портов.
     * Ранее подтверждённые операции передачи
     * не откатываются при возникновении
     * исключения в последующей операции.</p>
     *
     * <p>Не выполняет принудительную
     * загрузку чанков соседних потребителей.</p>
     *
     * <p>Не проверяет редстоун-контроль,
     * поскольку редстоун ограничивает
     * производство, а не выдачу ранее
     * накопленной энергии.</p>
     */
    private void pushEnergyToNeighbors() {
        if (!this.isEnergyRuntimeReady()) {
            return;
        }
        long currentTick = this.getCurrentGameTime();
        List<EnergyPortId> rotatedPorts = this.getRotatedOutputPorts(currentTick);

        Map<EnergyPortId, Integer> pushAvailability = new HashMap<>();

        for (EnergyPortId portId : rotatedPorts) {
            EnergyHandler handler = this.getNeighborEnergyHandler(portId);
            if (handler == null) {
                continue;
            }

            int accepted = this.probeEnergyAcceptance(handler);
            if (accepted > 0) {
                pushAvailability.put(portId, accepted);
            }
        }

        this.distribution.updatePushAvailability(pushAvailability, currentTick);

        for (EnergyPortId portId : rotatedPorts) {
            if (!this.isEnergyRuntimeReady()) {
                return;
            }

            long storedEnergy = this.getStoredEnergy();
            int budgetRemaining = this.outputBudget.getRemaining(currentTick);
            if (storedEnergy <= 0 || budgetRemaining <= 0) {
                return;
            }

            if (!this.getEnergyPortPolicy().allowsExtract(portId)) {
                continue;
            }

            EnergyHandler handler = this.getNeighborEnergyHandler(portId);
            if (handler == null) {
                continue;
            }

            try (Transaction transaction = Transaction.openRoot()) {
                int pushed = this.pushTransfer.push(
                    portId,
                    handler,
                    this.configuration.energy().maxOutputPerTick(),
                    transaction
                );
                if (pushed > 0) {
                    transaction.commit();
                }
            }
        }
    }
}
