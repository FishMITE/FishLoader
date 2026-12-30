package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

public final class CompoundFluidIngredient extends FluidIngredient {
    public static final MapCodec<CompoundFluidIngredient> CODEC = FluidIngredient.CODEC.listOf().fieldOf("children")
            .xmap(CompoundFluidIngredient::new, CompoundFluidIngredient::children);
    public static final FluidIngredientType<CompoundFluidIngredient> TYPE = new FluidIngredientType<>(CODEC,
            net.minecraft.network.codec.ByteBufCodecs.list(FluidIngredient.STREAM_CODEC, 65535)
                    .map(CompoundFluidIngredient::new, CompoundFluidIngredient::children));
    private final List<FluidIngredient> children;
    public CompoundFluidIngredient(List<? extends FluidIngredient> children) {
        this.children = List.copyOf(children);
        if (children.isEmpty()) throw new IllegalArgumentException("Expected children");
    }
    public static FluidIngredient of(FluidIngredient... values) { return of(List.of(values)); }
    public static FluidIngredient of(List<FluidIngredient> values) {
        return values.size() == 1 ? values.getFirst() : new CompoundFluidIngredient(values);
    }
    public List<FluidIngredient> children() { return children; }
    public Stream<Holder<Fluid>> generateFluids() {
        return children.stream().flatMap(i -> i.fluids().stream());
    }
    public boolean test(FluidStack stack) { return children.stream().anyMatch(i -> i.test(stack)); }
    public boolean isSimple() { return children.stream().allMatch(FluidIngredient::isSimple); }
    public FluidIngredientType<?> getType() { return TYPE; }
    public boolean equals(Object other) { return other instanceof CompoundFluidIngredient i && children.equals(i.children); }
    public int hashCode() { return children.hashCode(); }
}
