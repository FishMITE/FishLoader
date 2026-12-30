package net.minecraft.world.item.crafting;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

public class ShapelessRecipe extends NormalCraftingRecipe {
    public static final MapCodec<ShapelessRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(
                Recipe.CommonInfo.MAP_CODEC.forGetter(o -> o.commonInfo),
                CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(o -> o.bookInfo),
                ItemStackTemplate.CODEC.fieldOf("result").forGetter(o -> o.result),
                // Neo: use configured shaped recipe pattern size limits for ingredient count limit
                com.mojang.serialization.Codec.lazyInitialized(() -> Ingredient.CODEC.listOf(1, ShapedRecipePattern.maxHeight * ShapedRecipePattern.maxWidth)).fieldOf("ingredients").forGetter(o -> o.ingredients),
                Identifier.CODEC.optionalFieldOf("fish:workbench_tier").forGetter(NormalCraftingRecipe::workbenchTier)
            )
            .apply(i, ShapelessRecipe::new)
    );
    public static final RecipeSerializer<ShapelessRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC);
    @Override public RecipeSerializer<ShapelessRecipe> getSerializer() { return SERIALIZER; }

    private final List<Ingredient> ingredients;

    public ShapelessRecipe(Recipe.CommonInfo commonInfo, CraftingBookInfo bookInfo, ItemStackTemplate result, List<Ingredient> ingredients) {
        this(commonInfo, bookInfo, result, ingredients, Optional.empty());
    }

    public ShapelessRecipe(Recipe.CommonInfo commonInfo, CraftingBookInfo bookInfo, ItemStackTemplate result,
            List<Ingredient> ingredients, Optional<Identifier> tier) {
        super(commonInfo, bookInfo, result, tier, 0, ingredients.toArray(Ingredient[]::new));
        this.ingredients = List.copyOf(ingredients);
    }
}
