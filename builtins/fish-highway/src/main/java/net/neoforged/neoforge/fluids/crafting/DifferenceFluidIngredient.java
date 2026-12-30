package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public final class DifferenceFluidIngredient extends FluidIngredient {
    public static final MapCodec<DifferenceFluidIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            FluidIngredient.CODEC.fieldOf("base").forGetter(DifferenceFluidIngredient::base),
            FluidIngredient.CODEC.fieldOf("subtracted").forGetter(DifferenceFluidIngredient::subtracted)
    ).apply(b, DifferenceFluidIngredient::new));
    public static final FluidIngredientType<DifferenceFluidIngredient> TYPE = new FluidIngredientType<>(CODEC,
            net.minecraft.network.codec.StreamCodec.composite(
                    FluidIngredient.STREAM_CODEC, DifferenceFluidIngredient::base,
                    FluidIngredient.STREAM_CODEC, DifferenceFluidIngredient::subtracted, DifferenceFluidIngredient::new));
    private final FluidIngredient base, subtracted;
    public DifferenceFluidIngredient(FluidIngredient base, FluidIngredient subtracted) {
        this.base = Objects.requireNonNull(base);
        this.subtracted = Objects.requireNonNull(subtracted);
    }
    public static FluidIngredient of(FluidIngredient base, FluidIngredient subtracted) {
        return new DifferenceFluidIngredient(base, subtracted);
    }
    public FluidIngredient base() { return base; }
    public FluidIngredient subtracted() { return subtracted; }
    public Stream<Holder<Fluid>> generateFluids() {
        return base.fluids().stream().filter(h -> !subtracted.isSimple() || !subtracted.test(new FluidStack(h, 1)));
    }
    public boolean test(FluidStack stack) { return base.test(stack) && !subtracted.test(stack); }
    public boolean isSimple() { return base.isSimple() && subtracted.isSimple(); }
    public FluidIngredientType<?> getType() { return TYPE; }
    public boolean equals(Object other) {
        return other instanceof DifferenceFluidIngredient i && base.equals(i.base) && subtracted.equals(i.subtracted);
    }
    public int hashCode() { return Objects.hash(base, subtracted); }
}
