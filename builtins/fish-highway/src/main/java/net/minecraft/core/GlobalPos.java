package net.minecraft.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.World;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;

public record GlobalPos(Identifier dimension, BlockPos pos) {
    public static final Codec<GlobalPos> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("dimension").forGetter(GlobalPos::dimension),
            Codec.LONG.xmap(BlockPos::of, BlockPos::asLong).fieldOf("pos").forGetter(GlobalPos::pos)
    ).apply(i, GlobalPos::new));

    public static Identifier dimensionOf(World world) {
        int id = world.getDimensionId();
        var layout = Dimensions.layout();
        var key = layout == null ? null : layout.keys().get(id);
        return key != null ? key : Identifier.parse("mite:dimension/" + id);
    }

    public static GlobalPos of(World world, BlockPos pos) { return new GlobalPos(dimensionOf(world), pos); }
}
