package org.moddedmite.fishloader.builtin.highway.game.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.CommandHandler;
import net.minecraft.EnumCommand;
import net.minecraft.ICommand;
import net.minecraft.ICommandSender;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.arguments.PrimitiveArguments;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;

public final class CommandBridge {
    private CommandBridge() {}

    public static Commands createServerCommands(MinecraftServer server) {
        Commands.CommandSelection selection = server != null && server.isDedicatedServer()
                ? Commands.CommandSelection.DEDICATED
                : Commands.CommandSelection.INTEGRATED;
        return new Commands(selection, org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload::currentRegistries);
    }

    public static SuggestionBox buildCombinedSuggestionBox(Commands commands, CommandHandler handler) {
        CommandDispatcher<SuggestionContext> combined = new CommandDispatcher<>();
        for (var child : commands.suggestionBox().dispatcher().getRoot().getChildren()) {
            combined.getRoot().addChild(child);
        }
        Set<String> legacyNames = new LinkedHashSet<>();
        @SuppressWarnings("unchecked")
        Map<String, ICommand> map = handler.getCommands();
        if (map != null) {
            legacyNames.addAll(map.keySet());
        }
        for (EnumCommand cmd : EnumCommand.values()) {
            legacyNames.add(cmd.toString());
        }
        for (String name : legacyNames) {
            if (name == null || name.isBlank() || combined.getRoot().getChild(name) != null) {
                continue;
            }
            LiteralArgumentBuilder<SuggestionContext> literal = LiteralArgumentBuilder.<SuggestionContext>literal(name)
                    .executes(ctx -> 0)
                    .then(RequiredArgumentBuilder.<SuggestionContext, String>argument("args", PrimitiveArguments.greedyString())
                            .suggests(AskServer.INSTANCE.toBrigadier())
                            .executes(ctx -> 0));
            combined.register(literal);
        }
        return new SuggestionBox(combined);
    }

    public static List<String> collectBrigadierCompletions(
            Commands commands,
            MinecraftServer server,
            ICommandSender sender,
            String partialInput
    ) {
        String clean = partialInput.stripLeading();
        if (clean.startsWith(Commands.COMMAND_PREFIX)) clean = clean.substring(1);
        CommandSourceStack source = CommandSourceStack.from(server, sender, false);
        ServerPlayerSuggestionContext context = new ServerPlayerSuggestionContext(source, commands.buildContext().registries());
        SuggestionBox.Result parsed = commands.suggestionBox().parse(clean, context);
        Suggestions suggestions = parsed.computeSuggestions(clean.length()).join();
        if (suggestions.isEmpty()) {
            return List.of();
        }
        List<String> results = new ArrayList<>(suggestions.getList().size());
        for (Suggestion suggestion : suggestions.getList()) {
            results.add(suggestion.getText());
        }
        return results;
    }

    public static List<String> mergeCompletions(List<String> brigadier, List<?> legacy) {
        if (brigadier.isEmpty()) {
            if (legacy == null) return null;
            List<String> copy = new ArrayList<>(legacy.size());
            for (Object item : legacy) {
                if (item != null) copy.add(item.toString());
            }
            return copy;
        }
        LinkedHashSet<String> merged = new LinkedHashSet<>(brigadier);
        if (legacy != null) {
            for (Object item : legacy) {
                if (item != null) merged.add(item.toString());
            }
        }
        return new ArrayList<>(merged);
    }
}
