package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.suggestions.SuggestionContext;

public final class BooleanArgument implements SerializableArgument.ContextFree<Boolean> {
    public static final BooleanArgument INSTANCE = new BooleanArgument();
    public static final SerializableArgument.Type<BooleanArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final BoolArgumentType DELEGATE = BoolArgumentType.bool();
    private static final List<String> EXAMPLES = List.of("true", "false");

    private BooleanArgument() {}

    public static ArgumentType<Boolean> bool() {
        return INSTANCE.toBrigadier();
    }

    public static boolean getBool(CommandContext<?> context, String name) {
        return context.getArgument(name, Boolean.class);
    }

    @Override
    public Boolean parse(StringReader reader) throws CommandSyntaxException {
        return DELEGATE.parse(reader);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        if ("true".startsWith(builder.getRemainingLowerCase())) {
            builder.suggest("true");
        }
        if ("false".startsWith(builder.getRemainingLowerCase())) {
            builder.suggest("false");
        }
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<BooleanArgument> type() {
        return TYPE;
    }
}
