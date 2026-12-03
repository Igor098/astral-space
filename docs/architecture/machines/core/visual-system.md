# Динамическая визуализация машин

**Статус:** реализована в Lava Generator Mk I в `main` (PR #3, `3216128`); миграция Coal и расширение общих визуальных компонентов впереди.  
**Платформа:** Minecraft 1.21.11, NeoForge 21.11.45, Java 21.  
**Связанные решения:** [AS-MACHINE-021](../decisions/AS-MACHINE-021.md), [AS-MACHINE-022](../decisions/AS-MACHINE-022.md).  
**Источники:** уточнение разработчика о ходе разработки и опубликованные Java-исходники, сверенные на `f0a9e27475943398dec30b7da855a8e5a849ec21`. Реализация Lava отделена от согласованных границ целевой миграции Coal; новый универсальный API не утверждается.

## Назначение

Динамическая визуализация разработана непосредственно при добавлении Lava Generator Mk I. Lava — действующий эталон интеграции для последующих механизмов.

Цель: отображать серверную конфигурацию машины набором заранее запечённых статических частей без дополнительных флагов режимов в BlockState и без покадровой пересборки корпуса.

## Реализованные компоненты

| Компонент | Ответственность |
|---|---|
| LavaGeneratorBlock | BlockState содержит горизонтальный FACING, не режимы портов |
| LavaGeneratorBlockEntity | Серверные режимы FE/Fluid, состояние фронта, клиентская проекция ModelData |
| VisualPortId / VisualPortType / VisualPort | Идентичность, тип и локальная MachineSide визуального порта |
| PortLayout / PortLayoutPreset / PortPlacement | Расчёт визуального размещения на одной стороне |
| LavaGeneratorModelDataReader | Чтение фронтального состояния и списка визуальных портов из ModelData |
| LavaGeneratorBlockStateModel | Выбор запечённых частей и ключ геометрии |
| LavaGeneratorBlockStateModel.Unbaked | Codec, зависимости, запекание корпуса, фронта и вариантов портов |

Исходники общих классов находятся в `common/machine/visual/` и `common/machine/visual/layout/`; классы Lava — в `modules/energy/` (включая `client/model/`).

## Серверное состояние и клиентская проекция

- EnergyPortConfiguration и FluidPortConfiguration — источник режимов, а не визуальная модель. createVisualPortsSnapshot() формирует неизменяемый список VisualPort для объявленных портов, у которых режим не DISABLED. Идентификаторы имеют префиксы `energy.` и `fluid.` соответственно. Это отображение настроек, не доказательство доступности capability.
- getModelData() возвращает FRONT_STATE (OFF, RUNNING, LOW_LAVA) и VISUAL_PORTS (список VisualPort).
- VisualPort — неизменяемый record (id, type, side); обязательные аргументы не null. В нём нет режима, физической доступности, смещения или масштаба. VisualPortType содержит ENERGY, FLUID, ITEM, GAS, но Lava запекает только ENERGY и FLUID.
- getUpdateTag() использует saveWithoutMetadata(registries); getUpdatePacket() — ClientboundBlockEntityDataPacket.create(this). Состояние фронта и настройки портов восстанавливаются штатной сериализацией BE.
- onDataPacket() сравнивает набор VisualPort и состояние фронта до и после super.onDataPacket(). При изменении вызывает requestModelDataUpdate() и клиентский sendBlockUpdated с Block.UPDATE_CLIENTS. handleUpdateTag() после восстановления вызывает requestModelDataUpdate().
- LavaGeneratorModelDataReader читает свойства из level.getModelData(pos); при отсутствии FRONT_STATE использует OFF, при отсутствии VISUAL_PORTS — пустой список.

Никакая клиентская модель не предоставляет права передачи ресурса. Сетевой и NBT-контракт описан отдельно в [persistence-and-networking.md](persistence-and-networking.md).

## Размещение и запекание

PortLayout.arrange() работает с портами одной логической стороны и уникальными ID, не обращается к миру. Поддержаны текущие шаблоны:

| Число портов | Размещение |
|---|---|
| 0 | Пустой список |
| 1 | Центр: offsetU=0, offsetV=0, scale=1 |
| 2 | Вертикально: offsetU=0, offsetV=+0.1375/-0.1375, scale=0.6 |

Два порта сортируются по естественному порядку VisualPortType, затем по строке ID; первый сверху, второй снизу. Результат неизменяемый, входной список не изменяется. Null списка/элемента — NPE, разные стороны или повтор ID — IAE, корректный список из более двух портов — UnsupportedOperationException. supportedPresets() возвращает центральный, верхний, нижний шаблоны. Эти пределы относятся к текущему алгоритму визуального размещения, а не к ресурсной топологии или сечению транспортной клетки.

LavaGeneratorBlockStateModel реализует DynamicBlockStateModel. collectParts() добавляет корпус, одну фронтальную часть, затем запечённые варианты портов, рассчитанные по сторонам через PortLayout. GeometryKey учитывает модель, BlockState, frontState и неизменяемый набор активных PortModelKey (тип, сторона, offsetU, offsetV, scale). particleIcon() берётся от корпуса.

Unbaked реализует CustomUnbakedBlockStateModel, ID `astralspace:lava_generator_dynamic`. Codec описывает body, front_off, front_running, front_low_lava, energy_port, fluid_port, rotation_y. resolveDependencies() объявляет все модели; bake() использует SimpleModelWrapper. Порты ENERGY/FLUID запекаются для пяти сторон кроме FRONT по каждому поддерживаемому шаблону. ModelState ориентации корпуса сочетается с локальным поворотом, смещением и масштабом порта через ComposedModelState. Это позволяет выбирать уже запечённую геометрию вместо её повторного построения каждый кадр.

## Границы и дальнейшая интеграция

Coal пока использует пять BlockState.OUTPUT_* и multipart. Целевой контракт: Lava — эталон GUI, сети, клиентской синхронизации и динамической модели. Energy и Item отображаются независимо; источник режимов — серверная BE-конфигурация, не BlockState и не ModelData. Сохранить FACING и отделить канал меню ContainerData от клиентской проекции наблюдающих блок игроков. Формат front_state и ModelData согласованы в спецификации Coal; точные ресурсы и визуальные области при реализации. Не навязывать модели и GUI общей FE-базе. 3D-превью остаётся обычной вращаемой моделью с подсветкой стороны, режимы показываются GuiSideConfigTab. MachinePreviewRenderState/Renderer не расширять для ModelData; последний null в Lava createPreviewState относится к selectedSide. Динамическая проекция мира не является требованием к превью. Удалять старые свойства, multipart и прежние GUI/портовые классы только после переноса обязанностей и проверки зависимостей. Полный контракт и открытые вопросы — [контракт Coal](../generators/coal-generator-mk1.md#сохранение-gui-сеть-и-визуализация). Реальные текстуры, модели и GUI-ресурсы этой документационной интеграцией не меняются.

Сохраняются принципы статического корпуса, модульных вставок, оформления отсутствующего порта и возможности отдельного анимированного renderer для действительно движущихся деталей. BlockEntityRenderer — возможный вариант, не утверждённый универсальный контракт.

Расширение размещения, геометрия предметных/газовых портов, именованные области всех машин, физическая стыковка и анимации остаются открытыми. Составные коммуникации описывает [conduit-system.md](../connections/conduit-system.md). Порядок реализации — [implementation-plan.md](../implementation-plan.md); регрессии — [test-matrix.md](../test-matrix.md).

## Границы проверок

Наличие реализации в main подтверждено исходниками. В репозитории есть PortLayoutTest и PortPlacementTest, а также GameTest Lava Generator; это не подтверждает прохождение всех клиентских E2E-сценариев. Отдельно проверять комбинации разъёмов, фронтальные состояния, четыре FACING, обновление модели, отсутствие щелей, перезаход/чанки, два клиента, F3+A/F3+T и производительность. Новый прогон тестов при реорганизации не выполнялся.
