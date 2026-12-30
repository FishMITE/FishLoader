package net.neoforged.neoforge.common.crafting;

import java.util.List;
import java.util.stream.Stream;
import com.mojang.serialization.*;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.world.item.crafting.Ingredient;

public record CompoundIngredient(List<Ingredient> children) implements ICustomIngredient {
    public static final MapCodec<CompoundIngredient> CODEC = Ingredient.CODEC.listOf()
            .fieldOf("children").xmap(CompoundIngredient::new, CompoundIngredient::children);
    public CompoundIngredient {
        children = List.copyOf(children);
        if (children.isEmpty()) throw new IllegalArgumentException("Empty children");
    }
    public static final IngredientType<CompoundIngredient> TYPE = new IngredientType<>(CODEC,
            net.minecraft.network.codec.ByteBufCodecs.list(Ingredient.CONTENTS_STREAM_CODEC, 65535)
                    .map(CompoundIngredient::new, CompoundIngredient::children));
    public IngredientType<CompoundIngredient> getType() { return TYPE; }
    public static Ingredient of(Ingredient... values) { return of(List.of(values)); }
    public static Ingredient of(List<Ingredient> values) {
        return values.size() == 1 ? values.getFirst() : new CompoundIngredient(values).toVanilla();
    }
    public boolean isSimple() { return children.stream().allMatch(Ingredient::isSimple); }
    public boolean test(ItemStack stack) { return children.stream().anyMatch(i -> i.test(stack)); }
    public Stream<Holder<Item>> items() {
        return children.stream().flatMap(Ingredient::items).distinct();
    }
}
