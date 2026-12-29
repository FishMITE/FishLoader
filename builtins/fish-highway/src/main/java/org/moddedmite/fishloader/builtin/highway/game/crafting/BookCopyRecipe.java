package org.moddedmite.fishloader.builtin.highway.game.crafting;

import net.minecraft.*;
import static net.minecraft.core.component.DataComponents.*;

/** The signed original is returned by CraftingPlan. Each blank book produces one copy. */
public final class BookCopyRecipe implements IRecipe {
    private float difficulty;
    private int[] skills;
    BookCopyRecipe() {
        var copying = new RecipesMapCloning();
        difficulty = copying.getUnmodifiedDifficulty();
        skills = copying.getSkillsets().clone();
    }
    private Material material;
    private boolean include;

    @Override public boolean matches(InventoryCrafting grid, World world) { return getCraftingResult(grid) != null; }
    @Override public CraftingResult getCraftingResult(InventoryCrafting grid) {
        ItemStack original = null;
        int count = 0;
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            var input = grid.getStackInSlot(i);
            if (input == null) continue;
            if (input.getItem() == Item.writtenBook && original == null && input.has(WRITTEN_BOOK_CONTENT)) original = input;
            else if (input.getItem() == Item.writableBook) count++;
            else return null;
        }
        if (original == null || count == 0) return null;
        var content = original.get(WRITTEN_BOOK_CONTENT).tryCraftCopy();
        if (content.isEmpty()) return null;
        var copy = new ItemStack(Item.writtenBook, count);
        copy.set(WRITTEN_BOOK_CONTENT, content.get());
        if (original.has(CUSTOM_NAME)) copy.set(CUSTOM_NAME, original.get(CUSTOM_NAME));
        if (count > copy.getMaxStackSize()) return null;
        return new CraftingResult(copy, difficulty, skills, this);
    }
    @Override public int getRecipeSize() { return 2; }
    @Override public ItemStack getRecipeOutput() { return null; }
    @Override public ItemStack[] getComponents() { return new ItemStack[]{new ItemStack(Item.writtenBook), new ItemStack(Item.writableBook)}; }
    @Override public IRecipe setDifficulty(float value) { difficulty = value; return this; }
    @Override public IRecipe scaleDifficulty(float value) { difficulty *= value; return this; }
    @Override public float getUnmodifiedDifficulty() { return difficulty; }
    @Override public void setIncludeInLowestCraftingDifficultyDetermination() { include = true; }
    @Override public boolean getIncludeInLowestCraftingDifficultyDetermination() { return include; }
    @Override public void setSkillsets(int[] values) { skills = values.clone(); }
    @Override public void setSkillset(int value) { skills = new int[]{value}; }
    @Override public int[] getSkillsets() { return skills.clone(); }
    @Override public void setMaterialToCheckToolBenchHardnessAgainst(Material value) { material = value; }
    @Override public Material getMaterialToCheckToolBenchHardnessAgainst() { return material; }
}
