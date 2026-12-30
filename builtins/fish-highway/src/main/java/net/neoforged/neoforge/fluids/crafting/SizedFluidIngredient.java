package net.neoforged.neoforge.fluids.crafting;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.world.level.material.Fluid;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.*;
import net.neoforged.neoforge.transfer.transaction.*;

public record SizedFluidIngredient(FluidIngredient ingredient,int amount) {
    public static final Codec<SizedFluidIngredient> CODEC=RecordCodecBuilder.create(b -> b.group(
            FluidIngredient.CODEC.fieldOf("ingredient").forGetter(SizedFluidIngredient::ingredient),
            Codec.intRange(1,Integer.MAX_VALUE).fieldOf("amount").forGetter(SizedFluidIngredient::amount)
    ).apply(b,SizedFluidIngredient::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,SizedFluidIngredient> STREAM_CODEC = StreamCodec.composite(
            FluidIngredient.STREAM_CODEC, SizedFluidIngredient::ingredient, ByteBufCodecs.IO_VAR_INT, SizedFluidIngredient::amount, SizedFluidIngredient::new);
    public static SizedFluidIngredient of(Fluid value, int amount) {
        return new SizedFluidIngredient(FluidIngredient.of(value), amount);
    }
    public SizedFluidIngredient {
        java.util.Objects.requireNonNull(ingredient);
        if (amount<=0) throw new IllegalArgumentException("Expected positive mB");
    }
    public boolean test(FluidStack stack) { return stack.getAmount()>=amount && ingredient.test(stack); }
    public boolean extract(ResourceHandler<FluidResource> tanks,int index,TransactionContext parent) {
        var stack=FluidUtil.getStack(tanks,index);
        if (!test(stack)) return false;
        try (var tx=Transaction.open(parent)) {
            if (tanks.extract(index,FluidResource.of(stack),amount,tx)!=amount) return false;
            tx.commit();
            return true;
        }
    }
}
