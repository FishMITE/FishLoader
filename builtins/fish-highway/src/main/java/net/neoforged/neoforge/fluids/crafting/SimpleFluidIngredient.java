package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.codec.ByteBufCodecs;
import static net.minecraft.core.registries.BuiltInRegistries.FLUID;

public final class SimpleFluidIngredient extends FluidIngredient {
    public static final Codec<SimpleFluidIngredient> CODEC = RegistryCodecs.homogeneousList(FLUID.key())
            .xmap(SimpleFluidIngredient::new, SimpleFluidIngredient::values);
    public static final FluidIngredientType<SimpleFluidIngredient> TYPE = new FluidIngredientType<>(
            CODEC.fieldOf("fluids"), ByteBufCodecs.holderSet(FLUID.key()).map(SimpleFluidIngredient::new, SimpleFluidIngredient::values));
    private final HolderSet<Fluid> values;
    public SimpleFluidIngredient(HolderSet<Fluid> values) {
        if (values.stream().anyMatch(h -> h.value().isEmpty())) throw new IllegalArgumentException("Empty fluid");
        this.values = values;
    }
    public HolderSet<Fluid> values() { return values; }
    public Stream<Holder<Fluid>> generateFluids() { return values.stream(); }
    public boolean test(FluidStack stack) {
        return stack != null && !stack.isEmpty() && values.contains(FLUID.wrapAsHolder(stack.getFluid()));
    }
    public boolean isSimple() { return true; }
    public FluidIngredientType<?> getType() { return TYPE; }
    public int hashCode() { return values.hashCode(); }
    public boolean equals(Object other) { return other instanceof SimpleFluidIngredient i && values.equals(i.values); }
}
