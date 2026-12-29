package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;

public record SmeltingPlan(RecipeHolder<SmeltingRecipe> recipe, Status status, int consumption, ItemStack result) {
    public enum Status { READY, NO_RECIPE, TOO_COLD, TOO_HOT, TOO_LARGE, WRONG_FURNACE, NEED_INPUT, INCOMPATIBLE, FULL }
    static SmeltingPlan blocked(RecipeHolder<SmeltingRecipe> recipe, Status reason) {
        return new SmeltingPlan(recipe,reason,0,null);
    }
    public SmeltingPlan { result = result == null ? null : result.copy(); }
    public ItemStack result() { return result == null ? null : result.copy(); }
    public boolean ready() { return status == Status.READY; }
}
