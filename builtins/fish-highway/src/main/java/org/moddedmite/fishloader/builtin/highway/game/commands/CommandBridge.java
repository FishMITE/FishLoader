package org.moddedmite.fishloader.builtin.highway.game.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.CommandHandler;
import net.minecraft.EnumCommand;
import net.minecraft.ICommand;
import net.minecraft.ICommandSender;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ServerCommandNetwork;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

public final class CommandBridge {
    private CommandBridge() {}

    public static CommandBuildContext resolveServerBuildContext() {
        try {
            var registries = HighwayResourceReload.currentRegistries();
            if (registries != null) {
                return CommandBuildContext.simple(registries);
            }
        } catch (RuntimeException ignored) {
        }
        return CommandBuildContext.builtin();
    }

    public static Commands createServerCommands(MinecraftServer server) {
        Commands.CommandSelection selection = server != null && server.isDedicatedServer()
                ? Commands.CommandSelection.DEDICATED
                : Commands.CommandSelection.INTEGRATED;
        return new Commands(selection, resolveServerBuildContext());
    }

    public static void reloadServerCommands(@Nullable MinecraftServer server) {
        if (server == null || !(server.getCommandManager() instanceof CommandsAccess access)) {
            return;
        }
        access.fish$rebuildCommands();
        if (server.getConfigurationManager() != null && server.getConfigurationManager().playerEntityList != null) {
            for (Object entry : List.copyOf(server.getConfigurationManager().playerEntityList)) {
                if (entry instanceof ServerPlayer player) {
                    ServerCommandNetwork.sendCommands(player);
                }
            }
        }
    }

    public static SuggestionBox buildCombinedSuggestionBox(Commands commands, CommandHandler handler) {
        CommandDispatcher<SuggestionContext> combined = new CommandDispatcher<>();
        for (var child : commands.suggestionBox().dispatcher().getRoot().getChildren()) {
            combined.getRoot().addChild(child);
        }
        Set<String> legacyNames = new LinkedHashSet<>();
        Set<String> enumNames = new LinkedHashSet<>();
        @SuppressWarnings("unchecked")
        Map<String, ICommand> map = handler.getCommands();
        if (map != null) {
            legacyNames.addAll(map.keySet());
        }
        for (EnumCommand cmd : EnumCommand.values()) {
            String text = cmd.toString();
            enumNames.add(text);
            legacyNames.add(text);
        }
        for (String name : legacyNames) {
            if (name == null || name.isBlank() || combined.getRoot().getChild(name) != null) {
                continue;
            }
            PermissionLevel level = LegacyCommandPermissions.requiredLevel(
                    name, map != null ? map.get(name) : null, enumNames.contains(name));
            LiteralArgumentBuilder<SuggestionContext> literal = LiteralArgumentBuilder.<SuggestionContext>literal(name)
                    .requires(Commands.hasPermission(level))
                    .executes(ctx -> 0)
                    .then(RequiredArgumentBuilder.<SuggestionContext, String>argument("args", StringArgument.greedyString())
                            .suggests(AskServer.INSTANCE.toBrigadier())
                            .executes(ctx -> 0));
            if (enumNames.contains(name) && "skills".equals(name)) {
                literal.then(LiteralArgumentBuilder.<SuggestionContext>literal("on")
                        .requires(Commands.hasPermission(PermissionLevel.OWNERS))
                        .executes(ctx -> 0));
                literal.then(LiteralArgumentBuilder.<SuggestionContext>literal("off")
                        .requires(Commands.hasPermission(PermissionLevel.OWNERS))
                        .executes(ctx -> 0));
            } else if ("clear".equals(name)) {
                literal.then(LiteralArgumentBuilder.<SuggestionContext>literal("books")
                        .executes(ctx -> 0));
            }
            combined.register(literal);
        }
        for (LegacyCommandPermissions.HardcodedCommand entry : LegacyCommandPermissions.hardcodedCommands()) {
            if (combined.getRoot().getChild(entry.root()) != null) {
                continue;
            }
            LiteralArgumentBuilder<SuggestionContext> literal = LiteralArgumentBuilder.<SuggestionContext>literal(entry.root())
                    .requires(Commands.hasPermission(entry.level()));
            if (entry.rootExecutable()) {
                literal.executes(ctx -> 0);
            }
            for (LegacyCommandPermissions.SubLiteral sub : entry.subLiterals()) {
                LiteralArgumentBuilder<SuggestionContext> subNode = LiteralArgumentBuilder.<SuggestionContext>literal(sub.name());
                if (sub.level() != entry.level()) {
                    subNode.requires(Commands.hasPermission(sub.level()));
                }
                if (sub.executable()) {
                    subNode.executes(ctx -> 0);
                }
                if (sub.takesArgs()) {
                    subNode.then(RequiredArgumentBuilder.<SuggestionContext, String>argument("args", StringArgument.greedyString())
                            .executes(ctx -> 0));
                }
                literal.then(subNode);
            }
            if (entry.rootTakesArgs()) {
                literal.then(RequiredArgumentBuilder.<SuggestionContext, String>argument("args", StringArgument.greedyString())
                        .executes(ctx -> 0));
            }
            combined.register(literal);
        }
        return new SuggestionBox(combined);
    }

    public static boolean isBrigadierRoot(Commands commands, @Nullable String rootName) {
        return rootName != null && !rootName.isEmpty() && commands.getDispatcher().getRoot().getChild(rootName) != null;
    }

    @Nullable
    public static List<String> filterNonBrigadierCompletions(Commands commands, @Nullable List<?> legacyCompletions) {
        if (legacyCompletions == null) {
            return null;
        }
        List<String> filtered = new ArrayList<>(legacyCompletions.size());
        for (Object item : legacyCompletions) {
            if (item == null) {
                continue;
            }
            String text = item.toString();
            if (!isBrigadierRoot(commands, text)) {
                filtered.add(text);
            }
        }
        return filtered;
    }

    public static List<String> collectHardcodedRootCompletions(
            Commands commands,
            PermissionSet permissions,
            String prefix
    ) {
        String lowerPrefix = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        LinkedHashSet<String> matches = new LinkedHashSet<>();
        for (EnumCommand cmd : EnumCommand.values()) {
            String name = cmd.toString();
            if (name != null && !name.isEmpty()
                    && !isBrigadierRoot(commands, name)
                    && name.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                matches.add(name);
            }
        }
        for (LegacyCommandPermissions.HardcodedCommand entry : LegacyCommandPermissions.hardcodedCommands()) {
            String name = entry.root();
            if (!isBrigadierRoot(commands, name)
                    && permissions.hasPermission(Permissions.forLevel(entry.level()))
                    && name.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) {
                matches.add(name);
            }
        }
        return new ArrayList<>(matches);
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
