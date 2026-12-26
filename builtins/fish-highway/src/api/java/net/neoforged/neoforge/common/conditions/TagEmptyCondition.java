package net.neoforged.neoforge.common.conditions;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.Objects;

public record TagEmptyCondition<T>(TagKey<T> tag) implements ICondition {
    public static final MapCodec<TagEmptyCondition<?>> CODEC = Codec.mapPair(
            NeoForgeConditions.NAME.optionalFieldOf("registry", NeoForgeConditions.ITEM),
            NeoForgeConditions.NAME.fieldOf("tag")
    ).xmap(pair -> new TagEmptyCondition<>(TagKey.create(ResourceKey.createRegistryKey(pair.getFirst()), pair.getSecond())),
            condition -> Pair.of(condition.tag.registry().identifier(), condition.tag.identifier()));

    public TagEmptyCondition { Objects.requireNonNull(tag); }

    @Override public boolean test(IContext context) { return context.getTag(tag).isEmpty(); }
    @Override public MapCodec<TagEmptyCondition<?>> codec() { return CODEC; }
}
