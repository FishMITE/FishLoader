package net.minecraft.commands.arguments;

import com.google.gson.JsonPrimitive;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.util.StringRepresentable;

public abstract class StringRepresentableArgument<T extends Enum<T> & StringRepresentable>
        implements SerializableArgument.ContextFree<T> {
    private static final DynamicCommandExceptionType ERROR_INVALID_VALUE =
            new DynamicCommandExceptionType(value -> TranslatableMessage.of(
                    "argument.string_representable.invalid",
                    "Invalid value '" + value + "'",
                    value
            ));

    private final Codec<T> codec;
    private final Supplier<T[]> values;

    protected StringRepresentableArgument(Codec<T> codec, Supplier<T[]> values) {
        this.codec = codec;
        this.values = values;
    }

    protected String convertId(String id) {
        return id;
    }

    @Override
    public T parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String raw = reader.readUnquotedString();
        return this.codec.parse(JsonOps.INSTANCE, new JsonPrimitive(this.convertId(raw)))
                .result()
                .orElseThrow(() -> {
                    reader.setCursor(start);
                    return ERROR_INVALID_VALUE.createWithContext(reader, raw);
                });
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(
                Arrays.stream(this.values.get()).map(StringRepresentable::getSerializedName).map(this::convertId),
                builder
        );
    }

    @Override
    public Collection<String> getExamples() {
        return Arrays.stream(this.values.get())
                .map(StringRepresentable::getSerializedName)
                .map(this::convertId)
                .limit(2)
                .toList();
    }
}
