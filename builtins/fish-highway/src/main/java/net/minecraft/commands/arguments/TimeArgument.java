package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.codec.StreamCodec;

public record TimeArgument(int minimum) implements SerializableArgument.ContextFree<Integer> {
    private static final SimpleCommandExceptionType ERROR_INVALID_UNIT =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.time.invalid_unit", "Invalid unit"));
    private static final Dynamic2CommandExceptionType ERROR_TICK_COUNT_TOO_LOW =
            new Dynamic2CommandExceptionType((actual, min) -> TranslatableMessage.of(
                    "argument.time.tick_count_too_low",
                    "Tick count must not be less than " + min + ", found " + actual,
                    min,
                    actual
            ));
    private static final List<String> EXAMPLES = List.of("0d", "0s", "0t", "0");
    private static final Map<String, Integer> UNITS = Map.of(
            "d", 24000,
            "s", 20,
            "t", 1,
            "", 1
    );

    public static final SerializableArgument.Type<TimeArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.INT.optionalFieldOf("min", 0).forGetter(TimeArgument::minimum)
            ).apply(i, TimeArgument::new)),
            StreamCodec.ofIO(
                    (out, v) -> out.writeInt(v.minimum),
                    in -> new TimeArgument(in.readInt())
            )
    );

    public static ArgumentType<Integer> time() {
        return new TimeArgument(0).toBrigadier();
    }

    public static ArgumentType<Integer> time(int minimum) {
        return new TimeArgument(minimum).toBrigadier();
    }

    public static int getTime(CommandContext<?> context, String name) {
        return context.getArgument(name, Integer.class);
    }

    @Override
    public Integer parse(StringReader reader) throws CommandSyntaxException {
        float value = reader.readFloat();
        int unitStart = reader.getCursor();
        String unit = reader.readUnquotedString();
        Integer multiplier = UNITS.get(unit);
        if (multiplier == null) {
            reader.setCursor(unitStart);
            throw ERROR_INVALID_UNIT.createWithContext(reader);
        }
        int ticks = Math.round(value * multiplier);
        if (ticks < this.minimum) {
            throw ERROR_TICK_COUNT_TOO_LOW.createWithContext(reader, ticks, this.minimum);
        }
        return ticks;
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        StringReader reader = new StringReader(builder.getRemaining());
        try {
            reader.readFloat();
        } catch (CommandSyntaxException e) {
            return builder.buildFuture();
        }
        return SuggestionContext.suggest(List.of("d", "s", "t"), builder.createOffset(builder.getStart() + reader.getCursor()));
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<TimeArgument> type() {
        return TYPE;
    }
}
