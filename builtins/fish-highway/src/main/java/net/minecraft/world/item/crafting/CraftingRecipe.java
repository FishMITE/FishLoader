package net.minecraft.world.item.crafting;

import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RecipeMatcher;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public final class CraftingRecipe implements Recipe<CraftingInput> {
    public static final RecipeSerializer<CraftingRecipe> SHAPED = new RecipeSerializer<>(
            CraftingDefinition.SHAPED.xmap(CraftingRecipe::new, CraftingRecipe::definition));
    public static final RecipeSerializer<CraftingRecipe> SHAPELESS = new RecipeSerializer<>(
            CraftingDefinition.SHAPELESS.xmap(CraftingRecipe::new, CraftingRecipe::definition));
    private final CraftingDefinition definition;
    private final int width;
    private final Ingredient[] slots;

    public CraftingRecipe(CraftingDefinition definition) {
        this.definition = definition;
        var pattern = definition.pattern();
        width = pattern.isEmpty() ? 0 : pattern.getFirst().length();
        var inputs = new ArrayList<Ingredient>();
        if (width == 0) definition.ingredients().forEach(i -> inputs.add(Ingredient.bind(i)));
        else {
            var keys = new HashMap<String,Ingredient>();
            definition.key().forEach((key, raw) -> keys.put(key, Ingredient.bind(raw)));
            for (String row : pattern) for (char symbol : row.toCharArray()) inputs.add(keys.get(String.valueOf(symbol)));
        }
        slots = inputs.toArray(Ingredient[]::new);
    }

    public CraftingDefinition definition() { return definition; }
    public int width() { return width; }
    public Ingredient[] slots() { return slots.clone(); }
    public List<Optional<SlotDisplay>> displays() {
        return Arrays.stream(slots).map(i -> Optional.ofNullable(i).map(Ingredient::display)).toList();
    }
    public boolean matches(CraftingInput input, World world) {
        return width == 0 ? RecipeMatcher.shapeless(input.grid(), slots) : RecipeMatcher.shaped(input.grid(), slots, width);
    }
    public ItemStack result() { return new ItemStack(ITEM.getValueOrThrow(definition.result()), definition.count()); }
    public ItemStack assemble(CraftingInput input) { return result(); }
    public RecipeType<CraftingRecipe> getType() { return RecipeType.CRAFTING; }
    public RecipeSerializer<CraftingRecipe> getSerializer() { return width == 0 ? SHAPELESS : SHAPED; }
}
