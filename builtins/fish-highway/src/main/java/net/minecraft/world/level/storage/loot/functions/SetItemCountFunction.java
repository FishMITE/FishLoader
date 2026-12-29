package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.*;

public final class SetItemCountFunction extends LootItemConditionalFunction {
    public static final MapCodec<SetItemCountFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            NumberProviders.CODEC.fieldOf("count").forGetter(f -> f.value),
            Codec.BOOL.optionalFieldOf("add", false).forGetter(f -> f.add)
    )).apply(i, SetItemCountFunction::new));

    private final NumberProvider value;
    private final boolean add;

    private SetItemCountFunction(List<LootItemCondition> conditions, NumberProvider value, boolean add) {
        super(conditions);
        this.value = value;
        this.add = add;
    }

    public static LootItemConditionalFunction.Builder<?> setCount(NumberProvider value) {
        return setCount(value, false);
    }

    public static LootItemConditionalFunction.Builder<?> setCount(NumberProvider value, boolean add) {
        return simpleBuilder(conditions -> new SetItemCountFunction(conditions, value, add));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        int n = add ? stack.stackSize + value.getInt(context) : value.getInt(context);
        stack.stackSize = Math.max(0, n);
        return stack;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return value.getReferencedContextParams();
    }

    @Override public LootItemFunctionType<SetItemCountFunction> getType() { return LootRegistries.SET_COUNT; }
}
