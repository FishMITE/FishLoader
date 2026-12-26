package net.neoforged.neoforge.common.conditions;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;

import java.util.Objects;

public record RegisteredCondition<T>(ResourceKey<T> registryKey) implements ICondition {
    public static final MapCodec<RegisteredCondition<?>> CODEC = Codec.mapPair(
            NeoForgeConditions.NAME.optionalFieldOf("registry", NeoForgeConditions.ITEM),
            NeoForgeConditions.NAME.fieldOf("value")
    ).xmap(pair -> new RegisteredCondition<>(ResourceKey.create(ResourceKey.createRegistryKey(pair.getFirst()), pair.getSecond())),
            condition -> Pair.of(condition.registryKey.registry(), condition.registryKey.identifier()));

    public RegisteredCondition { Objects.requireNonNull(registryKey); }

    @Override public boolean test(IContext context) {
        return context.registries().lookupRegistry(registryKey.registryKey())
                .flatMap(registry -> registry.getHolder(registryKey)).map(Holder::isBound).orElse(false);
    }

    @Override public MapCodec<RegisteredCondition<?>> codec() { return CODEC; }
}
