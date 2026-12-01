# Редстоун-подсистема

**Статус:** пять общих типов и интеграция базового генератора этапа 9 реализованы; результаты проверок подтверждены разработчиком. Существующий общий пакет и меню Coal/Lava уже работают со старым BE API; их миграция на RedstoneControllable и реальные управляющие хэтчи предстоят.  
**Связанные решения:** [028](../decisions/AS-MACHINE-028.md), [023](../decisions/AS-MACHINE-023.md), [026](../decisions/AS-MACHINE-026.md), [027](../decisions/AS-MACHINE-027.md), [029](../decisions/AS-MACHINE-029.md).  
**Источник:** согласованные контракты AS-MACHINE-028 и Java-классы common/machine/redstone на `a63c6fb226973885fa8fe237a55a8c0c51d8a7ef`. Целевая интеграция с общим lifecycle описано в разделе интеграции генератора; алгоритмы пяти общих типов не меняются.

## Ответственность и состав

Машина, которая поддерживает редстоун, реализует RedstoneControllable и приватно владеет RedstoneController. Контроллер координирует единственный RedstoneControlComponent с актуальной готовностью и источником сигнала владельца. Enum задаёт правила, RedstoneControlSerializer сохраняет настройку. Общая BE/FE-база не владеет обязательным редстоун-контуром; эти компоненты подключает поддерживающая машина или соответствующий специализированный уровень, в том числе без FE. Пакет ru.greatdragonx.astralspace.common.machine.redstone. Нет отдельной обязательной фабрики, универсального менеджера, наследования от редстоун-базы или фиктивных компонентов у неподдерживающих машин.

## RedstoneControlMode

```java
public enum RedstoneControlMode {
    IGNORE, WHEN_POWERED, WHEN_UNPOWERED;
    public boolean allowsOperation(boolean hasSignal);
}
```

| Режим | Без сигнала | С сигналом |
|---|---|---|
| IGNORE | true | true |
| WHEN_POWERED | false | true |
| WHEN_UNPOWERED | true | false |

Enum не читает мир и не проверяет runtime или структуру. true означает разрешение со стороны редстоуна, не гарантию фактической работы.

## RedstoneControlComponent

```java
public final class RedstoneControlComponent {
    public RedstoneControlComponent(@NonNull Runnable onModeChanged);
    public @NonNull RedstoneControlMode getMode();
    public boolean changeMode(@NonNull RedstoneControlMode mode);
    public boolean allowsOperation(boolean hasSignal);
    public void restoreMode(@NonNull RedstoneControlMode mode);
}
```

- Конструктор принимает обязательный Runnable (null — NPE), сохраняет его, устанавливает IGNORE без вызова callback. Отдельный параметр начального режима отсутствует.
- getMode() читает ненулевой текущий режим без изменения или уведомления.
- changeMode() сначала отклоняет null (NPE). При том же режиме возвращает false без побочных эффектов; иначе записывает новый режим, вызывает onModeChanged.run() ровно один раз и при нормальном завершении возвращает true. Новый режим виден внутри callback. Исключение распространяется, записанный режим автоматически не откатывается. Runnable достаточен для одной настройки, адресный ID порта не требуется.
- allowsOperation() делегирует текущему enum, не хранит сигнал, не меняет режим и не уведомляет.
- restoreMode() отклоняет null и тихо присваивает режим, независимо от совпадения. Предназначен для восстановления до штатной работы, не для пользовательской смены.
- Состояния экземпляров независимы. Компонент не зависит от Level, BE, FE, топлива, рецептов, NBT или транзакций; последовательное использование владельцем, без гарантий потокобезопасности.

## RedstoneControllable

```java
public interface RedstoneControllable {
    @NonNull RedstoneControlMode getRedstoneControlMode();
    boolean changeRedstoneControlMode(@NonNull RedstoneControlMode mode);
    boolean hasRedstoneSignal();
    boolean isRedstoneBlockingOperation();
}
```

Общий публичный контракт поддерживающей машины. Не раскрывает mutable-компонент, контроллер, тихое restoreMode, setters сигнала или runtime. Машина делегирует эти четыре метода своему контроллеру. У неподдерживающей машины интерфейса нет.

## RedstoneController

```java
public final class RedstoneController {
    public RedstoneController(
        @NonNull BooleanSupplier runtimeReady,
        @NonNull BooleanSupplier signalSupplier,
        @NonNull Runnable onModeChanged
    );
    public @NonNull RedstoneControlMode getRedstoneControlMode();
    public boolean changeRedstoneControlMode(@NonNull RedstoneControlMode mode);
    public boolean hasRedstoneSignal();
    public boolean isRedstoneBlockingOperation();
    public void restoreMode(@NonNull RedstoneControlMode mode);
}
```

Три обязательные зависимости (null — NPE). Конструктор сохраняет suppliers и создаёт собственный RedstoneControlComponent с переданным callback. Не вызывает suppliers/callback и не обращается к миру. Поля final, отдельного runtime-флага, initialize/close, кэша сигнала, зависимости от Minecraft/FE или фабрики нет. Сам контроллер не реализует RedstoneControllable; интерфейс реализует владелец.

| Метод | Поведение |
|---|---|
| getRedstoneControlMode | Читает компонент без вызова suppliers, доступен при закрытом runtime |
| changeRedstoneControlMode | Сначала null-проверка; затем живой runtimeReady. При false возвращает false без изменения; иначе делегирует changeMode. Повторный режим при готовности также false |
| hasRedstoneSignal | При закрытом runtime false без signalSupplier, иначе актуальный signalSupplier.getAsBoolean() |
| isRedstoneBlockingOperation | Самостоятельно проверяет runtimeReady; при false возвращает false без чтения сигнала; при true возвращает !component.allowsOperation(signalSupplier.getAsBoolean()) |
| restoreMode | Проверяет null, делегирует тихое восстановление без suppliers/callback, независимо от runtime |

Исключения зависимостей не маскируются; при исключении callback уже записанный режим не откатывается. При готовом runtime запрос блокировки читает актуальный сигнал даже в IGNORE, а hasRedstoneSignal не зависит от текущего режима. Готовность не кэшируется и проверяется при каждом соответствующем вызове. false от isRedstoneBlockingOperation не является доказательством возможности работать, особенно при закрытом runtime. Отсутствие runtime не трактуется как отсутствие сигнала для вычисления разрешения.

## RedstoneControlSerializer

```java
public final class RedstoneControlSerializer {
    public static void save(@NonNull ValueOutput output, @NonNull RedstoneControlMode mode);
    public static @NonNull RedstoneControlMode load(@NonNull ValueInput input);
}
```

Статический final utility-класс с приватным конструктором. Владеет единственным корневым ключом redstone_control_mode, не сериализует машину или компонент целиком. save проверяет обязательные аргументы до записи и сохраняет mode.name() через putString, включая IGNORE. load проверяет input, читает input.getString(key), при пустом Optional возвращает IGNORE, иначе вызывает RedstoneControlMode.valueOf(value); IllegalArgumentException от неизвестного имени приводит к IGNORE. Нет trim, смены регистра, числового ordinal или поиска по другим секциям. Для неверного NBT-типа действует fallback IGNORE по контракту чтения строки. Сериализатор не изменяет контроллер и не выполняет callback. Точное делегирование владельца и сетевые границы — [persistence-and-networking.md](persistence-and-networking.md#редстоун-сохранение-и-сеть).

## Интеграция базового генератора

В целевой архитектуре генератор сохраняет свой RedstoneController и API RedstoneControllable. Передаваемый supplier this::isEnergyRuntimeReady теперь унаследован от общей FE-базы и учитывает открытие всей машины, серверный контекст и согласование поворота. Prepared недостаточно для операций редстоун-контроля, требующих runtimeReady. Чтение сохранённого режима и тихое восстановление остаются независимыми от OPEN. Не добавлять RedstoneRuntimeParticipant, отдельный lifecycle-флаг в контроллер или обязательную редстоун-логику в общие BE/FE-базы. См. [общий lifecycle](machine-lifecycle.md) и [FE prepared/ready](../resources/energy/energy-port-system.md#целевой-runtime-и-физические-привязки). Опциональность по ADR 028 и существующие алгоритмы сохраняются; изменение владельца FE-runtime ещё не реализовано.

**Реализованный контракт этапа 9 и сохраняемая композиция:** AbstractGeneratorBlockEntity implements RedstoneControllable, владеет private final RedstoneController redstoneController. Создаёт его с this::isEnergyRuntimeReady, this::readRedstoneSignal, this::setChanged. Четыре публичных final метода интерфейса делегируют контроллеру. Нет второго поля режима и доступа к mutable-компоненту.

```java
protected boolean readRedstoneSignal();
```

По умолчанию сигнал читается у собственной позиции через serverLevel.hasNeighborSignal(getBlockPos()); вне ServerLevel возвращается false. Наследник может определить иной источник. Контроллер не читает мир сам. Пользовательская смена режима при готовом runtime помечает BE изменённой только через callback фактического изменения; не требует повторного setChanged. Не запускает производство немедленно, не меняет бюджеты, режимы FE-портов и capabilities. Сигнал не вызывает callback.

isRedstoneBlockingOperation() проверяется после готовности структуры и места под полную порцию FE, до prepareProductionTick(). При запрете не вызываются prepare/Completion, нет расхода нового топлива и сокращения оплаченного цикла. Первый Push и внешний Pull накопленной FE остаются разрешены живой FE-политикой. Второй Push зависит от успешного производства и общего бюджета. Неготовность структуры независимо блокирует производство и FE-выдачу через соответствующие проверки. При открытом runtime пользователь может менять режим и при неготовой структуре. Детальный тик, API и lifecycle — [generator-system.md](../generators/generator-system.md).

При saveAdditional/loadAdditional владелец вызывает super, затем сохраняет режим через serializer.save(output, controller.getRedstoneControlMode()) и тихо восстанавливает controller.restoreMode(serializer.load(input)). Fallback IGNORE сознательно не fail-closed: повреждённая настройка может разрешить ранее запрещённую операцию. Сигнал, блокировка и runtime не сохраняются.

## Другие машины и мультиблоки

Владелец самостоятельно выбирает ограничиваемую операцию; управление выдачей Storage редстоуном не утверждено. Компонент структуры не зависит от редстоуна. У будущего мультиблока допускается источник у контроллера структуры либо выделенный управляющий порт; сигнал от произвольной части конструкции не входит в текущий контракт. Режим принадлежит основной BE, управляющий порт — только источник сигнала. Замена/разрушение порта не сбрасывает режим. Не форсировать загрузку удалённого источника и не читать отсутствующий блок. Обязательный недоступный управляющий порт препятствует готовности структуры. Boolean не различает недоступность и отсутствие сигнала, поэтому владелец проверяет обязательную доступность источника до работы. Топология, доставка событий, возможное третье состояние для необязательного источника и выбор источника конкретной машины отложены. См. [multiblock-system.md](multiblock-system.md).

GUI отображает подтверждённый сервером режим; закрытый клиентский runtime возвращает false для сигнала/блокировки и не отражает фактическое серверное состояние. Для индикатора нужна отдельная серверная проекция. Сервер проверяет право взаимодействия и актуальную BE, поддержку RedstoneControllable, валидность режима, затем применяет изменение. setChanged сам не синхронизирует GUI. В существующем Coal/Lava сетевой handler проверяет RedstoneConfigurableMenu и делегирует ему setRedstoneControlMode; меню вызывает прежний BE API. Существующий payload и проекция ContainerData описаны в [сохранении и сети](persistence-and-networking.md#реализованный-сетевой-контур-coallava). Подключение нового RedstoneControllable, оптимизация обновлений и дополнительные сетевые гарантии не считаются завершённой интеграцией.

## Проверки и границы

По ранее подтверждённым разработчиком результатам: RedstoneControlComponentTest 17/17, RedstoneControllerTest 52/52, RedstoneControlSerializerTest 37/37; всего 106/106 исполнений, включая параметризованные. Сверено наличие 17 обычных тестовых методов компонента, 8 обычных и 10 параметризованных методов контроллера, 6 обычных и 6 параметризованных методов сериализатора. Число объявлений методов не равно числу исполнений; новый запуск не проводился. Матрица — [test-matrix.md](../test-matrix.md).

G60–G67 подтверждают все шесть комбинаций режима/сигнала с реальным редстоун-блоком, независимость Push/Pull от запрета производства, актуальность сигнала, смену/повтор режима и восстановление новой BE. G80/G86 подтверждают разделение структуры и редстоун-контроля в тестовом генераторе. Реальные управляющие хэтчи, физическая выгрузка, клиентская серверная проекция сигнала, GUI/сеть, правила иных машин и миграция конкретных Coal/Lava требуют отдельных регрессий.
