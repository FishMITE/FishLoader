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
    public static final IngredientType<IntersectionIngredient> TYPE = new IngredientType<>(CODEC,
            net.minecraft.network.codec.ByteBufCodecs.list(Ingredient.CONTENTS_STREAM_CODEC, 65535)
                    .map(IntersectionIngredient::new, IntersectionIngredient::children));
    public IngredientType<IntersectionIngredient> getType() { return TYPE; }
    public static Ingredient of(Ingredient... values) { return of(List.of(values)); }
    public static Ingredient of(List<Ingredient> values) {
        return values.size() == 1 ? values.getFirst() : new IntersectionIngredient(values).toVanilla();
    }
    public boolean isSimple() { return children.stream().allMatch(Ingredient::isSimple); }
    public boolean test(ItemStack stack) { return children.stream().allMatch(i -> i.test(stack)); }
    public Stream<Holder<Item>> items() {
        return children.getFirst().items().filter(h -> children.stream().skip(1)
                .allMatch(i -> i.items().anyMatch(other -> other.value() == h.value())));
    }
}
