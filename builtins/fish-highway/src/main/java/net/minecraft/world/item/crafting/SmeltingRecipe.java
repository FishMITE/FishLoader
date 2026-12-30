package net.minecraft.world.item.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ItemStack;
import net.minecraft.World;
import net.minecraft.world.item.ItemStackTemplate;

public final class SmeltingRecipe implements Recipe<SingleRecipeInput> {
    public static final MapCodec<SmeltingRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC.fieldOf("ingredient").forGetter(SmeltingRecipe::input),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
            Codec.intRange(1, 127).optionalFieldOf("fish:heat_level", 1).forGetter(SmeltingRecipe::heatLevel)
    ).apply(i, SmeltingRecipe::new));
    public static final RecipeSerializer<SmeltingRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC);
    private final Ingredient input;
    private final ItemStackTemplate output;
    private final int heatLevel;
    private final ItemStack nativeOutput;
    public boolean isNative() { return nativeOutput != null; }
    public int heatLevel() { return heatLevel; }
    public int resultCount() { return isNative() ? nativeOutput.stackSize : output.count(); }
    public ItemStack remainingItem(SingleRecipeInput input, int slot) { return null; }
    public boolean uses(ItemStack stack) { return input.test(stack); }
    public java.util.List<ItemStack> displayResults() {
        if (isNative() && uses(new ItemStack(net.minecraft.Block.sand)))
            return java.util.List.of(result(), new ItemStack(net.minecraft.Block.sandStone));
        return java.util.List.of(result());
    }
    public ItemStack displayResult() { return result(); }
    public SmeltingRecipe(ItemStack source, ItemStack output) {
        this.input = Ingredient.of(source.getItem());
        this.nativeOutput = output.copy();
        this.output = ItemStackTemplate.fromNonEmptyStack(output);
        this.heatLevel = 1;
    }
    public int consumption(SingleRecipeInput stack, int slot) {
        if (!isNative()) return 1;
        if (stack.item().itemID == net.minecraft.Block.sand.blockID) return 4;
        return stack.item().getItem() == net.minecraft.Item.clay && nativeOutput.getItem() == net.minecraft.Item.brick ? Math.min(4, stack.item().stackSize) : 1;
    }

    public SmeltingRecipe(Ingredient input, ItemStackTemplate output, int heatLevel) {
        if (heatLevel < 1 || heatLevel > 127) throw new IllegalArgumentException("Invalid heat level " + heatLevel);
        this.input = input;
        this.output = output;
        this.heatLevel = heatLevel;
        this.nativeOutput = null;
    }

    public Ingredient input() { return input; }
    public boolean matches(SingleRecipeInput stack, World world) {
        if (!input.test(stack.item())) return false;
        if (stack.heat() < 0) return true;
        return stack.heat() >= MiteRules.minimumHeat(stack.item(),heatLevel)
                && stack.item().stackSize >= consumption(stack, 0);
    }
    public ItemStack result() { return isNative() ? nativeOutput.copy() : output.create(); }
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
