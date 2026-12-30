package net.neoforged.neoforge.common.crafting;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record CustomDisplayIngredient(Ingredient base, SlotDisplay display) implements ICustomIngredient {
    public Stream<Holder<Item>> items() { return base.items(); }
    public static final MapCodec<CustomDisplayIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            Ingredient.CODEC.fieldOf("base").forGetter(CustomDisplayIngredient::base),
            SlotDisplay.CODEC.fieldOf("display").forGetter(CustomDisplayIngredient::display)
    ).apply(b, CustomDisplayIngredient::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,CustomDisplayIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, CustomDisplayIngredient::base, SlotDisplay.STREAM_CODEC, CustomDisplayIngredient::display, CustomDisplayIngredient::new);
    public static final IngredientType<CustomDisplayIngredient> TYPE = new IngredientType<>(CODEC, STREAM_CODEC);
    public static Ingredient of(Ingredient base, SlotDisplay display) {
        return new CustomDisplayIngredient(base, display).toVanilla();
    }
    public boolean test(ItemStack stack) { return base.test(stack); }
    public boolean isSimple() { return base.isSimple(); }
    public IngredientType<CustomDisplayIngredient> getType() { return TYPE; }
}
