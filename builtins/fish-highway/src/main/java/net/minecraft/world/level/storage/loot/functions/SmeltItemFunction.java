package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.FurnaceRecipes;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SmeltItemFunction extends LootItemConditionalFunction {
    public static final MapCodec<SmeltItemFunction> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i)
            .apply(i, SmeltItemFunction::new));

    private SmeltItemFunction(List<LootItemCondition> conditions) { super(conditions); }

    public static LootItemConditionalFunction.Builder<?> smelted() {
        return simpleBuilder(SmeltItemFunction::new);
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack);
    }

    private static final class Runtime {
        static ItemStack run(ItemStack stack) {
            if (stack == null || stack.stackSize <= 0) return stack;
            var result = FurnaceRecipes.smelting().getSmeltingResult(stack, 0);
            if (result == null) return stack;
            var copy = result.copy();
            copy.stackSize = stack.stackSize * Math.max(1, result.stackSize);
            return copy;
        }
    }

    @Override public LootItemFunctionType<SmeltItemFunction> getType() { return LootRegistries.FURNACE_SMELT; }
}
