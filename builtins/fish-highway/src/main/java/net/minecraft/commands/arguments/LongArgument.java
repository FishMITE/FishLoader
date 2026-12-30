package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import net.minecraft.network.codec.StreamCodec;

public record LongArgument(long min, long max) implements SerializableArgument.ContextFree<Long> {
    private static final int FLAG_MIN = 1;
    private static final int FLAG_MAX = 2;

    public static final SerializableArgument.Type<LongArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.LONG.optionalFieldOf("min", Long.MIN_VALUE).forGetter(LongArgument::min),
                    Codec.LONG.optionalFieldOf("max", Long.MAX_VALUE).forGetter(LongArgument::max)
            ).apply(i, LongArgument::new)),
            StreamCodec.ofIO((out, v) -> {
                int flags = (v.min != Long.MIN_VALUE ? FLAG_MIN : 0) | (v.max != Long.MAX_VALUE ? FLAG_MAX : 0);
                out.writeByte(flags);
                if ((flags & FLAG_MIN) != 0) out.writeLong(v.min);
                if ((flags & FLAG_MAX) != 0) out.writeLong(v.max);
            }, in -> {
                int flags = in.readByte();
                long min = (flags & FLAG_MIN) != 0 ? in.readLong() : Long.MIN_VALUE;
                long max = (flags & FLAG_MAX) != 0 ? in.readLong() : Long.MAX_VALUE;
                return new LongArgument(min, max);
            })
    );

    public static ArgumentType<Long> longArg() {
        return longArg(Long.MIN_VALUE, Long.MAX_VALUE);
    }

    public static ArgumentType<Long> longArg(long min) {
        return longArg(min, Long.MAX_VALUE);
    }

    public static ArgumentType<Long> longArg(long min, long max) {
        return new LongArgument(min, max).toBrigadier();
    }

    public static long getLong(CommandContext<?> context, String name) {
        return context.getArgument(name, Long.class);
    }

    @Override
    public Long parse(StringReader reader) throws CommandSyntaxException {
        return LongArgumentType.longArg(this.min, this.max).parse(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return LongArgumentType.longArg(this.min, this.max).getExamples();
    }

    @Override
    public SerializableArgument.Type<LongArgument> type() {
        return TYPE;
    }
}
