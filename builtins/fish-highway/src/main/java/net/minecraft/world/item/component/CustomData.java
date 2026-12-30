package net.minecraft.world.item.component;

import com.mojang.serialization.*;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTTagCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.StreamCodec;

/** Immutable snapshot of the unclaimed part of an R196 stack tag. */
public final class CustomData {
    public static final Codec<CustomData> CODEC = Codec.PASSTHROUGH.comapFlatMap(input ->
            input.convert(NbtOps.INSTANCE).getValue() instanceof NBTTagCompound tag
                    ? DataResult.success(of(tag)) : DataResult.error(() -> "Expected compound"),
            data -> new Dynamic<>(NbtOps.INSTANCE, data.copyTag()));
    public static final StreamCodec<StreamCodec.IO, CustomData> STREAM_CODEC = StreamCodec.ofChecked(
            (io, value) -> CompressedStreamTools.write(value.tag, io.output()),
            io -> of(CompressedStreamTools.read(io.input())));
    private final NBTTagCompound tag;

    private CustomData(NBTTagCompound tag) {
        this.tag = tag;
        tag.setName("");
    }

    public static CustomData of(NBTTagCompound tag) {
        return new CustomData((NBTTagCompound) tag.copy());
    }

    public NBTTagCompound copyTag() { return (NBTTagCompound) tag.copy(); }
    public boolean equals(Object other) { return other instanceof CustomData data && tag.equals(data.tag); }
    public int hashCode() { return tag.hashCode(); }
}
