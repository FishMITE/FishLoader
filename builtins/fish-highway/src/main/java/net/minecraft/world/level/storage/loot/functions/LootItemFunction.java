package net.minecraft.world.level.storage.loot.functions;

import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootContextUser;

public interface LootItemFunction extends LootContextUser, BiFunction<ItemStack, LootContext, ItemStack> {
    LootItemFunctionType<? extends LootItemFunction> getType();

    static Consumer<ItemStack> decorate(BiFunction<ItemStack, LootContext, ItemStack> function,
                                        Consumer<ItemStack> output, LootContext context) {
        return stack -> output.accept(function.apply(stack, context));
    }

    @FunctionalInterface
    interface Builder {
        LootItemFunction build();
    }
}
