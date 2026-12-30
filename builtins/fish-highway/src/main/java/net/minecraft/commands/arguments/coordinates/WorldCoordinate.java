package net.minecraft.commands.arguments.coordinates;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

public record WorldCoordinate(boolean relative, double value) {
    private static final char PREFIX_RELATIVE = '~';
    public static final SimpleCommandExceptionType ERROR_EXPECTED_DOUBLE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos.missing.double", "Expected double coordinate"));
    public static final SimpleCommandExceptionType ERROR_EXPECTED_INT =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos.missing.int", "Expected integer coordinate"));

    public double get(double base) {
        return this.relative ? this.value + base : this.value;
    }

    public static WorldCoordinate parseDouble(StringReader reader, boolean centerCorrect) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '^') {
            throw Vec3Argument.ERROR_MIXED_TYPE.createWithContext(reader);
        }
        if (!reader.canRead()) {
            throw ERROR_EXPECTED_DOUBLE.createWithContext(reader);
        }
        boolean relative = isRelative(reader);
        int start = reader.getCursor();
        double value = reader.canRead() && reader.peek() != ' ' ? reader.readDouble() : 0.0D;
        String raw = reader.getString().substring(start, reader.getCursor());
        if (relative && raw.isEmpty()) {
            return new WorldCoordinate(true, 0.0D);
        }
        if (!raw.contains(".") && !relative && centerCorrect) {
            value += 0.5D;
        }
        return new WorldCoordinate(relative, value);
    }

    public static WorldCoordinate parseInt(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '^') {
            throw Vec3Argument.ERROR_MIXED_TYPE.createWithContext(reader);
        }
        if (!reader.canRead()) {
            throw ERROR_EXPECTED_INT.createWithContext(reader);
        }
        boolean relative = isRelative(reader);
        double value;
        if (reader.canRead() && reader.peek() != ' ') {
            value = relative ? reader.readDouble() : reader.readInt();
        } else {
            value = 0.0D;
        }
        return new WorldCoordinate(relative, value);
    }

    public static boolean isRelative(StringReader reader) {
        if (reader.canRead() && reader.peek() == PREFIX_RELATIVE) {
            reader.skip();
            return true;
        }
        return false;
    }
}
