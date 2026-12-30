package net.neoforged.neoforge.fluids;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import java.io.IOException;
import java.util.Objects;
import net.minecraft.core.Holder;
import net.minecraft.core.component.*;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.TransferPreconditions;

public final class FluidStack implements FluidInstance, MutableDataComponentHolder {
    public static final FluidStack EMPTY = new FluidStack(Fluids.EMPTY, 0);
    public static final MapCodec<FluidStack> MAP_CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
            FluidResource.MAP_CODEC.forGetter(FluidResource::of),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount").forGetter(FluidStack::getAmount)
    ).apply(b, FluidResource::toStack));
    public static final Codec<FluidStack> CODEC = MAP_CODEC.codec();

    public static Codec<FluidStack> fixedAmountCodec(int amount) {
        if (amount <= 0) throw new IllegalArgumentException("Expected a positive amount");
        return FluidResource.CODEC.xmap(r -> r.toStack(amount), FluidResource::of);
    }

    // Empty tanks must encode a real compound too, since R196 rejects end tags in lists.
    private record Stored(FluidResource fluid, int amount) {}
    public static final Codec<FluidStack> OPTIONAL_CODEC = RecordCodecBuilder.<Stored>create(b -> b.group(
            FluidResource.CODEC.optionalFieldOf("fluid", FluidResource.EMPTY).forGetter(Stored::fluid),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("amount").forGetter(Stored::amount)
    ).apply(b, Stored::new)).comapFlatMap(value -> value.fluid.isEmpty() == (value.amount == 0)
            ? DataResult.success(value.fluid.toStack(value.amount))
            : DataResult.error(() -> "Inconsistent fluid amount"),
            stack -> new Stored(FluidResource.of(stack), stack.getAmount()));

    public static final StreamCodec<RegistryFriendlyByteBuf,FluidStack> OPTIONAL_STREAM_CODEC = StreamCodec.ofChecked((buf, value) -> {
        buf.writeVarInt(value.getAmount());
        if (!value.isEmpty()) FluidResource.STREAM_CODEC.encode(buf, FluidResource.of(value));
    }, buf -> {
        int amount = buf.readVarInt();
        if (amount < 0) throw new IOException("Negative fluid amount");
        return amount == 0 ? EMPTY : FluidResource.STREAM_CODEC.decode(buf).toStack(amount);
    });
    public static final StreamCodec<RegistryFriendlyByteBuf,FluidStack> STREAM_CODEC = StreamCodec.ofChecked((buf, value) -> {
        if (value.isEmpty()) throw new IOException("Empty FluidStack");
        OPTIONAL_STREAM_CODEC.encode(buf, value);
    }, buf -> {
        var value = OPTIONAL_STREAM_CODEC.decode(buf);
        if (value.isEmpty()) throw new IOException("Empty FluidStack");
        return value;
    });

    private final Fluid fluid;
    private int amount;
    private final PatchedDataComponentMap data = new PatchedDataComponentMap(DataComponentMap.EMPTY);

    public FluidStack(Fluid fluid, int amount) { this(fluid, amount, DataComponentPatch.EMPTY); }
    public FluidStack(Holder<Fluid> fluid, int amount) { this(fluid.value(), amount); }
    public FluidStack(Holder<Fluid> fluid, int amount, DataComponentPatch patch) {
        this(fluid.value(), amount, patch);
    }
    public FluidStack(Fluid fluid, int amount, DataComponentPatch patch) {
        this.fluid = Objects.requireNonNull(fluid);
        TransferPreconditions.checkNonNegative(amount);
        this.amount = amount;
        data.applyPatch(patch);
    }

    public boolean isEmpty() { return fluid.isEmpty() || amount == 0; }
    public java.util.List<String> getTooltip(net.neoforged.neoforge.common.tooltip.TooltipContext context) {
        var lines = new java.util.ArrayList<String>();
        if (!isEmpty()) {
            lines.add(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid) + " " + getAmount() + " mB");
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                    new net.neoforged.neoforge.event.entity.player.FluidTooltipEvent(this, context, lines));
        }
        return lines;
    }

    public Fluid getFluid() { return isEmpty() ? Fluids.EMPTY : fluid; }
    public int getAmount() { return isEmpty() ? 0 : amount; }
    public void setAmount(int value) {
        TransferPreconditions.checkNonNegative(value);
        if (this != EMPTY) amount = value;
    }
    public void grow(int delta) { setAmount(Math.addExact(amount, delta)); }
    public void shrink(int delta) { setAmount(Math.max(0, Math.subtractExact(amount, delta))); }
    public FluidStack split(int requested) {
        TransferPreconditions.checkNonNegative(requested);
        int taken = Math.min(requested, getAmount());
        var result = copyWithAmount(taken);
        shrink(taken);
        return result;
    }
    public FluidStack copyAndClear() { return split(getAmount()); }
    public boolean isComponentsPatchEmpty() { return data.asPatch().isEmpty(); }
    public static boolean matches(FluidStack a, FluidStack b) {
        return a.getAmount() == b.getAmount() && isSameFluidSameComponents(a, b);
    }
    public static boolean isSameFluid(FluidStack a, FluidStack b) { return a.getFluid() == b.getFluid(); }
    public static boolean isSameFluidSameComponents(FluidStack a, FluidStack b) {
        return isSameFluid(a, b) && (a.isEmpty() || a.getComponentsPatch().equals(b.getComponentsPatch()));
    }
    public FluidStack copy() { return copyWithAmount(getAmount()); }
    public FluidStack copyWithAmount(int count) {
        return isEmpty() || count <= 0 ? EMPTY : new FluidStack(fluid, count, data.asPatch());
    }
    public DataComponentMap highway$view() { return this == EMPTY ? DataComponentMap.EMPTY : data; }
    public PatchedDataComponentMap highway$mutable() {
        if (this == EMPTY) throw new UnsupportedOperationException("Empty fluid stack");
        return data;
    }
}
