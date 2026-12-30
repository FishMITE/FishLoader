package net.minecraft.commands.arguments;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import javax.annotation.Nullable;

public final class RangeArgument {
    public static final SimpleCommandExceptionType ERROR_EMPTY =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.range.empty", "Expected value or range of values"));
    public static final SimpleCommandExceptionType ERROR_SWAPPED =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.range.swapped", "Min cannot be bigger than max"));

    private RangeArgument() {}

    public static ArgumentType<IntRange> intRange() {
        return Ints.INSTANCE.toBrigadier();
    }

    public static ArgumentType<DoubleRange> floatRange() {
        return Floats.INSTANCE.toBrigadier();
    }

    public static IntRange getIntRange(CommandContext<?> context, String name) {
        return context.getArgument(name, IntRange.class);
    }

    public static DoubleRange getFloatRange(CommandContext<?> context, String name) {
        return context.getArgument(name, DoubleRange.class);
    }

    public record IntRange(@Nullable Integer min, @Nullable Integer max) {
        public static final IntRange ANY = new IntRange(null, null);

        public boolean matches(int value) {
            return (this.min == null || value >= this.min) && (this.max == null || value <= this.max);
        }

        public static IntRange parse(StringReader reader) throws CommandSyntaxException {
            if (!reader.canRead()) {
                throw ERROR_EMPTY.createWithContext(reader);
            }
            int start = reader.getCursor();
            Integer min = readOptionalInt(reader);
            Integer max;
            if (reader.canRead(2) && reader.peek() == '.' && reader.peek(1) == '.') {
                reader.skip();
                reader.skip();
                max = readOptionalInt(reader);
                if (min == null && max == null) {
                    reader.setCursor(start);
                    throw ERROR_EMPTY.createWithContext(reader);
                }
            } else {
                if (min == null) {
                    reader.setCursor(start);
                    throw ERROR_EMPTY.createWithContext(reader);
                }
                max = min;
            }
            if (min != null && max != null && min > max) {
                reader.setCursor(start);
                throw ERROR_SWAPPED.createWithContext(reader);
            }
            return new IntRange(min, max);
        }

        @Nullable
        private static Integer readOptionalInt(StringReader reader) throws CommandSyntaxException {
            int start = reader.getCursor();
            while (reader.canRead() && isAllowedNumberChar(reader)) {
                reader.skip();
            }
            String raw = reader.getString().substring(start, reader.getCursor());
            if (raw.isEmpty()) return null;
            try {
                return Integer.parseInt(raw);
            } catch (NumberFormatException e) {
                reader.setCursor(start);
                throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidInt().createWithContext(reader, raw);
            }
        }
    }

    public record DoubleRange(@Nullable Double min, @Nullable Double max) {
        public static final DoubleRange ANY = new DoubleRange(null, null);

        public boolean matches(double value) {
            return (this.min == null || value >= this.min) && (this.max == null || value <= this.max);
        }

        public static DoubleRange parse(StringReader reader) throws CommandSyntaxException {
            if (!reader.canRead()) {
                throw ERROR_EMPTY.createWithContext(reader);
            }
            int start = reader.getCursor();
            Double min = readOptionalDouble(reader);
            Double max;
            if (reader.canRead(2) && reader.peek() == '.' && reader.peek(1) == '.') {
                reader.skip();
                reader.skip();
                max = readOptionalDouble(reader);
                if (min == null && max == null) {
                    reader.setCursor(start);
                    throw ERROR_EMPTY.createWithContext(reader);
                }
            } else {
                if (min == null) {
                    reader.setCursor(start);
                    throw ERROR_EMPTY.createWithContext(reader);
                }
                max = min;
            }
            if (min != null && max != null && min > max) {
                reader.setCursor(start);
                throw ERROR_SWAPPED.createWithContext(reader);
            }
            return new DoubleRange(min, max);
        }

        @Nullable
        private static Double readOptionalDouble(StringReader reader) throws CommandSyntaxException {
            int start = reader.getCursor();
            while (reader.canRead() && isAllowedNumberChar(reader)) {
                reader.skip();
            }
            String raw = reader.getString().substring(start, reader.getCursor());
            if (raw.isEmpty()) return null;
            try {
                return Double.parseDouble(raw);
            } catch (NumberFormatException e) {
                reader.setCursor(start);
                throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidDouble().createWithContext(reader, raw);
            }
        }
    }

    private static boolean isAllowedNumberChar(StringReader reader) {
        char c = reader.peek();
        if ((c >= '0' && c <= '9') || c == '-') return true;
        return c == '.' && (!reader.canRead(2) || reader.peek(1) != '.');
    }

    public static final class Ints implements SerializableArgument.ContextFree<IntRange> {
        public static final Ints INSTANCE = new Ints();
        public static final SerializableArgument.Type<Ints> TYPE = SerializableArgument.singletonType(INSTANCE);
        private static final List<String> EXAMPLES = List.of("0..5", "0", "-5", "-100..", "..100");

        private Ints() {}

        @Override
        public IntRange parse(StringReader reader) throws CommandSyntaxException {
            return IntRange.parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return EXAMPLES;
        }

        @Override
        public SerializableArgument.Type<Ints> type() {
            return TYPE;
        }
    }

    public static final class Floats implements SerializableArgument.ContextFree<DoubleRange> {
        public static final Floats INSTANCE = new Floats();
        public static final SerializableArgument.Type<Floats> TYPE = SerializableArgument.singletonType(INSTANCE);
        private static final List<String> EXAMPLES = List.of("0..5.2", "0", "-5.4", "-100.76..", "..100");

        private Floats() {}

        @Override
        public DoubleRange parse(StringReader reader) throws CommandSyntaxException {
            return DoubleRange.parse(reader);
        }

        @Override
        public Collection<String> getExamples() {
            return EXAMPLES;
        }

        @Override
        public SerializableArgument.Type<Floats> type() {
            return TYPE;
        }
    }
}
