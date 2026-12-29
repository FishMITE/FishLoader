package net.minecraft.advancements.criterion;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

public record TagPredicate<T>(TagKey<T> tag, boolean expected) {
    public static <T> Codec<TagPredicate<T>> codec(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> registry) {
        return com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("id").xmap(id -> TagKey.create(registry, id), TagKey::identifier).forGetter(TagPredicate::tag),
                Codec.BOOL.fieldOf("expected").forGetter(TagPredicate::expected)
        ).apply(i, TagPredicate::new));
    }

    public static <T> TagPredicate<T> is(TagKey<T> tag) { return new TagPredicate<>(tag, true); }
    public static <T> TagPredicate<T> isNot(TagKey<T> tag) { return new TagPredicate<>(tag, false); }
}
