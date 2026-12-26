package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import net.minecraft.network.codec.StreamCodec;

public final class PrimitiveArguments {
    private PrimitiveArguments() {}

    private static final int FLAG_MIN = 1;
    private static final int FLAG_MAX = 2;

    public static ArgumentType<Integer> integer() { return integer(Integer.MIN_VALUE, Integer.MAX_VALUE); }
    public static ArgumentType<Integer> integer(int min) { return integer(min, Integer.MAX_VALUE); }
    public static ArgumentType<Integer> integer(int min, int max) { return new IntArg(min, max).toBrigadier(); }
    public static int getInteger(CommandContext<?> context, String name) { return context.getArgument(name, Integer.class); }

    public static ArgumentType<Long> longArg() { return longArg(Long.MIN_VALUE, Long.MAX_VALUE); }
    public static ArgumentType<Long> longArg(long min) { return longArg(min, Long.MAX_VALUE); }
    public static ArgumentType<Long> longArg(long min, long max) { return new LongArg(min, max).toBrigadier(); }
    public static long getLong(CommandContext<?> context, String name) { return context.getArgument(name, Long.class); }

    public static ArgumentType<Float> floatArg() { return floatArg(-Float.MAX_VALUE, Float.MAX_VALUE); }
    public static ArgumentType<Float> floatArg(float min) { return floatArg(min, Float.MAX_VALUE); }
    public static ArgumentType<Float> floatArg(float min, float max) { return new FloatArg(min, max).toBrigadier(); }
    public static float getFloat(CommandContext<?> context, String name) { return context.getArgument(name, Float.class); }

    public static ArgumentType<Double> doubleArg() { return doubleArg(-Double.MAX_VALUE, Double.MAX_VALUE); }
    public static ArgumentType<Double> doubleArg(double min) { return doubleArg(min, Double.MAX_VALUE); }
    public static ArgumentType<Double> doubleArg(double min, double max) { return new DoubleArg(min, max).toBrigadier(); }
    public static double getDouble(CommandContext<?> context, String name) { return context.getArgument(name, Double.class); }

    public static ArgumentType<String> word() { return WordArg.INSTANCE.toBrigadier(); }
    public static ArgumentType<String> string() { return QuotedArg.INSTANCE.toBrigadier(); }
    public static ArgumentType<String> greedyString() { return GreedyArg.INSTANCE.toBrigadier(); }
    public static String getString(CommandContext<?> context, String name) { return context.getArgument(name, String.class); }

    public record IntArg(int min, int max) implements SerializableArgument.ContextFree<Integer> {
        public static final SerializableArgument.Type<IntArg> TYPE = new SerializableArgument.Type<>(
                RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.INT.optionalFieldOf("min", Integer.MIN_VALUE).forGetter(IntArg::min),
                        Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(IntArg::max)
                ).apply(i, IntArg::new)),
                StreamCodec.ofIO((out, v) -> {
                    int flags = (v.min != Integer.MIN_VALUE ? FLAG_MIN : 0) | (v.max != Integer.MAX_VALUE ? FLAG_MAX : 0);
                    out.writeByte(flags);
                    if ((flags & FLAG_MIN) != 0) out.writeInt(v.min);
                    if ((flags & FLAG_MAX) != 0) out.writeInt(v.max);
                }, in -> {
                    int flags = in.readByte();
                    int min = (flags & FLAG_MIN) != 0 ? in.readInt() : Integer.MIN_VALUE;
                    int max = (flags & FLAG_MAX) != 0 ? in.readInt() : Integer.MAX_VALUE;
                    return new IntArg(min, max);
                })
        );

        @Override
        public Integer parse(StringReader reader) throws CommandSyntaxException {
            return IntegerArgumentType.integer(this.min, this.max).parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return IntegerArgumentType.integer(this.min, this.max).getExamples();
        }

        @Override
        public SerializableArgument.Type<IntArg> type() {
            return TYPE;
        }
    }

    public record LongArg(long min, long max) implements SerializableArgument.ContextFree<Long> {
        public static final SerializableArgument.Type<LongArg> TYPE = new SerializableArgument.Type<>(
                RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.LONG.optionalFieldOf("min", Long.MIN_VALUE).forGetter(LongArg::min),
                        Codec.LONG.optionalFieldOf("max", Long.MAX_VALUE).forGetter(LongArg::max)
                ).apply(i, LongArg::new)),
                StreamCodec.ofIO((out, v) -> {
                    int flags = (v.min != Long.MIN_VALUE ? FLAG_MIN : 0) | (v.max != Long.MAX_VALUE ? FLAG_MAX : 0);
                    out.writeByte(flags);
                    if ((flags & FLAG_MIN) != 0) out.writeLong(v.min);
                    if ((flags & FLAG_MAX) != 0) out.writeLong(v.max);
                }, in -> {
                    int flags = in.readByte();
                    long min = (flags & FLAG_MIN) != 0 ? in.readLong() : Long.MIN_VALUE;
                    long max = (flags & FLAG_MAX) != 0 ? in.readLong() : Long.MAX_VALUE;
                    return new LongArg(min, max);
                })
        );

        @Override
        public Long parse(StringReader reader) throws CommandSyntaxException {
            return LongArgumentType.longArg(this.min, this.max).parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return LongArgumentType.longArg(this.min, this.max).getExamples();
        }

        @Override
        public SerializableArgument.Type<LongArg> type() {
            return TYPE;
        }
    }

    public record FloatArg(float min, float max) implements SerializableArgument.ContextFree<Float> {
        public static final SerializableArgument.Type<FloatArg> TYPE = new SerializableArgument.Type<>(
                RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.FLOAT.optionalFieldOf("min", -Float.MAX_VALUE).forGetter(FloatArg::min),
                        Codec.FLOAT.optionalFieldOf("max", Float.MAX_VALUE).forGetter(FloatArg::max)
                ).apply(i, FloatArg::new)),
                StreamCodec.ofIO((out, v) -> {
                    int flags = (v.min != -Float.MAX_VALUE ? FLAG_MIN : 0) | (v.max != Float.MAX_VALUE ? FLAG_MAX : 0);
                    out.writeByte(flags);
                    if ((flags & FLAG_MIN) != 0) out.writeFloat(v.min);
                    if ((flags & FLAG_MAX) != 0) out.writeFloat(v.max);
                }, in -> {
                    int flags = in.readByte();
                    float min = (flags & FLAG_MIN) != 0 ? in.readFloat() : -Float.MAX_VALUE;
                    float max = (flags & FLAG_MAX) != 0 ? in.readFloat() : Float.MAX_VALUE;
                    return new FloatArg(min, max);
                })
        );

        @Override
        public Float parse(StringReader reader) throws CommandSyntaxException {
            return FloatArgumentType.floatArg(this.min, this.max).parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return FloatArgumentType.floatArg(this.min, this.max).getExamples();
        }

        @Override
        public SerializableArgument.Type<FloatArg> type() {
            return TYPE;
        }
    }

    public record DoubleArg(double min, double max) implements SerializableArgument.ContextFree<Double> {
        public static final SerializableArgument.Type<DoubleArg> TYPE = new SerializableArgument.Type<>(
                RecordCodecBuilder.mapCodec(i -> i.group(
                        Codec.DOUBLE.optionalFieldOf("min", -Double.MAX_VALUE).forGetter(DoubleArg::min),
                        Codec.DOUBLE.optionalFieldOf("max", Double.MAX_VALUE).forGetter(DoubleArg::max)
                ).apply(i, DoubleArg::new)),
                StreamCodec.ofIO((out, v) -> {
                    int flags = (v.min != -Double.MAX_VALUE ? FLAG_MIN : 0) | (v.max != Double.MAX_VALUE ? FLAG_MAX : 0);
                    out.writeByte(flags);
                    if ((flags & FLAG_MIN) != 0) out.writeDouble(v.min);
                    if ((flags & FLAG_MAX) != 0) out.writeDouble(v.max);
                }, in -> {
                    int flags = in.readByte();
                    double min = (flags & FLAG_MIN) != 0 ? in.readDouble() : -Double.MAX_VALUE;
                    double max = (flags & FLAG_MAX) != 0 ? in.readDouble() : Double.MAX_VALUE;
                    return new DoubleArg(min, max);
                })
        );

        @Override
        public Double parse(StringReader reader) throws CommandSyntaxException {
            return DoubleArgumentType.doubleArg(this.min, this.max).parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return DoubleArgumentType.doubleArg(this.min, this.max).getExamples();
        }

        @Override
        public SerializableArgument.Type<DoubleArg> type() {
            return TYPE;
        }
    }

    public static final class WordArg implements SerializableArgument.ContextFree<String> {
        public static final WordArg INSTANCE = new WordArg();
        public static final SerializableArgument.Type<WordArg> TYPE = SerializableArgument.singletonType(INSTANCE);
        private static final StringArgumentType DELEGATE = StringArgumentType.word();

        private WordArg() {}

        @Override
        public String parse(StringReader reader) throws CommandSyntaxException {
            return DELEGATE.parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return DELEGATE.getExamples();
        }

        @Override
        public SerializableArgument.Type<WordArg> type() {
            return TYPE;
        }
    }

    public static final class QuotedArg implements SerializableArgument.ContextFree<String> {
        public static final QuotedArg INSTANCE = new QuotedArg();
        public static final SerializableArgument.Type<QuotedArg> TYPE = SerializableArgument.singletonType(INSTANCE);
        private static final StringArgumentType DELEGATE = StringArgumentType.string();

        private QuotedArg() {}

        @Override
        public String parse(StringReader reader) throws CommandSyntaxException {
            return DELEGATE.parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return DELEGATE.getExamples();
        }

        @Override
        public SerializableArgument.Type<QuotedArg> type() {
            return TYPE;
        }
    }

    public static final class GreedyArg implements SerializableArgument.ContextFree<String> {
        public static final GreedyArg INSTANCE = new GreedyArg();
        public static final SerializableArgument.Type<GreedyArg> TYPE = SerializableArgument.singletonType(INSTANCE);
        private static final StringArgumentType DELEGATE = StringArgumentType.greedyString();

        private GreedyArg() {}

        @Override
        public String parse(StringReader reader) throws CommandSyntaxException {
            return DELEGATE.parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return DELEGATE.getExamples();
        }

        @Override
        public SerializableArgument.Type<GreedyArg> type() {
            return TYPE;
        }
    }
}
