package ru.greatdragonx.astralspace.client.model.machine;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import org.jspecify.annotations.NonNull;
import ru.greatdragonx.astralspace.AstralSpace;

/**
 * Регистрация общих клиентских моделей
 * механизмов Astral Space.
 *
 * @see MachineBlockStateModel
 */
@EventBusSubscriber(modid = AstralSpace.MOD_ID, value = Dist.CLIENT)
public final class MachineModelRegistration {
    private MachineModelRegistration() {}
    
    /**
     * Регистрирует загрузчик общей
     * динамической модели механизма.
     *
     * @param event событие регистрации
     *              моделей состояний блоков
     */
    @SubscribeEvent
    public static void register(
        @NonNull RegisterBlockStateModels event
    )
    {
        event.registerModel(
            MachineBlockStateModel.Unbaked.ID,
            MachineBlockStateModel.Unbaked.CODEC
        );
    }
}
