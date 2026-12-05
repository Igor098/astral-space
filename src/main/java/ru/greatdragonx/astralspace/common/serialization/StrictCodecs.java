package ru.greatdragonx.astralspace.common.serialization;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

/**
 * Предоставляет обёртки для строгого
 * декодирования данных.
 *
 * <p>Позволяет исключать применение частично
 * декодированных значений, сохраняя исходные
 * правила сериализации переданных кодеков.</p>
 *
 * <p>Не зависит от формата хранения данных,
 * контекста реестров или конкретных ресурсов
 * Minecraft.</p>
 */
public final class StrictCodecs {
    private StrictCodecs() {}

    /**
     * Создаёт обёртку над кодеком, отклоняющую
     * частичные результаты декодирования.
     *
     * <p>Полностью успешный результат декодирования
     * возвращается без изменений.</p>
     *
     * <p>При ошибке декодирования возвращается ошибка
     * без частичного результата с сохранением
     * исходного сообщения и lifecycle.</p>
     *
     * <p>Результаты кодирования возвращаются
     * без изменений, включая ошибки и частичные
     * результаты.</p>
     *
     * <p>Метод не изменяет исходный кодек
     * и не выполняет логирование.</p>
     *
     * @param codec исходный кодек
     * @param <A>   тип сериализуемого значения
     * @return кодек, отклоняющий частичные
     * результаты декодирования
     * @throws NullPointerException если codec
     *                              равен {@code null}
     */
    public static <A> @NonNull Codec<A> rejectPartial(
        @NonNull Codec<A> codec
    )
    {
        Objects.requireNonNull(codec, "codec cannot be null");

        return codec.mapResult(new Codec.ResultFunction<>() {
            @Override
            public <T> DataResult<Pair<A, T>> apply(
                DynamicOps<T> ops,
                T input,
                DataResult<Pair<A, T>> result
            )
            {
                if (result.isError()) {
                    return DataResult.error(
                        result.error().orElseThrow()::message,
                        result.lifecycle()
                    );
                }

                return result;
            }

            @Override
            public <T> DataResult<T> coApply(
                DynamicOps<T> ops,
                A input,
                DataResult<T> result
            )
            {
                return result;
            }
        });
    }
}
