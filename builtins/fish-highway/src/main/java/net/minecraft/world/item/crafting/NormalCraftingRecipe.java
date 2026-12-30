package net.minecraft.world.item.crafting;

import java.util.Optional;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

public abstract class NormalCraftingRecipe extends CraftingRecipe {
    protected final Recipe.CommonInfo commonInfo;
    protected final CraftingBookInfo bookInfo;
    protected final ItemStackTemplate result;
    private final Optional<Identifier> workbenchTier;

    protected NormalCraftingRecipe(Recipe.CommonInfo commonInfo, CraftingBookInfo bookInfo,
            ItemStackTemplate result, Optional<Identifier> tier, int width, Ingredient[] slots) {
        super(width, slots);
        this.commonInfo = commonInfo;
        this.bookInfo = bookInfo;
        this.result = result;
        this.workbenchTier = tier;
    }

    public final String group() { return bookInfo.group(); }
    public final CraftingBookCategory category() { return bookInfo.category(); }
    public final boolean showNotification() { return commonInfo.showNotification(); }
    public final Optional<Identifier> workbenchTier() { return workbenchTier; }
    @Override public final ItemStack result() { return result.create(); }
    @Override public abstract RecipeSerializer<? extends NormalCraftingRecipe> getSerializer();
}
