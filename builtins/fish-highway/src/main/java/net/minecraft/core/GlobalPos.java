package net.minecraft.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.World;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

public record GlobalPos(Identifier dimension, BlockPos pos) {
    public static final Codec<GlobalPos> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("dimension").forGetter(GlobalPos::dimension),
            Codec.LONG.xmap(BlockPos::of, BlockPos::asLong).fieldOf("pos").forGetter(GlobalPos::pos)
    ).apply(i, GlobalPos::new));

    public static final StreamCodec<StreamCodec.IO, GlobalPos> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, GlobalPos::dimension,
            BlockPos.STREAM_CODEC, GlobalPos::pos,
            GlobalPos::new);

    public static Identifier dimensionOf(World world) {
        int id = world.getDimensionId();
        var layout = Dimensions.layout();
        var key = layout == null ? null : layout.keys().get(id);
        return key != null ? key : Identifier.parse("mite:dimension/" + id);
    }

    public static GlobalPos of(Identifier dimension, BlockPos pos) { return new GlobalPos(dimension, pos); }

    public boolean isCloseEnough(Identifier dimension, BlockPos other, int distance) {
        return this.dimension.equals(dimension) && Math.abs((long) pos.getX() - other.getX()) <= distance
                && Math.abs((long) pos.getY() - other.getY()) <= distance
                && Math.abs((long) pos.getZ() - other.getZ()) <= distance;
    }

    public static GlobalPos of(World world, BlockPos pos) { return new GlobalPos(dimensionOf(world), pos); }
}
