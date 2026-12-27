package net.neoforged.neoforge.common.crafting;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.stream.Stream;

public interface ICustomIngredient {
    boolean test(ItemStack stack);
    Stream<Holder<Item>> items();
    boolean isSimple();
    IngredientType<? extends ICustomIngredient> getType();
    default Ingredient toVanilla() { return new Ingredient(this); }
}
