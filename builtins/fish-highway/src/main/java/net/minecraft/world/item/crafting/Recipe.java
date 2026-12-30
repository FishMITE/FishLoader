package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;
import net.minecraft.World;

public interface Recipe<I extends RecipeInput> {
    default boolean uses(ItemStack stack) { return false; }
    default ItemStack displayResult() { return null; }
    default java.util.List<ItemStack> displayResults() {
        var result = displayResult();
        return result == null ? java.util.List.of() : java.util.List.of(result);
    }
    default int consumption(I input, int slot) { return input.getItem(slot) == null ? 0 : 1; }
    default ItemStack remainingItem(I input, int slot) {
        var stack = input.getItem(slot);
        var remainder = stack == null ? null : stack.getCraftingRemainder();
        if (remainder == null) return null;
        var result = remainder.create();
        return result.isEmpty() ? null : result;
    }
    default java.util.List<ItemStack> getRemainingItems(I input) {
        var items = new java.util.ArrayList<ItemStack>(input.size());
        for (int slot = 0; slot < input.size(); slot++) items.add(remainingItem(input, slot));
        return java.util.Collections.unmodifiableList(items);
    }
    boolean matches(I input, World world);
    ItemStack assemble(I input);
    RecipeType<? extends Recipe<I>> getType();
    RecipeSerializer<? extends Recipe<I>> getSerializer();

    static ItemStack createResult(org.moddedmite.fishloader.builtin.highway.api.RecipeDefinition.Result output) {
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValueOrThrow(output.id());
        var stack = new ItemStack(item, output.count());
        if (!output.components().isEmpty())
            stack.applyComponents(net.neoforged.neoforge.common.crafting.IngredientComponents.decode(output.components()));
        if (output.count() > stack.getMaxStackSize())
            throw new IllegalArgumentException("Result exceeds stack limit for " + output.id());
        return stack;
    }
}
