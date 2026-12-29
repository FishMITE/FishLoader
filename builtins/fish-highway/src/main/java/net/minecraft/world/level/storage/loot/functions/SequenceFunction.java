package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.BiFunction;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SequenceFunction implements LootItemFunction {
    public static final MapCodec<SequenceFunction> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            LootItemFunctions.TYPED_CODEC.listOf().fieldOf("functions").forGetter(f -> f.functions)
    ).apply(i, SequenceFunction::new));

    private final List<LootItemFunction> functions;
    private final BiFunction<ItemStack, LootContext, ItemStack> composite;

    private SequenceFunction(List<LootItemFunction> functions) {
        this.functions = List.copyOf(functions);
        this.composite = LootItemFunctions.compose(this.functions);
    }

    public static SequenceFunction of(List<LootItemFunction> functions) { return new SequenceFunction(functions); }

    @Override public ItemStack apply(ItemStack stack, LootContext context) { return composite.apply(stack, context); }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        var set = new LinkedHashSet<LootContextParam<?>>();
        for (var fn : functions) set.addAll(fn.getReferencedContextParams());
        return set;
    }

    @Override
    public void validate(ValidationContext context) {
        LootItemFunction.super.validate(context);
        for (int i = 0; i < functions.size(); i++) {
            functions.get(i).validate(context.forChild(".functions[" + i + "]"));
        }
    }

    @Override public LootItemFunctionType<SequenceFunction> getType() { return LootRegistries.SEQUENCE_FUNCTION; }
}
