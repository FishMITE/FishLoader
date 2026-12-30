package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;

public final class PostEffects implements SerializableCustomSuggestion {
    public static final PostEffects INSTANCE = new PostEffects();
    public static final Type<PostEffects> TYPE = SerializableCustomSuggestion.singletonType(INSTANCE);

    private PostEffects() {}

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggestResource(context.getSource().postEffects(), builder);
    }

    @Override
    public Type<PostEffects> type() {
        return TYPE;
    }
}
