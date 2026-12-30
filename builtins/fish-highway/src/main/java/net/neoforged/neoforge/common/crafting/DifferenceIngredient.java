package net.neoforged.neoforge.common.crafting;

import java.util.stream.Stream;
import com.mojang.serialization.*;
import com.mojang.datafixers.util.Pair;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.world.item.crafting.Ingredient;

public record DifferenceIngredient(Ingredient base, Ingredient subtracted) implements ICustomIngredient {
    public static final MapCodec<DifferenceIngredient> CODEC = Codec.mapPair(
            Ingredient.CODEC.fieldOf("base"), Ingredient.CODEC.fieldOf("subtracted"))
            .xmap(p -> new DifferenceIngredient(p.getFirst(), p.getSecond()), d -> Pair.of(d.base, d.subtracted));
    public static final IngredientType<DifferenceIngredient> TYPE = new IngredientType<>(CODEC,
            net.minecraft.network.codec.StreamCodec.composite(
                    Ingredient.CONTENTS_STREAM_CODEC, DifferenceIngredient::base,
                    Ingredient.CONTENTS_STREAM_CODEC, DifferenceIngredient::subtracted, DifferenceIngredient::new));
    public IngredientType<DifferenceIngredient> getType() { return TYPE; }
    public static Ingredient of(Ingredient base, Ingredient subtracted) {
        return new DifferenceIngredient(base, subtracted).toVanilla();
    }
    public boolean isSimple() { return base.isSimple() && subtracted.isSimple(); }
    public boolean test(ItemStack stack) { return base.test(stack) && !subtracted.test(stack); }
    public Stream<Holder<Item>> items() {
        return base.items()
                .filter(h -> !subtracted.isSimple() || !subtracted.test(new ItemStack(h.value())));
    }
}
