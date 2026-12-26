package net.minecraft.commands.arguments.coordinates;

import net.minecraft.ChunkCoordinates;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandSourceStack;

public interface Coordinates {
    Vec3 getPosition(CommandSourceStack source);

    float[] getRotation(CommandSourceStack source);

    default ChunkCoordinates getBlockPos(CommandSourceStack source) {
        Vec3 pos = this.getPosition(source);
        return new ChunkCoordinates(
                (int) Math.floor(pos.xCoord),
                (int) Math.floor(pos.yCoord),
                (int) Math.floor(pos.zCoord)
        );
    }

    boolean isXRelative();

    boolean isYRelative();

    boolean isZRelative();
}
