package net.neoforged.neoforge.fluids.crafting;

import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public final class CustomDisplayFluidIngredient extends FluidIngredient {
    private final FluidIngredient base;
    private final SlotDisplay display;
    public CustomDisplayFluidIngredient(FluidIngredient base, SlotDisplay display) {
        this.base = base;
        this.display = display;
    }
    public FluidIngredient base() { return base; }
    public SlotDisplay display() { return display; }
    public Stream<Holder<Fluid>> generateFluids() { return base.fluids().stream(); }
    public boolean equals(Object other) {
        return other instanceof CustomDisplayFluidIngredient i && base.equals(i.base) && display.equals(i.display);
    }
    public int hashCode() { return java.util.Objects.hash(base, display); }
    public static final MapCodec<CustomDisplayFluidIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            FluidIngredient.CODEC.fieldOf("base").forGetter(CustomDisplayFluidIngredient::base),
            SlotDisplay.CODEC.fieldOf("display").forGetter(CustomDisplayFluidIngredient::display)
    ).apply(b, CustomDisplayFluidIngredient::new));
    public static final StreamCodec<RegistryFriendlyByteBuf,CustomDisplayFluidIngredient> STREAM_CODEC = StreamCodec.composite(
            FluidIngredient.STREAM_CODEC, CustomDisplayFluidIngredient::base, SlotDisplay.STREAM_CODEC, CustomDisplayFluidIngredient::display, CustomDisplayFluidIngredient::new);
    public static final FluidIngredientType<CustomDisplayFluidIngredient> TYPE = new FluidIngredientType<>(CODEC, STREAM_CODEC);
    public static FluidIngredient of(FluidIngredient base, SlotDisplay display) {
        return new CustomDisplayFluidIngredient(base, display);
    }
    public boolean test(FluidStack stack) { return base.test(stack); }
    public boolean isSimple() { return base.isSimple(); }
    public FluidIngredientType<?> getType() { return TYPE; }
}
