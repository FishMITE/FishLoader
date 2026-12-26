package net.minecraft.commands.arguments.coordinates;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandSourceStack;

public record WorldCoordinates(WorldCoordinate x, WorldCoordinate y, WorldCoordinate z) implements Coordinates {
    @Override
    public Vec3 getPosition(CommandSourceStack source) {
        Vec3 base = source.getPosition();
        return Vec3.createVectorHelper(
                this.x.get(base.xCoord),
                this.y.get(base.yCoord),
                this.z.get(base.zCoord)
        );
    }

    @Override
    public float[] getRotation(CommandSourceStack source) {
        return new float[]{
                (float) this.x.get(source.getYaw()),
                (float) this.y.get(source.getPitch())
        };
    }

    @Override
    public boolean isXRelative() {
        return this.x.relative();
    }

    @Override
    public boolean isYRelative() {
        return this.y.relative();
    }

    @Override
    public boolean isZRelative() {
        return this.z.relative();
    }

    public static WorldCoordinates parseInt(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        WorldCoordinate x = WorldCoordinate.parseInt(reader);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate y = WorldCoordinate.parseInt(reader);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate z = WorldCoordinate.parseInt(reader);
        return new WorldCoordinates(x, y, z);
    }

    public static WorldCoordinates parseDouble(StringReader reader, boolean centerCorrect) throws CommandSyntaxException {
        int start = reader.getCursor();
        WorldCoordinate x = WorldCoordinate.parseDouble(reader, centerCorrect);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate y = WorldCoordinate.parseDouble(reader, false);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate z = WorldCoordinate.parseDouble(reader, centerCorrect);
        return new WorldCoordinates(x, y, z);
    }

    public static WorldCoordinates parseVec2(StringReader reader, boolean centerCorrect) throws CommandSyntaxException {
        int start = reader.getCursor();
        WorldCoordinate x = WorldCoordinate.parseDouble(reader, centerCorrect);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec2Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate z = WorldCoordinate.parseDouble(reader, centerCorrect);
        return new WorldCoordinates(x, new WorldCoordinate(true, 0.0D), z);
    }

    public static WorldCoordinates parseRotation(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        WorldCoordinate yaw = WorldCoordinate.parseDouble(reader, false);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw RotationArgument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        WorldCoordinate pitch = WorldCoordinate.parseDouble(reader, false);
        return new WorldCoordinates(yaw, pitch, new WorldCoordinate(true, 0.0D));
    }
}
