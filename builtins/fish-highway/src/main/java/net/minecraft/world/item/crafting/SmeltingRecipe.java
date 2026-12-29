package net.minecraft.world.item.crafting;

import net.minecraft.ItemStack;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public final class SmeltingRecipe implements Recipe<SingleRecipeInput> {
    public static final RecipeSerializer<SmeltingRecipe> SERIALIZER = new RecipeSerializer<>(
            SmeltingDefinition.MAP_CODEC.xmap(SmeltingRecipe::new, SmeltingRecipe::definition));
    private final SmeltingDefinition definition;
    private final Ingredient input;
    private final java.util.Set<Integer> reserved;

    public SmeltingRecipe excluding(java.util.Set<Integer> slots) {
        return slots.isEmpty() ? this : new SmeltingRecipe(definition, input, java.util.Set.copyOf(slots));
    }

    private SmeltingRecipe(SmeltingDefinition definition, Ingredient input, java.util.Set<Integer> reserved) {
        this.definition = definition;
        this.input = input;
        this.reserved = reserved;
    }

    public SmeltingRecipe(SmeltingDefinition definition) {
        this(definition, Ingredient.bind(definition.ingredient()), java.util.Set.of());
    }

    public SmeltingDefinition definition() { return definition; }
    public Ingredient input() { return input; }
    public boolean matches(SingleRecipeInput stack, World world) {
        return input.test(stack.item()) && !reserved.contains(stack.item().itemID);
    }
    public ItemStack result() { return new ItemStack(ITEM.getValueOrThrow(definition.result()), definition.count()); }
    public ItemStack assemble(SingleRecipeInput stack) { return result(); }
    public RecipeType<SmeltingRecipe> getType() { return RecipeType.SMELTING; }
    public RecipeSerializer<SmeltingRecipe> getSerializer() { return SERIALIZER; }
}
