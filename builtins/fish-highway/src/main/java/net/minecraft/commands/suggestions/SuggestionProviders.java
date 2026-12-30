package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

public final class SuggestionProviders {
    public static final SuggestionProvider<CommandSourceStack> ASK_SERVER = AskServer.INSTANCE.toBrigadier();
    public static final SuggestionProvider<CommandSourceStack> AVAILABLE_SOUNDS = AvailableSounds.INSTANCE.toBrigadier();
    public static final SuggestionProvider<CommandSourceStack> SUMMONABLE_ENTITIES = SummonableEntities.INSTANCE.toBrigadier();
    public static final SuggestionProvider<CommandSourceStack> POST_EFFECTS = PostEffects.INSTANCE.toBrigadier();

    private SuggestionProviders() {}

    @FunctionalInterface
    public interface ServerOnlyProvider {
        CompletableFuture<Suggestions> getSuggestions(
                @Nullable MinecraftServer server,
                CommandContext<? extends SuggestionContext> context,
                SuggestionsBuilder builder
        ) throws CommandSyntaxException;
    }

    public static <S> SuggestionProvider<S> serverOnly(ServerOnlyProvider provider) {
        ServerOnlyCustomSuggestion wrapped = (context, builder) ->
                provider.getSuggestions(context.getSource().server(), context, builder);
        return wrapped.toBrigadier();
    }

    public static <S> SuggestionProvider<S> serverOnly(ServerOnlyCustomSuggestion suggestion) {
        return suggestion.toBrigadier();
    }

    public static <S> SuggestionProvider<S> literal(Collection<String> values) {
        return new SuggestLiteralString(List.copyOf(values)).toBrigadier();
    }

    public static <S> SuggestionProvider<S> literal(String... values) {
        return new SuggestLiteralString(List.of(values)).toBrigadier();
    }
}
