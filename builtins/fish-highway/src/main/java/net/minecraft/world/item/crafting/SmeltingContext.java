package net.minecraft.world.item.crafting;

import net.minecraft.BlockFurnace;
import net.minecraft.ItemStack;
import net.minecraft.Slot;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** Exact machine input. A null furnace omits furnace-specific restrictions. */
public record SmeltingContext(ItemStack input, int heat, BlockFurnace furnace, ItemStack output, int limit) {
    public SmeltingContext {
        input = input == null ? null : input.copy();
        output = output == null ? null : output.copy();
    }
    public ItemStack input() { return input == null ? null : input.copy(); }
    public ItemStack output() { return output == null ? null : output.copy(); }

    public SmeltingPlan plan(RecipeManager manager) {
        if (input != null) for (var candidate : manager.getAllRecipesFor(RecipeType.SMELTING)) {
            if (candidate.value().uses(input)) return evaluate(candidate);
        }
        return SmeltingPlan.blocked(null,SmeltingPlan.Status.NO_RECIPE);
    }

    public SmeltingPlan evaluate(RecipeHolder<SmeltingRecipe> holder) {
        var recipe = holder.value();
        if (input == null || !recipe.uses(input)) return SmeltingPlan.blocked(holder,SmeltingPlan.Status.NO_RECIPE);
        if (!MiteRules.accepts(input,furnace)) return SmeltingPlan.blocked(holder,SmeltingPlan.Status.WRONG_FURNACE);
        if (heat <= 0 || heat < MiteRules.minimumHeat(input,recipe.definition().heatLevel()))
            return SmeltingPlan.blocked(holder,SmeltingPlan.Status.TOO_COLD);
        if (furnace != null && heat > furnace.getMaxHeatLevel())
            return SmeltingPlan.blocked(holder,SmeltingPlan.Status.TOO_HOT);
        if (furnace != null && !furnace.acceptsLargeItems() && Slot.isLargeItem(input.getItem()))
            return SmeltingPlan.blocked(holder,SmeltingPlan.Status.TOO_LARGE);
        var stack = new SingleRecipeInput(input,heat);
        int cost = recipe.consumption(stack,0);
        if (cost > input.stackSize) return SmeltingPlan.blocked(holder,SmeltingPlan.Status.NEED_INPUT);
        var result = recipe.assemble(stack);
        if (output != null && !ItemResource.of(result).matches(output))
            return SmeltingPlan.blocked(holder,SmeltingPlan.Status.INCOMPATIBLE);
        int capacity = Math.min(limit, result.getMaxStackSize());
        if (output != null) capacity = Math.min(capacity, output.getMaxStackSize());
        int space = capacity - (output == null ? 0 : output.stackSize);
        if (space <= 0) return SmeltingPlan.blocked(holder,SmeltingPlan.Status.FULL);
        if (recipe.isNative() && input.getItem()==net.minecraft.Item.clay && result.getItem()==net.minecraft.Item.brick)
            result.stackSize = cost = Math.min(cost,space);
        if (result.stackSize <= 0 || result.stackSize > space) return SmeltingPlan.blocked(holder,SmeltingPlan.Status.FULL);
        return new SmeltingPlan(holder,SmeltingPlan.Status.READY,cost,result);
    }

    /** R196 stores cook progress in a signed short. */
    public int cookingTicks() {
        if (input==null) return 200;
        int ticks=MiteRules.item(input).getSmeltingTicks(this,input.getOrDefault(net.minecraft.core.component.MiteDataComponents.SMELTING_TICKS,200));
        if (furnace!=null) ticks=((IBlockExtension)furnace).getSmeltingTicks(this,ticks);
        return Math.clamp(ticks,1,Short.MAX_VALUE);
    }
}
