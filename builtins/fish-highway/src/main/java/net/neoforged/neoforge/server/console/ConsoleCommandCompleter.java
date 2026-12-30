package net.neoforged.neoforge.server.console;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.CommandHandler;
import net.minecraft.ICommandManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandsAccess;

/** Tab-completion engine for dedicated server consoles backed by {@link SuggestionBox}. */
public final class ConsoleCommandCompleter {
    private final MinecraftServer server;

    public ConsoleCommandCompleter(MinecraftServer server) {
        this.server = server;
    }

    public List<String> complete(String line) {
        if (this.server == null) {
            return List.of();
        }
        ICommandManager manager = this.server.getCommandManager();
        if (!(manager instanceof CommandsAccess access)) {
            return List.of();
        }
        Commands commands = access.fish$getCommands();
        SuggestionBox box = manager instanceof CommandHandler handler
                ? CommandBridge.buildCombinedSuggestionBox(commands, handler)
                : commands.suggestionBox();
        CommandSourceStack source = CommandSourceStack.from(this.server, this.server, false);
        ServerPlayerSuggestionContext ctx = new ServerPlayerSuggestionContext(source, commands.buildContext().registries());
        return complete(box, ctx, line);
    }

    public static List<String> complete(SuggestionBox suggestionBox, net.minecraft.commands.suggestions.SuggestionContext context, String line) {
        String buffer = line == null ? "" : line;
        boolean hadPrefix = !buffer.isEmpty() && buffer.charAt(0) == '/';
        StringReader reader = new StringReader(hadPrefix ? buffer : "/" + buffer);
        if (reader.canRead() && reader.peek() == '/') {
            reader.skip();
        }
        Suggestions suggestions = suggestionBox.parse(reader, context).computeSuggestions().join();
        if (suggestions.isEmpty()) {
            return List.of();
        }
        List<String> results = new ArrayList<>(suggestions.getList().size());
        for (Suggestion suggestion : suggestions.getList()) {
            String text = suggestion.getText();
            if (!text.isEmpty()) {
                results.add((hadPrefix || text.charAt(0) != '/') ? text : text.substring(1));
            }
        }
        return results;
    }
}
