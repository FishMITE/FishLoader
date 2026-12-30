package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;

public final class SummonableEntities implements SerializableCustomSuggestion {
    public static final SummonableEntities INSTANCE = new SummonableEntities();
    public static final Type<SummonableEntities> TYPE = SerializableCustomSuggestion.singletonType(INSTANCE);

    private SummonableEntities() {}

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggestResource(context.getSource().summonableEntities(), builder);
    }

    @Override
    public Type<SummonableEntities> type() {
        return TYPE;
    }
}
