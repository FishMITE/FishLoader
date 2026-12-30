package net.minecraft.world.item.crafting;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

public class ShapedRecipe extends NormalCraftingRecipe {
    public static final MapCodec<ShapedRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(
                Recipe.CommonInfo.MAP_CODEC.forGetter(o -> o.commonInfo),
                CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(o -> o.bookInfo),
                ShapedRecipePattern.MAP_CODEC.forGetter(o -> o.pattern),
                ItemStackTemplate.CODEC.fieldOf("result").forGetter(o -> o.result),
                Identifier.CODEC.optionalFieldOf("fish:workbench_tier").forGetter(NormalCraftingRecipe::workbenchTier)
            )
            .apply(i, ShapedRecipe::new)
    );
    public static final RecipeSerializer<ShapedRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC);
    @Override public RecipeSerializer<ShapedRecipe> getSerializer() { return SERIALIZER; }

    public final ShapedRecipePattern pattern;

    public ShapedRecipe(Recipe.CommonInfo commonInfo, CraftingBookInfo bookInfo, ShapedRecipePattern pattern, ItemStackTemplate result) {
        this(commonInfo, bookInfo, pattern, result, Optional.empty());
    }

    public ShapedRecipe(Recipe.CommonInfo commonInfo, CraftingBookInfo bookInfo, ShapedRecipePattern pattern,
            ItemStackTemplate result, Optional<Identifier> tier) {
        super(commonInfo, bookInfo, result, tier, pattern.width(),
                pattern.ingredients().stream().map(i -> i.orElse(null)).toArray(Ingredient[]::new));
        this.pattern = pattern;
    }

    public List<Optional<Ingredient>> getIngredients() { return pattern.ingredients(); }
    public int getWidth() { return pattern.width(); }
    public int getHeight() { return pattern.height(); }
    @Override public boolean matchesGrid(CraftingInput input, World world) { return pattern.matches(input); }
}
