package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.concurrent.CompletableFuture;

public sealed interface CustomSuggestion permits SerializableCustomSuggestion, ServerOnlyCustomSuggestion {
    CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder)
            throws CommandSyntaxException;

    SerializableCustomSuggestion serializable();

    default <T> SuggestionProvider<T> toBrigadier() {
        return new BrigadierWrapper<>(this);
    }

    @SuppressWarnings("unchecked")
    static <T> BrigadierWrapper<T> castOrThrow(SuggestionProvider<T> original) {
        if (original instanceof BrigadierWrapper<T> wrapper) {
            return wrapper;
        }
        throw new UnsupportedOperationException(
                "Unsupported suggestion provider: " + original
                        + ", use SuggestionProviders.serverOnly or SerializableCustomSuggestion"
        );
    }

    @SuppressWarnings("unchecked")
    static <T> BrigadierWrapper<T> wrapOrCast(SuggestionProvider<T> original) {
        if (original instanceof BrigadierWrapper<T> wrapper) {
            return wrapper;
        }
        ServerOnlyCustomSuggestion fallback = (context, builder) -> {
            if (context.getSource() instanceof SuggestionContext) {
                return original.getSuggestions((CommandContext<T>) context, builder);
            }
            return Suggestions.empty();
        };
        return new BrigadierWrapper<>(fallback);
    }

    static CustomSuggestion unwrapOrThrow(SuggestionProvider<?> original) {
        return wrapOrCast(original).suggestion();
    }

    record BrigadierWrapper<T>(CustomSuggestion suggestion) implements SuggestionProvider<T> {
        @Override
        @SuppressWarnings("unchecked")
        public CompletableFuture<Suggestions> getSuggestions(CommandContext<T> context, SuggestionsBuilder builder)
                throws CommandSyntaxException {
            if (context.getSource() instanceof SuggestionContext) {
                return this.suggestion.generate((CommandContext<? extends SuggestionContext>) context, builder);
            }
            return Suggestions.empty();
        }

        @SuppressWarnings("unchecked")
        public <S extends SuggestionContext> BrigadierWrapper<S> cast() {
            return (BrigadierWrapper<S>) this;
        }
    }
}
