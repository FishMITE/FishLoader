package net.minecraft.world.level.storage.loot.predicates;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.Block;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;

public record LootItemBlockStatePropertyCondition(
        Identifier block, Optional<StatePropertiesPredicate> properties
) implements LootItemCondition {
    public static final MapCodec<LootItemBlockStatePropertyCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("block").forGetter(LootItemBlockStatePropertyCondition::block),
            StatePropertiesPredicate.CODEC.optionalFieldOf("properties").forGetter(LootItemBlockStatePropertyCondition::properties)
    ).apply(i, LootItemBlockStatePropertyCondition::new));

    public static Builder hasBlockStateProperties(Object block) {
        return new Builder(resolveId(block));
    }

    private static Identifier resolveId(Object block) {
        if (block instanceof Identifier id) return id;
        if (block instanceof net.minecraft.resources.ResourceKey<?> key) return key.identifier();
        if (block instanceof net.minecraft.core.Holder<?> holder) return holder.unwrapKey().orElseThrow().identifier();
        if (block instanceof java.util.function.Supplier<?> sup) return resolveId(sup.get());
        return Runtime.blockId(block);
    }

    @Override
    public boolean test(LootContext context) {
        var state = context.getOptionalParameter(LootContextParams.BLOCK_STATE);
        if (state == null || state.isAir()) return false;
        if (!block.equals(state.identifier())) return false;
        return properties.isEmpty() || properties.get().matches(state);
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.BLOCK_STATE); }
    @Override public LootItemConditionType getType() { return LootRegistries.BLOCK_STATE_PROPERTY; }

    public static final class Builder implements LootItemCondition.Builder {
        private final Identifier block;
        private Optional<StatePropertiesPredicate> properties = Optional.empty();
        Builder(Identifier block) { this.block = block; }
        public Builder setProperties(StatePropertiesPredicate.Builder builder) {
            this.properties = builder.build();
            return this;
        }
        @Override public LootItemCondition build() {
            return new LootItemBlockStatePropertyCondition(block, properties);
        }
    }

    private static final class Runtime {
        static Identifier blockId(Object obj) {
            if (obj instanceof Block b) return BuiltInRegistries.BLOCK.getKey(b);
            throw new IllegalArgumentException("Unsupported block reference: " + obj);
        }
    }
}
