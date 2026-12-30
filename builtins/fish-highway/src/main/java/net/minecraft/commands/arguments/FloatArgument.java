package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import net.minecraft.network.codec.StreamCodec;

public record FloatArgument(float min, float max) implements SerializableArgument.ContextFree<Float> {
    private static final int FLAG_MIN = 1;
    private static final int FLAG_MAX = 2;

    public static final SerializableArgument.Type<FloatArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.FLOAT.optionalFieldOf("min", -Float.MAX_VALUE).forGetter(FloatArgument::min),
                    Codec.FLOAT.optionalFieldOf("max", Float.MAX_VALUE).forGetter(FloatArgument::max)
            ).apply(i, FloatArgument::new)),
            StreamCodec.ofIO((out, v) -> {
                int flags = (v.min != -Float.MAX_VALUE ? FLAG_MIN : 0) | (v.max != Float.MAX_VALUE ? FLAG_MAX : 0);
                out.writeByte(flags);
                if ((flags & FLAG_MIN) != 0) out.writeFloat(v.min);
                if ((flags & FLAG_MAX) != 0) out.writeFloat(v.max);
            }, in -> {
                int flags = in.readByte();
                float min = (flags & FLAG_MIN) != 0 ? in.readFloat() : -Float.MAX_VALUE;
                float max = (flags & FLAG_MAX) != 0 ? in.readFloat() : Float.MAX_VALUE;
                return new FloatArgument(min, max);
            })
    );

    public static ArgumentType<Float> floatArg() {
        return floatArg(-Float.MAX_VALUE, Float.MAX_VALUE);
    }

    public static ArgumentType<Float> floatArg(float min) {
        return floatArg(min, Float.MAX_VALUE);
    }

    public static ArgumentType<Float> floatArg(float min, float max) {
        return new FloatArgument(min, max).toBrigadier();
    }

    public static float getFloat(CommandContext<?> context, String name) {
        return context.getArgument(name, Float.class);
    }

    @Override
    public Float parse(StringReader reader) throws CommandSyntaxException {
        return FloatArgumentType.floatArg(this.min, this.max).parse(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return FloatArgumentType.floatArg(this.min, this.max).getExamples();
    }

    @Override
    public SerializableArgument.Type<FloatArgument> type() {
        return TYPE;
    }
}
