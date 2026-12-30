package net.minecraft.world.level.storage.loot.predicates;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryFileCodec;
import java.util.function.Predicate;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootContextUser;
import net.minecraft.world.level.storage.loot.LootRegistries;

public interface LootItemCondition extends LootContextUser, Predicate<LootContext> {
    Codec<LootItemCondition> DIRECT_CODEC = Codec.lazyInitialized(() ->
            LootRegistries.CONDITION_TYPE.byNameCodec().dispatch("condition", LootItemCondition::getType, LootItemConditionType::codec));

    Codec<Holder<LootItemCondition>> CODEC = RegistryFileCodec.create(Registries.PREDICATE, DIRECT_CODEC, true);
    Codec<List<LootItemCondition>> LIST_CODEC = DIRECT_CODEC.listOf();

    LootItemConditionType getType();

    @FunctionalInterface
    interface Builder {
        LootItemCondition build();

        default Builder invert() { return InvertedLootItemCondition.invert(this); }
        default AnyOfCondition.Builder or(Builder other) { return AnyOfCondition.anyOf(this, other); }
        default AllOfCondition.Builder and(Builder other) { return AllOfCondition.allOf(this, other); }
    }
}
