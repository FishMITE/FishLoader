package net.minecraft.commands.suggestions;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.codec.StreamCodec;

public non-sealed interface SerializableCustomSuggestion extends CustomSuggestion {
    Type<? extends SerializableCustomSuggestion> type();

    @Override
    default SerializableCustomSuggestion serializable() {
        return this;
    }

    static <S extends SerializableCustomSuggestion> Type<S> singletonType(S instance) {
        return new Type<>(MapCodec.unit(instance), StreamCodec.ofIO((out, value) -> {}, in -> instance));
    }

    record Type<S extends SerializableCustomSuggestion>(MapCodec<S> codec, StreamCodec<StreamCodec.IO, S> streamCodec) {}
}
