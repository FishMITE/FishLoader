package net.neoforged.neoforge.fluids.crafting;

import net.minecraft.advancements.criterion.DataComponentMatchers;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.common.crafting.IngredientComponents;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.codec.RegistryCodecs;
import static net.minecraft.core.registries.BuiltInRegistries.FLUID;

public final class DataComponentFluidIngredient extends FluidIngredient {
    private final HolderSet<Fluid> fluidSet;
    private final DataComponentPatch components;
    private final boolean isStrict;
    private final DataComponentMatchers predicates;
    public DataComponentMatchers predicates() { return predicates; }
    public DataComponentFluidIngredient(HolderSet<Fluid> fluids, DataComponentPatch components, boolean strict) {
        this(fluids, components, strict, DataComponentMatchers.ANY);
    }
    public DataComponentFluidIngredient(HolderSet<Fluid> fluids, DataComponentPatch components, boolean strict,
                                        DataComponentMatchers predicates) {
        if (!predicates.exact().isEmpty()) throw new IllegalArgumentException("Use the component patch for exact matches");
        this.predicates = predicates;
        this.fluidSet = fluids;
        this.components = components;
        this.isStrict = strict;
    }
    public HolderSet<Fluid> fluidSet() { return fluidSet; }
    public DataComponentPatch components() { return components; }
    public boolean isStrict() { return isStrict; }
    public boolean equals(Object other) {
        return other instanceof DataComponentFluidIngredient i && fluidSet.equals(i.fluidSet) && components.equals(i.components) && isStrict == i.isStrict
                && predicates.equals(i.predicates);
    }
    public int hashCode() { return java.util.Objects.hash(fluidSet, components, isStrict, predicates); }
    public static final MapCodec<DataComponentFluidIngredient> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            RegistryCodecs.homogeneousList(FLUID.key()).fieldOf("fluids").forGetter(DataComponentFluidIngredient::fluidSet),
            IngredientComponents.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(DataComponentFluidIngredient::components),
            Codec.BOOL.optionalFieldOf("strict", false).forGetter(DataComponentFluidIngredient::isStrict),
            DataComponentMatchers.PREDICATES.optionalFieldOf("predicates", DataComponentMatchers.ANY)
                    .forGetter(DataComponentFluidIngredient::predicates)
    ).apply(b, DataComponentFluidIngredient::new));
    public static final FluidIngredientType<DataComponentFluidIngredient> TYPE = new FluidIngredientType<>(CODEC,
            StreamCodec.composite(ByteBufCodecs.holderSet(FLUID.key()), DataComponentFluidIngredient::fluidSet,
                    IngredientComponents.STREAM_CODEC, DataComponentFluidIngredient::components,
                    ByteBufCodecs.BOOL, DataComponentFluidIngredient::isStrict,
                    IngredientComponents.PREDICATE_STREAM_CODEC, DataComponentFluidIngredient::predicates,
                    DataComponentFluidIngredient::new));
    public FluidIngredientType<DataComponentFluidIngredient> getType() { return TYPE; }
    public boolean isSimple() { return false; }
    public Stream<Holder<Fluid>> generateFluids() { return fluidSet.stream(); }
    public boolean test(FluidStack stack) {
        return stack != null && !stack.isEmpty() && fluidSet.contains(FLUID.wrapAsHolder(stack.getFluid()))
                && IngredientComponents.matchesPatch(components, stack.getComponents(), isStrict, predicates)
                && (predicates.isEmpty() || predicates.test(stack, HighwayResourceReload.currentRegistries()));
    }
    public static FluidIngredient of(DataComponentMatchers matchers, Fluid... fluids) {
        return new DataComponentFluidIngredient(HolderSet.direct(Stream.of(fluids).map(FLUID::wrapAsHolder).toList()),
                matchers.exact().asPatch(), false, new DataComponentMatchers(DataComponentExactPredicate.EMPTY, matchers.partial()));
    }
    public static FluidIngredient of(boolean strict, FluidStack stack) {
        return of(strict, stack.getComponents(), stack.getFluid());
    }
    public static <T> FluidIngredient of(boolean strict, DataComponentType<? super T> type, T value, Fluid... values) {
        return of(strict, DataComponentPatch.builder().set(type, value).build(), values);
    }
    public static FluidIngredient of(boolean strict, DataComponentMap map, Fluid... values) {
        return of(strict, IngredientComponents.copy(map), values);
    }
    public static FluidIngredient of(boolean strict, DataComponentPatch patch, Fluid... values) {
        return of(strict, patch, HolderSet.direct(Stream.of(values).map(FLUID::wrapAsHolder).toList()));
    }
    public static FluidIngredient of(boolean strict, DataComponentPatch patch, HolderSet<Fluid> values) {
        return new DataComponentFluidIngredient(values, patch, strict);
    }
    public SlotDisplay display() {
        return new SlotDisplay(fluids().stream().map(h -> SlotDisplay.fluid(h.value(), components)).toList());
    }
}
