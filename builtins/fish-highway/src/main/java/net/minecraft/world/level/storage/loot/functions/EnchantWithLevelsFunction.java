package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.advancements.predicates.PredicateTargets;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;

public final class EnchantWithLevelsFunction extends LootItemConditionalFunction {
    public static final MapCodec<EnchantWithLevelsFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            NumberProviders.CODEC.fieldOf("levels").forGetter(f -> f.levels),
            PredicateTargets.CODEC.optionalFieldOf("options").forGetter(f -> f.options)
    )).apply(i, EnchantWithLevelsFunction::new));

    private final NumberProvider levels;
    private final Optional<PredicateTargets> options;

    private EnchantWithLevelsFunction(List<LootItemCondition> conditions, NumberProvider levels,
                                      Optional<PredicateTargets> options) {
        super(conditions);
        this.levels = levels;
        this.options = options;
    }

    public static LootItemConditionalFunction.Builder<?> enchantWithLevels(NumberProvider levels) {
        return simpleBuilder(c -> new EnchantWithLevelsFunction(c, levels, Optional.empty()));
    }

    public static LootItemConditionalFunction.Builder<?> enchantWithLevels(NumberProvider levels, PredicateTargets options) {
        return simpleBuilder(c -> new EnchantWithLevelsFunction(c, levels, Optional.of(options)));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        var result = EnchantmentHelper.roll(context.getResolver(), stack, Math.max(1, levels.getInt(context)),
                new Random(context.getRandom().nextLong()), options);
        return result == null ? stack : result;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return levels.getReferencedContextParams(); }
    @Override public LootItemFunctionType<EnchantWithLevelsFunction> getType() { return LootRegistries.ENCHANT_WITH_LEVELS; }
}
