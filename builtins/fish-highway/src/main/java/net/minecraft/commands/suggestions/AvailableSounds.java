package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;

public final class AvailableSounds implements SerializableCustomSuggestion {
    public static final AvailableSounds INSTANCE = new AvailableSounds();
    public static final Type<AvailableSounds> TYPE = SerializableCustomSuggestion.singletonType(INSTANCE);

    private AvailableSounds() {}

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggestResource(context.getSource().availableSoundEvents(), builder);
    }

    @Override
    public Type<AvailableSounds> type() {
        return TYPE;
    }
}
