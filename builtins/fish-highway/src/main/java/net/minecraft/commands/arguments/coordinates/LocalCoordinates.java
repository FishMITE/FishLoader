package net.minecraft.commands.arguments.coordinates;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandSourceStack;

public record LocalCoordinates(double left, double up, double forwards) implements Coordinates {
    private static final char PREFIX_LOCAL = '^';

    @Override
    public Vec3 getPosition(CommandSourceStack source) {
        Vec3 base = source.getPosition();
        double yawRad = Math.toRadians(source.getYaw() + 90.0F);
        double pitchRad = Math.toRadians(-source.getPitch());
        double pitchUpRad = Math.toRadians(-source.getPitch() + 90.0F);

        double cosYaw = Math.cos(yawRad);
        double sinYaw = Math.sin(yawRad);
        double cosPitch = Math.cos(pitchRad);
        double sinPitch = Math.sin(pitchRad);
        double cosPitchUp = Math.cos(pitchUpRad);
        double sinPitchUp = Math.sin(pitchUpRad);

        // Forward vector
        double fx = cosYaw * cosPitch;
        double fy = sinPitch;
        double fz = sinYaw * cosPitch;
        // Up vector
        double ux = cosYaw * cosPitchUp;
        double uy = sinPitchUp;
        double uz = sinYaw * cosPitchUp;
        // Left vector = up x forward (negated for Minecraft's right-handed local axes)
        double lx = -(uy * fz - uz * fy);
        double ly = -(uz * fx - ux * fz);
        double lz = -(ux * fy - uy * fx);

        double dx = fx * this.forwards + ux * this.up + lx * this.left;
        double dy = fy * this.forwards + uy * this.up + ly * this.left;
        double dz = fz * this.forwards + uz * this.up + lz * this.left;
        return Vec3.createVectorHelper(base.xCoord + dx, base.yCoord + dy, base.zCoord + dz);
    }

    @Override
    public float[] getRotation(CommandSourceStack source) {
        return new float[]{source.getYaw(), source.getPitch()};
    }

    @Override
    public boolean isXRelative() {
        return true;
    }

    @Override
    public boolean isYRelative() {
        return true;
    }

    @Override
    public boolean isZRelative() {
        return true;
    }

    public static LocalCoordinates parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        double left = readDouble(reader, start);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        double up = readDouble(reader, start);
        if (!reader.canRead() || reader.peek() != ' ') {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_NOT_COMPLETE.createWithContext(reader);
        }
        reader.skip();
        double forwards = readDouble(reader, start);
        return new LocalCoordinates(left, up, forwards);
    }

    private static double readDouble(StringReader reader, int start) throws CommandSyntaxException {
        if (!reader.canRead()) {
            throw WorldCoordinate.ERROR_EXPECTED_DOUBLE.createWithContext(reader);
        }
        if (reader.peek() != PREFIX_LOCAL) {
            reader.setCursor(start);
            throw Vec3Argument.ERROR_MIXED_TYPE.createWithContext(reader);
        }
        reader.skip();
        return reader.canRead() && reader.peek() != ' ' ? reader.readDouble() : 0.0D;
    }
}
