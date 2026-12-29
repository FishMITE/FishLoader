package net.minecraft.world.item.crafting;

import java.util.Set;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import org.moddedmite.fishloader.builtin.highway.game.crafting.CraftingPacks;

/** Slot admission by item kind. The actual operation must still test the entire stack. */
public record RecipePropertySet(Set<Identifier> items) {
    public static final RecipePropertySet EMPTY = new RecipePropertySet(Set.of());
    public static final ResourceKey<RecipePropertySet> FURNACE_INPUT = key("furnace_input");
    public static final ResourceKey<RecipePropertySet> BREWING_INPUT = key("brewing_input");
    public static final ResourceKey<RecipePropertySet> BREWING_REAGENTS = key("brewing_reagents");

    public RecipePropertySet { items = Set.copyOf(items); }

    private static ResourceKey<RecipePropertySet> key(String path) {
        return ResourceKey.create(Registries.RECIPE_PROPERTY_SET, Identifier.parse(path));
    }

    public static RecipePropertySet current(ResourceKey<RecipePropertySet> key) {
        return CraftingPacks.manager().propertySet(key);
    }

    public boolean test(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && items.contains(id);
    }
}
