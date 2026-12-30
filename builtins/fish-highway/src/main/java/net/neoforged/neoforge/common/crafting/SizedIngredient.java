package net.neoforged.neoforge.common.crafting;

import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record SizedIngredient(Ingredient ingredient, int count) {
    public static final Codec<SizedIngredient> NESTED_CODEC = RecordCodecBuilder.create(b -> b.group(
            Ingredient.CODEC.fieldOf("ingredient").forGetter(SizedIngredient::ingredient),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(SizedIngredient::count)
    ).apply(b, SizedIngredient::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,SizedIngredient> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, SizedIngredient::ingredient, ByteBufCodecs.IO_VAR_INT, SizedIngredient::count, SizedIngredient::new);
    public static SizedIngredient of(Item value, int count) {
        return new SizedIngredient(Ingredient.of(value), count);
    }
    public SizedIngredient {
        java.util.Objects.requireNonNull(ingredient);
        if (count < 1) throw new IllegalArgumentException("Expected positive item count");
    }
    public boolean test(ItemStack stack) { return stack != null && stack.stackSize >= count && ingredient.test(stack); }
}
