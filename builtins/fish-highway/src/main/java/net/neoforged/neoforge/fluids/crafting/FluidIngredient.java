package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

public final class FluidIngredient implements java.util.function.Predicate<FluidStack> {
    private final FluidResource exact;
    private final TagKey<Fluid> tag;

    private FluidIngredient(FluidResource exact,TagKey<Fluid> tag) {
        this.exact=exact;
        this.tag=tag;
    }
    public static FluidIngredient of(Fluid fluid) { return of(FluidResource.of(fluid)); }
    public static FluidIngredient of(FluidResource resource) {
        if (resource.isEmpty()) throw new IllegalArgumentException("Empty ingredient");
        return new FluidIngredient(resource,null);
    }
    public static FluidIngredient of(TagKey<Fluid> tag) {
        return new FluidIngredient(null,java.util.Objects.requireNonNull(tag));
    }
    public boolean test(FluidStack stack) {
        return !stack.isEmpty() && (tag!=null ? stack.getFluid().is(tag) : exact.equals(FluidResource.of(stack)));
    }
    public static final Codec<FluidIngredient> CODEC=Codec.either(FluidResource.CODEC,
            Codec.STRING.fieldOf("tag").codec()).xmap(
            choice -> choice.map(FluidIngredient::of,id -> of(TagKey.create(Registries.FLUID,Identifier.parse(id)))),
            i -> i.tag==null ? com.mojang.datafixers.util.Either.left(i.exact)
                    : com.mojang.datafixers.util.Either.right(i.tag.identifier().toString()));
}
