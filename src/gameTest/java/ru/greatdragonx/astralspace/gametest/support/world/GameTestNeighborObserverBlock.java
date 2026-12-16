package ru.greatdragonx.astralspace.gametest.support.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import ru.greatdragonx.astralspace.gametest.AstralSpaceGameTestMod;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Тестовый блок для наблюдения за штатными уведомлениями соседей.
 * Фильтрация источников принадлежит конкретному тестовому сценарию.
 * Callback хранится в экземпляре BE и не сохраняется в NBT.
 */
public final class GameTestNeighborObserverBlock extends Block implements EntityBlock {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(
        Registries.BLOCK_ENTITY_TYPE,
        AstralSpaceGameTestMod.MOD_ID
    );
    private static final DeferredBlock<GameTestNeighborObserverBlock> BLOCK = BLOCKS.registerBlock(
        "runtime_neighbor_observer",
        GameTestNeighborObserverBlock::new,
        () -> BlockBehaviour.Properties.of().destroyTime(2.0f)
    );
    private static final Supplier<BlockEntityType<NeighborObserver>> TYPE = TYPES.register(
        "runtime_neighbor_observer_entity",
        () -> new BlockEntityType<>(NeighborObserver::new, false, BLOCK.get())
    );

    private GameTestNeighborObserverBlock(Properties properties) {super(properties);}

    public static void register(@NonNull IEventBus bus) {
        BLOCKS.register(bus);
        TYPES.register(bus);
    }

    public static NeighborObserver place(@NonNull GameTestHelper h, @NonNull BlockPos pos) {
        h.setBlock(pos, BLOCK.get().defaultBlockState());
        return h.getBlockEntity(pos, NeighborObserver.class);
    }

    @Override
    public @NonNull BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state) {
        return new NeighborObserver(pos, state);
    }

    @Override
    protected void neighborChanged(
        @NonNull BlockState state,
        @NonNull Level level,
        @NonNull BlockPos pos,
        @NonNull Block neighborBlock,
        @Nullable Orientation orientation,
        boolean movedByPiston
    )
    {
        if (level.getBlockEntity(pos) instanceof NeighborObserver observer) {
            observer.action.accept(neighborBlock);
        }
    }

    public static final class NeighborObserver extends BlockEntity {
        private Consumer<Block> action = source -> {};

        private NeighborObserver(BlockPos pos, BlockState state) {
            super(TYPE.get(), pos, state);
        }

        public void observe(@NonNull Consumer<Block> action) {
            this.action = Objects.requireNonNull(action, "action cannot be null");
        }

        public void disarm() {this.action = source -> {};}
    }
}
