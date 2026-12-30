package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import net.minecraft.network.codec.StreamCodec;

public record IntegerArgument(int min, int max) implements SerializableArgument.ContextFree<Integer> {
    private static final int FLAG_MIN = 1;
    private static final int FLAG_MAX = 2;

    public static final SerializableArgument.Type<IntegerArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(IntegerArgument::min),
                    Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(IntegerArgument::max)
            ).apply(i, IntegerArgument::new)),
            StreamCodec.ofIO((out, v) -> {
                int flags = (v.min != Integer.MIN_VALUE ? FLAG_MIN : 0) | (v.max != Integer.MAX_VALUE ? FLAG_MAX : 0);
                out.writeByte(flags);
                if ((flags & FLAG_MIN) != 0) out.writeInt(v.min);
                if ((flags & FLAG_MAX) != 0) out.writeInt(v.max);
            }, in -> {
                int flags = in.readByte();
                int min = (flags & FLAG_MIN) != 0 ? in.readInt() : Integer.MIN_VALUE;
                int max = (flags & FLAG_MAX) != 0 ? in.readInt() : Integer.MAX_VALUE;
                return new IntegerArgument(min, max);
            })
    );

    public static ArgumentType<Integer> integer() {
        return integer(Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    public static ArgumentType<Integer> integer(int min) {
        return integer(min, Integer.MAX_VALUE);
    }

    public static ArgumentType<Integer> integer(int min, int max) {
        return new IntegerArgument(min, max).toBrigadier();
    }

    public static int getInteger(CommandContext<?> context, String name) {
        return context.getArgument(name, Integer.class);
    }

    @Override
    public Integer parse(StringReader reader) throws CommandSyntaxException {
        return IntegerArgumentType.integer(this.min, this.max).parse(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return IntegerArgumentType.integer(this.min, this.max).getExamples();
    }

    @Override
    public SerializableArgument.Type<IntegerArgument> type() {
        return TYPE;
    }
}
