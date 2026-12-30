package net.neoforged.neoforge.fluids.crafting;

import com.mojang.serialization.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.codec.ByteBufCodecs;
import static net.minecraft.core.registries.BuiltInRegistries.FLUID;

public final class SimpleFluidIngredient extends FluidIngredient {
    public static final Codec<SimpleFluidIngredient> CODEC = net.minecraft.util.ExtraCodecs.nonEmptyHolderSet(RegistryCodecs.holderSet(FLUID.key()))
            .xmap(SimpleFluidIngredient::new, SimpleFluidIngredient::fluidSet);
    public static final FluidIngredientType<SimpleFluidIngredient> TYPE = new FluidIngredientType<>(
            CODEC.fieldOf("fluids"), ByteBufCodecs.holderSet(FLUID.key()).map(SimpleFluidIngredient::new, SimpleFluidIngredient::fluidSet));
    private final HolderSet<Fluid> values;
    public SimpleFluidIngredient(HolderSet<Fluid> values) {
        if (values.isImmediatelyResolvable()) {
            values.unwrap().ifRight(list -> {
                if (list.isEmpty()) throw new UnsupportedOperationException("Fluid ingredients can't be empty!");
                if (list.stream().anyMatch(h -> h.value().isEmpty()))
                    throw new UnsupportedOperationException("Fluid ingredients can't contain the empty fluid");
            });
        }
        this.values = values;
    }
    public HolderSet<Fluid> fluidSet() { return values; }
    public Stream<Holder<Fluid>> generateFluids() { return values.stream(); }
    public boolean test(FluidStack stack) {
        return stack != null && !stack.isEmpty() && values.contains(stack.typeHolder());
    }
    public boolean isSimple() { return true; }
    public FluidIngredientType<?> getType() { return TYPE; }
    public int hashCode() { return values.hashCode(); }
    public boolean equals(Object other) { return other instanceof SimpleFluidIngredient i && values.equals(i.values); }
}
