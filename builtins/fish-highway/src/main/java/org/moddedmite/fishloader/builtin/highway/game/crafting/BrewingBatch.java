package org.moddedmite.fishloader.builtin.highway.game.crafting;

import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

import net.minecraft.*;
import net.minecraft.world.item.crafting.*;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public record BrewingBatch(ItemStack[] outputs, int time, String[] keys) {
    public NBTTagCompound signature(ItemStack[] inputs) {
        // R196 compares tag names as well as values. Use the persisted name before comparing.
        var tag = new NBTTagCompound("fish:Batch");
        tag.setInteger("time",time);
        for (int i=0;i<4;i++) {
            if (i<3 && keys[i]!=null) tag.setString("key"+i,keys[i]);
            if (inputs[i]!=null) tag.setCompoundTag("in"+i,inputs[i].writeToNBT(new NBTTagCompound()));
            if (outputs[i]!=null) tag.setCompoundTag("out"+i,outputs[i].writeToNBT(new NBTTagCompound()));
        }
        return tag;
    }

    public interface Menu {
        boolean fish$accepts(ItemStack stack, boolean catalyst);
    }

    public interface Stand {
        boolean fish$claim(int slot, ItemStack taken);
        int fish$total();
    }
    public static boolean accepts(ItemStack stack, boolean catalyst) {
        var manager = HighwayResourceReload.currentRecipes();
        if (stack == null) return false;
        if (manager == null) return RecipePropertySet.current(catalyst ? RecipePropertySet.BREWING_REAGENTS
                : RecipePropertySet.BREWING_INPUT).test(stack);
        for (var holder : manager.getAllRecipesFor(BrewingRecipe.TYPE)) {
            var recipe = holder.value();
            if (catalyst ? recipe.ingredient().test(stack) : recipe.accepts(stack)) return true;
        }
        return false;
    }

    public static BrewingBatch plan(RecipeManager manager, ItemStack[] slots, World world) {
        if (manager == null || slots[3] == null || slots[3].stackSize <= 0) return null;
        String[] keys = new String[3];
        BrewingRecipe first = null;
        ItemStack[] out = null;
        for (int i = 0; i < 3; i++) {
            if (slots[i] == null) continue;
            var input = new BrewingRecipe.Input(slots[i],slots[3]);
            var match = manager.getRecipeFor(BrewingRecipe.TYPE,input,world);
            if (match.isEmpty()) continue;
            var recipe = match.get().value();
            if (first == null) {
                first = recipe;
                out = copy(slots);
                if (recipe.remainder().isPresent()) {
                    if (slots[3].stackSize != 1) return null;
                    out[3] = new ItemStack(ITEM.getValueOrThrow(recipe.remainder().get()));
                } else if (--out[3].stackSize == 0) out[3] = null;
            }
            if (recipe.time() == first.time() && recipe.remainder().equals(first.remainder()))
            {
                keys[i] = match.get().id().toString();
                out[i] = recipe.assemble(input);
            }
        }
        return first == null ? null : new BrewingBatch(out,first.time(),keys);
    }

    public static ItemStack[] copy(ItemStack[] slots) {
        return java.util.Arrays.stream(slots).map(ItemStack::copyItemStack).toArray(ItemStack[]::new);
    }
    public static boolean same(ItemStack[] a, ItemStack[] b) {
        if (a == null || b == null) return false;
        for (int i = 0; i < 4; i++) if (!ItemStack.areItemStacksEqual(a[i],b[i])) return false;
        return true;
    }
}
