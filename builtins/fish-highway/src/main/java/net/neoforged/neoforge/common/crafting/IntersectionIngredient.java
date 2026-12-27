package net.neoforged.neoforge.common.crafting;

import java.util.List;
import java.util.stream.Stream;
import com.mojang.serialization.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.world.item.crafting.Ingredient;

public record IntersectionIngredient(List<Ingredient> children) implements ICustomIngredient {
    public static final MapCodec<IntersectionIngredient> CODEC = Ingredient.CODEC.listOf()
            .fieldOf("children").xmap(IntersectionIngredient::new, IntersectionIngredient::children);
    public IntersectionIngredient {
        children = List.copyOf(children);
        if (children.isEmpty()) throw new IllegalArgumentException("Empty children");
    }
    public static final IngredientType<IntersectionIngredient> TYPE = new IngredientType<>(CODEC);
    public IngredientType<IntersectionIngredient> getType() { return TYPE; }
    public boolean isSimple() { return children.stream().allMatch(Ingredient::isSimple); }
    public boolean test(ItemStack stack) { return children.stream().allMatch(i -> i.test(stack)); }
    public Stream<Holder<Item>> items() {
        return children.stream().flatMap(Ingredient::items).distinct()
                .filter(h -> !isSimple() || test(new ItemStack(h.value())));
    }
}
