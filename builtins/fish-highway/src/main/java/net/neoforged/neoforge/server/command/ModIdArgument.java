package net.neoforged.neoforge.server.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import org.moddedmite.fishloader.api.Loader;

public final class ModIdArgument implements SerializableArgument.ContextFree<String> {
    public static final ModIdArgument INSTANCE = new ModIdArgument();
    public static final SerializableArgument.Type<ModIdArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final List<String> EXAMPLES = List.of("fish", "minecraft", "mite");

    private ModIdArgument() {}

    public static ArgumentType<String> modIdArgument() {
        return INSTANCE.toBrigadier();
    }

    public static String getModId(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    private static Collection<String> loadedModIds() {
        try {
            Loader loader = Loader.getInstance();
            if (loader == null) {
                return List.of();
            }
            return loader.getAllMods().stream()
                    .map(mod -> mod.getMetadata().getId())
                    .toList();
        } catch (Throwable ignored) {
            return List.of();
        }
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        return reader.readUnquotedString();
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(loadedModIds(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<ModIdArgument> type() {
        return TYPE;
    }
}
