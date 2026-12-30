package net.neoforged.neoforge.transfer.fluid;

import com.mojang.serialization.*;
import org.moddedmite.fishloader.builtin.highway.game.network.ComponentNetwork;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.NBTTagCompound;
import net.minecraft.core.Holder;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.resource.DataComponentHolderResource;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ComponentSerialization;

public final class FluidResource implements DataComponentHolderResource<Fluid> {
    public static final FluidResource EMPTY = new FluidResource(Fluids.EMPTY, DataComponentPatch.EMPTY);
    private static final Codec<DataComponentPatch> PATCH = Codec.PASSTHROUGH.comapFlatMap(input -> {
        try {
            if (!(input.convert(NbtOps.INSTANCE).getValue() instanceof NBTTagCompound data))
                return DataResult.error(() -> "Expected fluid component compound");
            var root = new NBTTagCompound();
            root.setCompoundTag("components", (NBTTagCompound) data.copy());
            return DataResult.success(ComponentSerialization.read(root));
        } catch (RuntimeException ex) {
            return DataResult.error(() -> "Invalid fluid components: " + ex.getMessage());
        }
    }, patch -> {
        var root = new NBTTagCompound();
        ComponentSerialization.write(root, patch);
        return new Dynamic<>(NbtOps.INSTANCE, root.getCompoundTag("components"));
    });

    public static final MapCodec<FluidResource> MAP_CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
                    Codec.lazyInitialized(() -> BuiltInRegistries.FLUID.byNameCodec()).validate(fluid -> fluid.isEmpty()
                            ? DataResult.error(() -> "Empty fluid") : DataResult.success(fluid))
                            .fieldOf("id").forGetter(FluidResource::getFluid),
                    PATCH.optionalFieldOf("components", DataComponentPatch.EMPTY).forGetter(FluidResource::getComponentsPatch)
            ).apply(b, FluidResource::of));
    public static final Codec<FluidResource> CODEC = MAP_CODEC.codec();
    public static final Codec<FluidResource> OPTIONAL_CODEC = CODEC.optionalFieldOf("fluid", EMPTY).codec();

    public static final StreamCodec<RegistryFriendlyByteBuf,FluidResource> OPTIONAL_STREAM_CODEC = StreamCodec.ofChecked((buf, value) -> {
        buf.writeIdentifier(BuiltInRegistries.FLUID.getResourceKeyOrThrow(value.fluid).identifier());
        if (!value.isEmpty()) ComponentNetwork.write(buf.output(), value.patch);
    }, buf -> {
        var fluid = BuiltInRegistries.FLUID.getValueOrThrow(buf.readIdentifier());
        return fluid.isEmpty() ? EMPTY : of(fluid, ComponentNetwork.read(buf.input()));
    });
    public static final StreamCodec<RegistryFriendlyByteBuf,FluidResource> STREAM_CODEC = StreamCodec.ofChecked((buf, value) -> {
        if (value.isEmpty()) throw new IOException("Empty FluidResource");
        OPTIONAL_STREAM_CODEC.encode(buf, value);
    }, buf -> {
        var value = OPTIONAL_STREAM_CODEC.decode(buf);
        if (value.isEmpty()) throw new IOException("Empty FluidResource");
        return value;
    });

    private final Fluid fluid;
    private final DataComponentPatch patch;
    private final DataComponentMap components;

    private FluidResource(Fluid fluid, DataComponentPatch patch) {
        this.fluid = Objects.requireNonNull(fluid);
        var map = new PatchedDataComponentMap(DataComponentMap.EMPTY);
        map.applyPatch(patch);
        this.patch = map.asPatch();
        components = DataComponentMap.builder().addAll(map).build();
    }

    public static FluidResource of(Fluid fluid) { return of(fluid, DataComponentPatch.EMPTY); }
    public static FluidResource of(Fluid fluid, DataComponentPatch patch) {
        return fluid.isEmpty() ? EMPTY : new FluidResource(fluid, patch);
    }
    public static FluidResource of(Holder<Fluid> fluid) { return of(fluid.value()); }
    public static FluidResource of(Holder<Fluid> fluid, DataComponentPatch patch) { return of(fluid.value(), patch); }
    public static FluidResource of(FluidStack stack) {
        return stack.isEmpty() ? EMPTY : of(stack.getFluid(), stack.getComponentsPatch());
    }
    public Fluid getFluid() { return fluid; }
    public Fluid value() { return fluid; }
    public boolean is(Fluid type) { return fluid == type; }
    public Holder<Fluid> typeHolder() { return BuiltInRegistries.FLUID.wrapAsHolder(fluid); }
    public boolean isEmpty() { return fluid.isEmpty(); }
    public DataComponentMap getComponents() { return components; }
    public DataComponentPatch getComponentsPatch() { return patch; }
    public boolean isComponentsPatchEmpty() { return patch.isEmpty(); }
    public FluidResource withMergedPatch(DataComponentPatch changes) {
        var map = new PatchedDataComponentMap(DataComponentMap.EMPTY);
        map.applyPatch(patch);
        map.applyPatch(changes);
        return of(fluid, map.asPatch());
    }
    public <D> FluidResource with(DataComponentType<D> type, D value) {
        return value == null ? without(type) : withMergedPatch(DataComponentPatch.builder().set(type, value).build());
    }
    public <D> FluidResource with(Supplier<? extends DataComponentType<D>> type, D value) {
        return with(type.get(), value);
    }
    public FluidResource without(DataComponentType<?> type) {
        return withMergedPatch(DataComponentPatch.builder().remove(type).build());
    }
    public FluidResource without(Supplier<? extends DataComponentType<?>> type) { return without(type.get()); }
    public FluidStack toStack(int amount) {
        return amount <= 0 || isEmpty() ? FluidStack.EMPTY : new FluidStack(fluid, amount, patch);
    }
    public boolean matches(FluidStack stack) {
        return stack.isEmpty() ? isEmpty() : fluid == stack.getFluid() && patch.equals(stack.getComponentsPatch());
    }
    public boolean equals(Object other) {
        return other instanceof FluidResource r && fluid == r.fluid && patch.equals(r.patch);
    }
    public int hashCode() { return 31 * fluid.hashCode() + patch.hashCode(); }
}
