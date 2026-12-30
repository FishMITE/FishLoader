package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootEnchantments;

/** Full 26.4 enchanted_count_increase (replaces legacy looting_enchant). */
public final class EnchantedCountIncreaseFunction extends LootItemConditionalFunction {
    public static final int NO_LIMIT = 0;

    public static final MapCodec<EnchantedCountIncreaseFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("enchantment").forGetter(f -> f.enchantment),
            NumberProviders.CODEC.fieldOf("count").forGetter(f -> f.value),
            Codec.INT.optionalFieldOf("limit", NO_LIMIT).forGetter(f -> f.limit)
    )).apply(i, EnchantedCountIncreaseFunction::new));

    private final Identifier enchantment;
    private final NumberProvider value;
    private final int limit;

    private EnchantedCountIncreaseFunction(List<LootItemCondition> conditions, Identifier enchantment,
                                           NumberProvider value, int limit) {
        super(conditions);
        this.enchantment = enchantment;
        this.value = value;
        this.limit = limit;
    }

    public static Builder lootingMultiplier(NumberProvider count) {
        return new Builder(Identifier.withDefaultNamespace("looting"), count);
    }

    public static final class Builder extends LootItemConditionalFunction.Builder<Builder> {
        private final Identifier enchantment;
        private final NumberProvider count;
        private int limit = NO_LIMIT;

        public Builder(Identifier enchantment, NumberProvider count) {
            this.enchantment = enchantment;
            this.count = count;
        }
        public Builder setLimit(int limit) { this.limit = limit; return this; }
        @Override protected Builder getThis() { return this; }
        @Override public LootItemFunction build() {
            return new EnchantedCountIncreaseFunction(getConditions(), enchantment, count, limit);
        }
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        int level = LootEnchantments.entityKillLevel(context, enchantment);
        if (level == 0) return stack;
        float added = level * value.getFloat(context);
        stack.stackSize += Math.round(added);
        if (limit > 0 && stack.stackSize > limit) stack.stackSize = limit;
        return stack;
    }

    @Override
    public Set<ContextKey<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<>(value.getReferencedContextParams());
        set.add(LootContextParams.ATTACKING_ENTITY);
        return set;
    }

    @Override public LootItemFunctionType<EnchantedCountIncreaseFunction> getType() { return LootRegistries.ENCHANTED_COUNT_INCREASE; }
}
