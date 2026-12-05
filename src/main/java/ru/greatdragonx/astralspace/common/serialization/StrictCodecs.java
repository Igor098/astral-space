package ru.greatdragonx.astralspace.common.serialization;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.jspecify.annotations.NonNull;

import java.util.Objects;

public final class StrictCodecs {
    private StrictCodecs() {}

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
