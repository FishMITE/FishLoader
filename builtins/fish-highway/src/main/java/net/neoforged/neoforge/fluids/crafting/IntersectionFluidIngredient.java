package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class IntersectionFluidIngredient extends FluidIngredient {
    public static final MapCodec<IntersectionFluidIngredient> CODEC = FluidIngredient.CODEC.listOf().fieldOf("children")
            .xmap(IntersectionFluidIngredient::new, IntersectionFluidIngredient::children);
    public static final FluidIngredientType<IntersectionFluidIngredient> TYPE = new FluidIngredientType<>(CODEC,
            net.minecraft.network.codec.ByteBufCodecs.list(FluidIngredient.STREAM_CODEC, 65535)
                    .map(IntersectionFluidIngredient::new, IntersectionFluidIngredient::children));
    private final List<FluidIngredient> children;
    public IntersectionFluidIngredient(List<? extends FluidIngredient> children) {
        this.children = List.copyOf(children);
        if (children.isEmpty()) throw new IllegalArgumentException("Expected children");
    }
    public static FluidIngredient of(FluidIngredient... values) { return of(List.of(values)); }
    public static FluidIngredient of(List<FluidIngredient> values) {
        return values.size() == 1 ? values.getFirst() : new IntersectionFluidIngredient(values);
    }
    public List<FluidIngredient> children() { return children; }
    public Stream<Holder<Fluid>> generateFluids() {
        return children.getFirst().fluids().stream().filter(h -> children.stream().allMatch(i -> i.fluids().contains(h)));
    }
    public boolean test(FluidStack stack) { return children.stream().allMatch(i -> i.test(stack)); }
    public boolean isSimple() { return children.stream().allMatch(FluidIngredient::isSimple); }
    public FluidIngredientType<?> getType() { return TYPE; }
    public boolean equals(Object other) { return other instanceof IntersectionFluidIngredient i && children.equals(i.children); }
    public int hashCode() { return children.hashCode(); }
}
