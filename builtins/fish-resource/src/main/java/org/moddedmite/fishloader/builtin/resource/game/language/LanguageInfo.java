package org.moddedmite.fishloader.builtin.resource.game.language;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record LanguageInfo(String region, String name, boolean bidirectional) {
    private static final Codec<String> NON_EMPTY_STRING = Codec.STRING
            .validate(value -> value.isEmpty() ? DataResult.error(() -> "Expected non-empty string") : DataResult.success(value));
    public static final Codec<LanguageInfo> CODEC = RecordCodecBuilder.create(
            i -> i.group(
                    NON_EMPTY_STRING.fieldOf("region").forGetter(LanguageInfo::region),
                    NON_EMPTY_STRING.fieldOf("name").forGetter(LanguageInfo::name),
                    Codec.BOOL.optionalFieldOf("bidirectional", false).forGetter(LanguageInfo::bidirectional)
            ).apply(i, LanguageInfo::new)
    );
}
