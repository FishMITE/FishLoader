package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;

public final class AskServer implements SerializableCustomSuggestion {
    public static final AskServer INSTANCE = new AskServer();
    public static final Type<AskServer> TYPE = SerializableCustomSuggestion.singletonType(INSTANCE);

    private AskServer() {}

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return context.getSource().customSuggestion(context);
    }

    @Override
    public Type<AskServer> type() {
        return TYPE;
    }
}
