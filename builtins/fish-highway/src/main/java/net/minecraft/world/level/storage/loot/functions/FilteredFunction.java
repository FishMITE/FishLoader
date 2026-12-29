package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.advancements.criterion.ItemPredicate;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class FilteredFunction extends LootItemConditionalFunction {
    public static final MapCodec<FilteredFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            ItemPredicate.CODEC.fieldOf("item_filter").forGetter(f -> f.filter),
            LootItemFunctions.ROOT_CODEC.fieldOf("modifier").forGetter(f -> f.modifier)
    )).apply(i, FilteredFunction::new));

    private final ItemPredicate filter;
    private final LootItemFunction modifier;

    private FilteredFunction(List<LootItemCondition> conditions, ItemPredicate filter, LootItemFunction modifier) {
        super(conditions);
        this.filter = filter;
        this.modifier = modifier;
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return filter.test(stack, context.getResolver()) ? modifier.apply(stack, context) : stack;
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return modifier.getReferencedContextParams(); }
    @Override public void validate(ValidationContext context) {
        super.validate(context);
        modifier.validate(context.forChild(".modifier"));
    }
    @Override public LootItemFunctionType<FilteredFunction> getType() { return LootRegistries.FILTERED; }
}
