package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.EnumGameType;
import net.minecraft.commands.suggestions.SuggestionContext;

public final class GameModeArgument implements SerializableArgument.ContextFree<EnumGameType> {
    public static final GameModeArgument INSTANCE = new GameModeArgument();
    public static final SerializableArgument.Type<GameModeArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_INVALID =
            new DynamicCommandExceptionType(name -> TranslatableMessage.of("argument.gamemode.invalid", "Invalid game mode '" + name + "'", name));
    private static final List<String> NAMES = List.of("survival", "creative", "adventure");

    private GameModeArgument() {}

    public static ArgumentType<EnumGameType> gameMode() {
        return INSTANCE.toBrigadier();
    }

    public static EnumGameType getGameMode(CommandContext<?> context, String name) {
        return context.getArgument(name, EnumGameType.class);
    }

    @Override
    public EnumGameType parse(StringReader reader) throws CommandSyntaxException {
        String raw = reader.readUnquotedString().toLowerCase(Locale.ROOT);
        return switch (raw) {
            case "survival", "s", "0" -> EnumGameType.SURVIVAL;
            case "creative", "c", "1" -> EnumGameType.CREATIVE;
            case "adventure", "a", "2" -> EnumGameType.ADVENTURE;
            default -> throw ERROR_INVALID.createWithContext(reader, raw);
        };
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(NAMES, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return NAMES;
    }

    @Override
    public SerializableArgument.Type<GameModeArgument> type() {
        return TYPE;
    }
}
