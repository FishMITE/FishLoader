package net.minecraft.world.item.crafting;

import net.neoforged.neoforge.common.conditions.ICondition.IContext;

import net.minecraft.ItemStack;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.api.SmeltingDefinition;
import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

public final class SmeltingRecipe implements Recipe<SingleRecipeInput> {
    public static final RecipeSerializer<SmeltingRecipe> SERIALIZER = RecipeSerializer.contextual(
            SmeltingDefinition.MAP_CODEC, SmeltingRecipe::definition, SmeltingRecipe::new);
    private final SmeltingDefinition definition;
    private final Ingredient input;
    private final ItemStack output;
    private final boolean nativeRecipe;
    public boolean isNative() { return nativeRecipe; }
    public ItemStack remainingItem(SingleRecipeInput input, int slot) { return null; }
    public boolean uses(ItemStack stack) { return input.test(stack); }
    public java.util.List<ItemStack> displayResults() {
        if (isNative() && uses(new ItemStack(net.minecraft.Block.sand)))
            return java.util.List.of(result(), new ItemStack(net.minecraft.Block.sandStone));
        return java.util.List.of(result());
    }
    public ItemStack displayResult() { return result(); }
    public SmeltingRecipe(ItemStack source, ItemStack output) {
        this(new SmeltingDefinition(org.moddedmite.fishloader.builtin.highway.api.CraftingDefinition.Ingredient.of(
                ITEM.getKey(source.getItem())), ITEM.getKey(output.getItem()), output.stackSize, 1),
                Ingredient.of(source.getItem()), output.copy());
    }
    public int consumption(SingleRecipeInput stack, int slot) {
        if (!isNative()) return 1;
        if (stack.item().itemID == net.minecraft.Block.sand.blockID) return 4;
        return stack.item().getItem() == net.minecraft.Item.clay && output.getItem() == net.minecraft.Item.brick ? Math.min(4, stack.item().stackSize) : 1;
    }

    private SmeltingRecipe(SmeltingDefinition definition, Ingredient input, ItemStack nativeOutput) {
        this.definition = definition;
        this.input = input;
        nativeRecipe = nativeOutput != null;
        output = nativeRecipe ? nativeOutput : Recipe.createResult(definition.output());
    }

    public SmeltingRecipe(SmeltingDefinition definition) {
        this(definition, IContext.EMPTY);
    }

    private SmeltingRecipe(SmeltingDefinition definition, IContext context) {
        this(definition, Ingredient.bind(definition.ingredient(), context), null);
    }

    public SmeltingDefinition definition() { return definition; }
    public Ingredient input() { return input; }
    public boolean matches(SingleRecipeInput stack, World world) {
        if (!input.test(stack.item())) return false;
        if (stack.heat() < 0) return true;
        return stack.heat() >= MiteRules.minimumHeat(stack.item(),definition.heatLevel())
                && stack.item().stackSize >= consumption(stack, 0);
    }
    public ItemStack result() { return output.copy(); }
    public ItemStack assemble(SingleRecipeInput stack) {
        if (isNative() && stack.item().itemID == net.minecraft.Block.sand.blockID && stack.heat() == 1)
            return new ItemStack(net.minecraft.Block.sandStone);
        var result = result();
        if (isNative() && stack.item().getItem() == net.minecraft.Item.clay && result.getItem() == net.minecraft.Item.brick) result.stackSize = consumption(stack, 0);
        return result;
    }
    public RecipeType<SmeltingRecipe> getType() { return RecipeType.SMELTING; }
    public RecipeSerializer<SmeltingRecipe> getSerializer() { return SERIALIZER; }
}
