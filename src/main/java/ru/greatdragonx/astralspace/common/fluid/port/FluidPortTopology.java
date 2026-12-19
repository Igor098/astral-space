package ru.greatdragonx.astralspace.common.fluid.port;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.common.machine.WorldPortPoint;

import java.util.*;

/**
 * Представляет неизменяемую физическую топологию
 * жидкостных портов механизма.
 *
 * <p>Топология определяет соответствие логических
 * идентификаторов жидкостных портов их локальным
 * физическим точкам подключения.</p>
 *
 * <p>Локальные точки задаются для исходной
 * ориентации механизма NORTH и преобразуются
 * в мировые координаты с учётом опорной позиции
 * и текущей горизонтальной ориентации механизма.</p>
 *
 * <p>Каждый логический идентификатор и каждая пара
 * локального смещения и внешней грани должны быть
 * уникальными в пределах жидкостной топологии.</p>
 *
 * <p>Совпадение физических точек жидкостных портов
 * с точками портов других ресурсных подсистем
 * допускается.</p>
 *
 * <p>Топология отвечает исключительно за геометрическое
 * размещение портов и не зависит от их режимов,
 * доступности, маршрутизации, содержимого хранилища
 * и состояния runtime.</p>
 *
 * @param points упорядоченный список локальных
 *               физических точек жидкостных портов
 * @see FluidPortPoint
 * @see WorldPortPoint
 */
public record FluidPortTopology(
    @NonNull List<FluidPortPoint> points
)
{
    /**
     * Создаёт проверенную неизменяемую топологию
     * жидкостных портов механизма.
     *
     * <p>Переданный список точек защитно копируется
     * с сохранением порядка объявления.</p>
     *
     * <p>Проверяется уникальность логических
     * идентификаторов портов и физических точек,
     * определяемых парой локального смещения
     * и внешней грани.</p>
     *
     * <p>Несколько портов могут находиться на одном
     * локальном смещении при условии использования
     * разных внешних граней.</p>
     *
     * <p>Пустая топология допускается.</p>
     *
     * @throws NullPointerException     если список точек
     *                                  или любой его элемент
     *                                  равен {@code null}
     * @throws IllegalArgumentException если обнаружен повторяющийся
     *                                  идентификатор порта
     *                                  или физическая точка
     */
    public FluidPortTopology {
        points = List.copyOf(Objects.requireNonNull(points, "points cannot be null"));

        Set<FluidPortId> knownPorts = new HashSet<>();
        Map<BlockPos, Set<Direction>> occupiedFaces = new HashMap<>();

        for (FluidPortPoint point : points) {
            if (!knownPorts.add(point.portId())) {
                throw new IllegalArgumentException("Duplicate fluid port ID: " +
                    point.portId().value());
            }

            BlockPos offset = point.localOffset();
            Set<Direction> faces = occupiedFaces.computeIfAbsent(
                offset,
                ignored -> EnumSet.noneOf(Direction.class)
            );

            if (!faces.add(point.localOutwardFace())) {
                throw new IllegalArgumentException("Duplicate physical fluid port point: offset=" +
                    offset +
                    ", face=" +
                    point.localOutwardFace() +
                    ", portId=" +
                    point.portId().value());
            }
        }
    }

    /**
     * Возвращает логические идентификаторы всех
     * жидкостных портов, представленных топологией.
     *
     * <p>Порядок идентификаторов соответствует
     * порядку объявления физических точек.</p>
     *
     * <p>Результирующий список является неизменяемым.</p>
     *
     * @return неизменяемый список логических
     * идентификаторов жидкостных портов
     */
    public @NonNull @Unmodifiable List<FluidPortId> portIds() {
        return this.points.stream().map(FluidPortPoint::portId).toList();
    }

    /**
     * Определяет мировую физическую точку
     * жидкостного порта по его логическому
     * идентификатору.
     *
     * <p>Локальное смещение и направление внешней
     * грани преобразуются с учётом переданной
     * горизонтальной ориентации механизма.</p>
     *
     * <p>Мировая позиция вычисляется относительно
     * опорной позиции механизма и соответствует
     * блоку, на котором расположен порт,
     * а не соседнему блоку.</p>
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * <p>Все обязательные аргументы проверяются
     * до поиска, в том числе при пустой топологии.</p>
     *
     * @param portId идентификатор жидкостного порта
     * @param origin опорная мировая позиция механизма
     * @param facing горизонтальная ориентация механизма
     * @return мировая физическая точка порта либо
     * {@link Optional#empty()}, если порт
     * отсутствует в топологии
     * @throws NullPointerException     если любой обязательный
     *                                  аргумент равен {@code null}
     * @throws IllegalArgumentException если facing
     *                                  является вертикальным
     */
    public @NonNull Optional<WorldPortPoint> resolvePort(
        @NonNull FluidPortId portId,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    )
    {
        Objects.requireNonNull(portId, "portId cannot be null");
        Objects.requireNonNull(origin, "origin cannot be null");
        validateFacing(facing);

        return this.points.stream().filter(point -> point.portId().equals(portId)).findFirst().map(
            point -> toWorldPoint(point, origin, facing));
    }

    /**
     * Определяет логический идентификатор жидкостного
     * порта по мировой позиции и направлению
     * внешней грани.
     *
     * <p>Локальные физические точки преобразуются
     * в мировые координаты с учётом опорной позиции
     * и горизонтальной ориентации механизма.</p>
     *
     * <p>Порт считается найденным только при точном
     * совпадении мировой позиции и направления
     * внешней грани.</p>
     *
     * <p>Текущий режим и доступность порта
     * не учитываются.</p>
     *
     * <p>Все обязательные аргументы проверяются
     * до поиска, в том числе при пустой топологии.</p>
     *
     * @param worldPos    мировая позиция блока порта
     * @param outwardFace направление внешней грани
     * @param origin      опорная мировая позиция механизма
     * @param facing      горизонтальная ориентация механизма
     * @return логический идентификатор найденного порта
     * либо {@link Optional#empty()}, если соответствующая
     * физическая точка отсутствует
     * @throws NullPointerException     если любой обязательный
     *                                  аргумент равен {@code null}
     * @throws IllegalArgumentException если facing
     *                                  является вертикальным
     */
    public @NonNull Optional<FluidPortId> findPort(
        @NonNull BlockPos worldPos,
        @NonNull Direction outwardFace,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    )
    {
        Objects.requireNonNull(worldPos, "worldPos cannot be null");
        Objects.requireNonNull(outwardFace, "outwardFace cannot be null");
        Objects.requireNonNull(origin, "origin cannot be null");
        validateFacing(facing);

        return this.points.stream().filter(point -> {
            WorldPortPoint worldPortPoint = toWorldPoint(point, origin, facing);

            return worldPortPoint.worldPos().equals(worldPos) &&
                worldPortPoint.outwardFace() == outwardFace;
        }).map(FluidPortPoint::portId).findFirst();
    }

    /**
     * Проверяет допустимость горизонтальной
     * ориентации механизма.
     *
     * @param facing проверяемая ориентация
     * @throws NullPointerException     если facing
     *                                  равен {@code null}
     * @throws IllegalArgumentException если facing
     *                                  является вертикальным
     */
    private static void validateFacing(
        @NonNull Direction facing
    )
    {
        Objects.requireNonNull(facing, "facing cannot be null");
        if (!facing.getAxis().isHorizontal()) {
            throw new IllegalArgumentException("Facing direction must be horizontal: " + facing);
        }
    }

    /**
     * Поворачивает локальное смещение из исходной
     * ориентации NORTH в указанную ориентацию.
     *
     * <p>Поворот выполняется вокруг вертикальной
     * оси Y. Вертикальная координата не изменяется.</p>
     *
     * @param localOffset исходное локальное смещение
     * @param facing      результирующая ориентация механизма
     * @return неизменяемое повёрнутое смещение
     */
    private static @NonNull BlockPos rotateOffset(
        @NonNull BlockPos localOffset,
        @NonNull Direction facing
    )
    {
        Objects.requireNonNull(localOffset, "localOffset cannot be null");
        validateFacing(facing);

        int x = localOffset.getX();
        int y = localOffset.getY();
        int z = localOffset.getZ();

        return switch (facing) {
            case NORTH -> new BlockPos(x, y, z);
            case EAST -> new BlockPos(-z, y, x);
            case SOUTH -> new BlockPos(-x, y, -z);
            case WEST -> new BlockPos(z, y, -x);
            case UP, DOWN -> throw new IllegalArgumentException(
                "Facing direction must be horizontal: " + facing);
        };
    }

    /**
     * Поворачивает локальную внешнюю грань
     * в соответствии с ориентацией механизма.
     *
     * <p>Вертикальные направления UP и DOWN
     * остаются неизменными.</p>
     *
     * @param localOutwardFace исходная внешняя грань
     * @param facing           результирующая ориентация механизма
     * @return повёрнутая внешняя грань
     */
    private static @NonNull Direction rotateFace(
        @NonNull Direction localOutwardFace,
        @NonNull Direction facing
    )
    {
        Objects.requireNonNull(localOutwardFace, "localOutwardFace cannot be null");
        validateFacing(facing);

        if (localOutwardFace.getAxis().isVertical()) {
            return localOutwardFace;
        }

        return switch (facing) {
            case NORTH -> localOutwardFace;
            case SOUTH -> localOutwardFace.getOpposite();
            case EAST -> localOutwardFace.getClockWise();
            case WEST -> localOutwardFace.getCounterClockWise();
            case UP, DOWN -> throw new IllegalArgumentException(
                "Facing direction must be horizontal: " + facing);
        };
    }

    /**
     * Преобразует локальную физическую точку
     * в мировую систему координат.
     *
     * @param point  локальная физическая точка
     * @param origin опорная мировая позиция механизма
     * @param facing горизонтальная ориентация механизма
     * @return мировая физическая точка подключения
     */
    private static @NonNull WorldPortPoint toWorldPoint(
        @NonNull FluidPortPoint point,
        @NonNull BlockPos origin,
        @NonNull Direction facing
    )
    {
        BlockPos rotatedOffset = rotateOffset(point.localOffset(), facing);
        BlockPos worldPos = origin.offset(rotatedOffset);
        Direction outwardFace = rotateFace(point.localOutwardFace(), facing);

        return new WorldPortPoint(worldPos, outwardFace);
    }
}
