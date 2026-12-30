package net.neoforged.neoforge.fluids.crafting;

import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.core.component.DataComponentPatch;
import com.mojang.serialization.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.core.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import com.mojang.datafixers.util.Either;
import java.io.IOException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import static net.minecraft.core.registries.BuiltInRegistries.FLUID;
import static net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_INGREDIENT_TYPES;

public abstract class FluidIngredient implements java.util.function.Predicate<FluidStack> {
    @SuppressWarnings("unchecked")
    private static MapCodec<? extends FluidIngredient> codec(FluidIngredientType<?> type) {
        return ((MapCodec<FluidIngredient>) type.codec()).validate(i -> i.getType() == type
                ? DataResult.success(i) : DataResult.error(() -> "Mismatched fluid ingredient type"));
    }

    private static final Codec<FluidIngredient> CUSTOM = FLUID_INGREDIENT_TYPES.byNameCodec()
            .dispatch("neoforge:ingredient_type", FluidIngredient::getType, FluidIngredient::codec);
    public static final Codec<FluidIngredient> CODEC = Codec.either(CUSTOM,
            Codec.lazyInitialized(() -> SimpleFluidIngredient.CODEC)).xmap(
            e -> e.map(i -> i, i -> i), i -> i instanceof SimpleFluidIngredient simple ? Either.right(simple) : Either.left(i));

    public static final StreamCodec<RegistryFriendlyByteBuf,FluidIngredient> STREAM_CODEC = RegistryFriendlyByteBuf.nested(StreamCodec.ofChecked((buf, value) -> {
        var type = value.getType();
        buf.writeIdentifier(FLUID_INGREDIENT_TYPES.getResourceKeyOrThrow(type).identifier());
        write(buf, type, value);
    }, buf -> {
        var type = FLUID_INGREDIENT_TYPES.getValueOrThrow(buf.readIdentifier());
        if (!(type.streamCodec().decode(buf) instanceof FluidIngredient value) || value.getType() != type)
            throw new IOException("Mismatched fluid ingredient type");
        return value;
    }));
    public static final StreamCodec<RegistryFriendlyByteBuf,Optional<FluidIngredient>> OPTIONAL_STREAM_CODEC =
            ByteBufCodecs.optional(STREAM_CODEC);

    @SuppressWarnings("unchecked")
    private static <T> void write(RegistryFriendlyByteBuf buf, FluidIngredientType<T> type, FluidIngredient value)
            throws IOException {
        type.streamCodec().encode(buf, (T)value);
    }

    protected abstract Stream<Holder<Fluid>> generateFluids();
    public final List<Holder<Fluid>> fluids() { return generateFluids().distinct().toList(); }
    public abstract boolean isSimple();
    public abstract FluidIngredientType<?> getType();
    public abstract boolean test(FluidStack stack);
    public static FluidIngredient of(Fluid... values) { return of(Arrays.stream(values)); }
    public static FluidIngredient of(Stream<Fluid> values) { return of(HolderSet.direct(values.map(FLUID::wrapAsHolder).toList())); }
    public static FluidIngredient of(HolderSet<Fluid> values) { return new SimpleFluidIngredient(values); }
    public static FluidIngredient of(FluidStack... stacks) {
        return of(Arrays.stream(stacks).map(FluidStack::getFluid));
    }
    public static FluidIngredient of(FluidResource resource) {
        if (resource.isEmpty()) throw new IllegalArgumentException("Empty ingredient");
        return DataComponentFluidIngredient.of(true, resource.toStack(1));
    }
    public static FluidIngredient of(TagKey<Fluid> tag) { return of(FLUID.get(tag).orElseThrow()); }
    public static SlotDisplay displayForSingleFluid(Holder<Fluid> holder) {
        return new SlotDisplay(List.of(SlotDisplay.fluid(holder.value(), DataComponentPatch.EMPTY)));
    }

    public SlotDisplay display() {
        return new SlotDisplay(fluids().stream().map(h -> SlotDisplay.fluid(h.value(), DataComponentPatch.EMPTY)).toList());
    }
}
