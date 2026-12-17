package ru.greatdragonx.astralspace.modules.energy.blocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlockEntities;
import ru.greatdragonx.astralspace.modules.energy.EnergyBlockTypes;
import ru.greatdragonx.astralspace.modules.energy.blockentities.CoalGeneratorBlockEntity;

/**
 * Блок угольного генератора Mk I.
 *
 * <p>Определяет горизонтальную ориентацию блока,
 * создание блок-сущности, открытие меню
 * и подключение серверного тикера.</p>
 *
 * <p>Конфигурация ресурсных портов и рабочее
 * состояние принадлежат блок-сущности
 * и не представлены в BlockState.</p>
 *
 * @see CoalGeneratorBlockEntity
 */
public class CoalGeneratorBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    public CoalGeneratorBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public @NonNull CoalGeneratorBlockEntity newBlockEntity(
        @NonNull BlockPos pos,
        @NonNull BlockState state
    )
    {
        return new CoalGeneratorBlockEntity(pos, state);
    }

    @Override
    protected @NonNull MapCodec<? extends BaseEntityBlock> codec() {
        return EnergyBlockTypes.COAL_GENERATOR.get();
    }

    @Override
    protected @NonNull InteractionResult useWithoutItem(
        @NonNull BlockState state,
        @NonNull Level level,
        @NonNull BlockPos pos,
        @NonNull Player player,
        @NonNull BlockHitResult hitResult
    )
    {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof CoalGeneratorBlockEntity entity) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.openMenu(entity);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.SUCCESS;
        }

        return InteractionResult.PASS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.@NonNull Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(@NonNull BlockPlaceContext context) {
        return this.defaultBlockState().setValue(
            FACING,
            context.getHorizontalDirection().getOpposite()
        );
    }

    @Override
    protected @NonNull BlockState rotate(@NonNull BlockState state, @NonNull Rotation rotation)
    {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected @NonNull BlockState mirror(@NonNull BlockState state, @NonNull Mirror mirror)
    {
        return this.rotate(state, mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
        @NonNull Level level,
        @NonNull BlockState state,
        @NonNull BlockEntityType<T> blockEntityType
    )
    {
        if (level.isClientSide()) return null;

        return CoalGeneratorBlock.createTickerHelper(
            blockEntityType,
            EnergyBlockEntities.COAL_GENERATOR_BLOCK_ENTITY.get(),
            CoalGeneratorBlockEntity::serverTick
        );
    }
}
