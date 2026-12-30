package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import net.minecraft.network.codec.StreamCodec;

public record DoubleArgument(double min, double max) implements SerializableArgument.ContextFree<Double> {
    private static final int FLAG_MIN = 1;
    private static final int FLAG_MAX = 2;

    public static final SerializableArgument.Type<DoubleArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.DOUBLE.optionalFieldOf("min", -Double.MAX_VALUE).forGetter(DoubleArgument::min),
                    Codec.DOUBLE.optionalFieldOf("max", Double.MAX_VALUE).forGetter(DoubleArgument::max)
            ).apply(i, DoubleArgument::new)),
            StreamCodec.ofIO((out, v) -> {
                int flags = (v.min != -Double.MAX_VALUE ? FLAG_MIN : 0) | (v.max != Double.MAX_VALUE ? FLAG_MAX : 0);
                out.writeByte(flags);
                if ((flags & FLAG_MIN) != 0) out.writeDouble(v.min);
                if ((flags & FLAG_MAX) != 0) out.writeDouble(v.max);
            }, in -> {
                int flags = in.readByte();
                double min = (flags & FLAG_MIN) != 0 ? in.readDouble() : -Double.MAX_VALUE;
                double max = (flags & FLAG_MAX) != 0 ? in.readDouble() : Double.MAX_VALUE;
                return new DoubleArgument(min, max);
            })
    );

    public static ArgumentType<Double> doubleArg() {
        return doubleArg(-Double.MAX_VALUE, Double.MAX_VALUE);
    }

    public static ArgumentType<Double> doubleArg(double min) {
        return doubleArg(min, Double.MAX_VALUE);
    }

    public static ArgumentType<Double> doubleArg(double min, double max) {
        return new DoubleArgument(min, max).toBrigadier();
    }

    public static double getDouble(CommandContext<?> context, String name) {
        return context.getArgument(name, Double.class);
    }

    @Override
    public Double parse(StringReader reader) throws CommandSyntaxException {
        return DoubleArgumentType.doubleArg(this.min, this.max).parse(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return DoubleArgumentType.doubleArg(this.min, this.max).getExamples();
    }

    @Override
    public SerializableArgument.Type<DoubleArgument> type() {
        return TYPE;
    }
}
