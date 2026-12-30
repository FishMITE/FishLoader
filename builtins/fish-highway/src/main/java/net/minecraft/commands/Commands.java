package net.minecraft.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.commands.EnchantCommand;
import net.minecraft.server.commands.GameModeCommand;
import net.minecraft.server.commands.GiveCommand;
import net.minecraft.server.commands.HelpCommand;
import net.minecraft.server.commands.KillCommand;
import net.minecraft.server.commands.SetBlockCommand;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.server.commands.TeleportCommand;
import net.minecraft.server.commands.TimeCommand;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.ServerCommandNetwork;

public class Commands {
    public static final String COMMAND_PREFIX = "/";
    public static final PermissionCheck LEVEL_EVERYONE = CommandPermissionLevels.LEVEL_EVERYONE;
    public static final PermissionCheck LEVEL_SERVER = CommandPermissionLevels.LEVEL_SERVER;
    public static final PermissionCheck LEVEL_DEV = CommandPermissionLevels.LEVEL_DEV;
    public static final PermissionCheck LEVEL_ALL = CommandPermissionLevels.LEVEL_ALL;
    public static final PermissionCheck LEVEL_MODERATORS = CommandPermissionLevels.LEVEL_MODERATORS;
    public static final PermissionCheck LEVEL_GAMEMASTERS = CommandPermissionLevels.LEVEL_GAMEMASTERS;
    public static final PermissionCheck LEVEL_ADMINS = CommandPermissionLevels.LEVEL_ADMINS;
    public static final PermissionCheck LEVEL_OWNERS = CommandPermissionLevels.LEVEL_OWNERS;
    private final CommandBuildContext buildContext;
    private final CommandDispatcher<CommandSourceStack> dispatcher;
    private final SuggestionBox suggestionBox;
    private final ParseBox parseBox;

    public Commands(CommandBuildContext buildContext, Consumer<CommandDispatcher<CommandSourceStack>> commandRegistration) {
        this.buildContext = buildContext;
        this.dispatcher = new CommandDispatcher<>();
        commandRegistration.accept(this.dispatcher);
        this.suggestionBox = SuggestionBox.fromFullTree(this.dispatcher);
        this.parseBox = ParseBox.fromFullTree(this.dispatcher);
    }

    public Commands(CommandSelection selection, CommandBuildContext buildContext) {
        this(buildContext, dispatcher -> registerAll(dispatcher, selection, buildContext));
    }

    public static void registerAll(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSelection selection,
            CommandBuildContext buildContext
    ) {
        registerBuiltinCommands(dispatcher, selection, buildContext);
        NeoForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher, selection, buildContext));
    }

    public static void registerBuiltinCommands(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSelection selection,
            CommandBuildContext buildContext
    ) {
        var maps = literal("datamaps");
        for (String action : java.util.List.of("list", "dump", "get", "trace")) {
            var node = literal(action);
            if (action.equals("list") || action.equals("dump"))
                node.executes(ctx -> dataMaps(ctx.getSource(), action, ""));
            else node.then(argument("query", StringArgument.greedyString())
                    .executes(ctx -> dataMaps(ctx.getSource(), action, StringArgument.getString(ctx, "query"))));
            maps.then(node);
        }
        var modifier = literal("modifier");
        for (String action : java.util.List.of("list", "dump"))
            modifier.then(literal(action).executes(ctx -> modifier(ctx.getSource(), action, "")));
        for (String action : java.util.List.of("inspect", "explain"))
            modifier.then(literal(action).then(argument("target", StringArgument.greedyString())
                    .executes(ctx -> modifier(ctx.getSource(), action, StringArgument.getString(ctx, "target")))));
        var config = literal("config");
        config.then(literal("list").executes(ctx -> configs(ctx.getSource(), "")));
        config.then(literal("inspect").then(argument("file", StringArgument.greedyString())
                .executes(ctx -> configs(ctx.getSource(), StringArgument.getString(ctx, "file")))));
        config.then(literal("reload").executes(ctx -> {
            var source = ctx.getSource();
            if (source.getSender() != source.getServer() && (source.getServer().isDedicatedServer()
                    || !(source.getSender() instanceof net.minecraft.ServerPlayer player)
                    || !player.getEntityName().equals(source.getServer().getServerOwner()))) {
                source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.fish.config.reload.denied"));
                return 0;
            }
            org.moddedmite.fishloader.config.ConfigAccess.reloadAll(line -> source.sendSuccess(line, false));
            return 1;
        }));
        var payload = literal("payload");
        for (String action : java.util.List.of("list", "dump"))
            payload.then(literal(action).executes(ctx -> payload(ctx.getSource(), action, "")));
        for (String action : java.util.List.of("inspect", "connection"))
            payload.then(literal(action).then(argument("target", StringArgument.greedyString())
                    .executes(ctx -> payload(ctx.getSource(), action, StringArgument.getString(ctx, "target")))));
        var transfer = literal("transfer");
        transfer.then(literal("dump").executes(ctx -> capabilities(ctx.getSource(), "transfer_dump", "")));
        transfer.then(literal("inspect").then(argument("target", StringArgument.greedyString())
                .executes(ctx -> capabilities(ctx.getSource(), "transfer_inspect", StringArgument.getString(ctx, "target")))));
        var caps = literal("capabilities");
        for (String action : java.util.List.of("list", "dump"))
            caps.then(literal(action).executes(ctx -> capabilities(ctx.getSource(), action, "")));
        for (String action : java.util.List.of("inspect", "providers"))
            caps.then(literal(action).then(argument("target", StringArgument.greedyString())
                    .executes(ctx -> capabilities(ctx.getSource(), action, StringArgument.getString(ctx, "target")))));
        var attachments = literal("attachments");
        for (String action : java.util.List.of("list", "dump"))
            attachments.then(literal(action).executes(ctx -> attachments(ctx.getSource(), action, "")));
        attachments.then(literal("inspect").then(argument("target", StringArgument.greedyString())
                .executes(ctx -> attachments(ctx.getSource(), "inspect", StringArgument.getString(ctx, "target")))));
        var reload = literal("reload").requires(hasPermission(LEVEL_SERVER))
                .executes(ctx -> reload(ctx.getSource(), "run", ""));
        for (String action : java.util.List.of("packs","listeners","registries","dump"))
            reload.then(literal(action).executes(ctx -> reload(ctx.getSource(), action, "")));
        reload.then(literal("explain").then(argument("resource", StringArgument.greedyString())
                .executes(ctx -> reload(ctx.getSource(), "explain", StringArgument.getString(ctx, "resource")))));
        dispatcher.register(reload);
        dispatcher.register(literal("fish").requires(hasPermission(LEVEL_SERVER))
                .then(reload).then(maps).then(attachments).then(caps).then(transfer).then(payload).then(config).then(modifier));
        EffectCommands.register(dispatcher);
        EnchantCommand.register(dispatcher);
        GameModeCommand.register(dispatcher);
        GiveCommand.register(dispatcher);
        HelpCommand.register(dispatcher);
        KillCommand.register(dispatcher);
        SetBlockCommand.register(dispatcher);
        SummonCommand.register(dispatcher);
        TeleportCommand.register(dispatcher);
        TimeCommand.register(dispatcher);
    }

    private static int reload(CommandSourceStack source, String action, String query) {
        try {
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, query.trim());
            for (String line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    private static int modifier(CommandSourceStack source, String action, String query) {
        try {
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.ModifierDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, query.trim());
            for (String line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    private static int configs(CommandSourceStack source, String target) {
        var lines = net.neoforged.fml.config.ModConfig.describe(target);
        for (var line : lines) source.sendSuccess(line, false);
        if (lines.isEmpty()) source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.fish.config.none"));
        return lines.size();
    }

    private static int payload(CommandSourceStack source, String action, String query) {
        try {
            Object target = action.equals("connection") ? attachmentTarget(source, new String[]{"player", query.trim()}) : query.trim();
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.PayloadDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, target);
            for (String line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    private static int capabilities(CommandSourceStack source, String action, String query) {
        try {
            Object target = query.trim();
            if (action.equals("inspect") || action.equals("transfer_inspect")) {
                String[] args = query.trim().split("\\s+");
                if (args.length == 1 && args[0].equals("hand")) {
                    if (source.getPlayer() == null) throw new IllegalArgumentException("Player required");
                    target = source.getPlayer().getHeldItemStack();
                } else if (args.length == 4 && args[0].equals("block")) {
                    var world = source.getLevel() != null ? source.getLevel() : source.getServer().worldServerForDimension(0);
                    int x = Integer.parseInt(args[1]), y = Integer.parseInt(args[2]), z = Integer.parseInt(args[3]);
                    if (!world.isWithinBlockBounds(x, y, z) || !world.blockExists(x, y, z))
                        throw new IllegalArgumentException("Position not loaded");
                    target = action.equals("transfer_inspect")
                            ? new org.moddedmite.fishloader.builtin.highway.api.diagnostics.CapabilityDiagnostics.Position(world, x, y, z)
                            : world.getBlock(x, y, z);
                } else if (args.length == 2 && (args[0].equals("player") || args[0].equals("entity"))) {
                    target = attachmentTarget(source, args);
                } else throw new IllegalArgumentException("Expected hand, player <name>, entity <id> or block <x> <y> <z>");
            }
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.CapabilityDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, target);
            for (String line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    private static int attachments(CommandSourceStack source, String action, String query) {
        try {
            Object target = action.equals("inspect") ? attachmentTarget(source, query.trim().split("\\s+")) : null;
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.AttachmentDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, target);
            for (String line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    private static Object attachmentTarget(CommandSourceStack source, String[] args) {
        var server = java.util.Objects.requireNonNull(source.getServer(), "Server unavailable");
        var world = source.getLevel() != null ? source.getLevel() : server.worldServerForDimension(0);
        if (args.length == 1 && args[0].equals("level")) return world;
        if (args.length == 1 && args[0].equals("session")) return world.getSessionData();
        if (args.length == 2 && args[0].equals("player"))
            return server.getConfigurationManager().getPlayerForUsername(args[1]);
        if (args.length == 2 && args[0].equals("entity")) return world.getEntityByID(Integer.parseInt(args[1]));
        boolean block = args.length == 4 && args[0].equals("block");
        if (block || args.length == 3 && args[0].equals("chunk")) {
            int x = Integer.parseInt(args[1]), z = Integer.parseInt(args[args.length - 1]);
            int cx = block ? x >> 4 : x, cz = block ? z >> 4 : z;
            if (!world.getChunkProvider().chunkExists(cx, cz)) throw new IllegalArgumentException("Chunk not loaded");
            var chunk = world.getChunkFromChunkCoords(cx, cz);
            if (!block) return chunk;
            int y = Integer.parseInt(args[2]);
            for (Object value : chunk.chunkTileEntityMap.values())
                if (value instanceof net.minecraft.TileEntity tile && tile.xCoord == x && tile.yCoord == y && tile.zCoord == z)
                    return tile;
            throw new IllegalArgumentException("No loaded block entity");
        }
        throw new IllegalArgumentException("Expected player <name>, entity <id>, block <x> <y> <z>, chunk <x> <z>, level or session");
    }

    private static int dataMaps(CommandSourceStack source, String action, String arguments) {
        try {
            var lines = org.moddedmite.fishloader.builtin.highway.api.diagnostics.DataMapDiagnostics.of(net.minecraft.Packet.class)
                    .execute(action, arguments);
            for (var line : lines) source.sendSuccess(line, false);
            return lines.size();
        } catch (java.io.IOException | RuntimeException error) {
            source.sendFailure(error.toString());
            return 0;
        }
    }

    public static String trimOptionalPrefix(String command) {
        String trimmed = command.trim();
        return trimmed.startsWith(COMMAND_PREFIX) ? trimmed.substring(1) : trimmed;
    }

    public int performPrefixedCommand(CommandSourceStack sender, String command) {
        String clean = trimOptionalPrefix(command);
        return performCommand(sender, this.parseBox.parse(clean, ParseContext.of(sender, this.buildContext.registries())), clean);
    }

    /**
     * Attempts to execute a Brigadier command. Returns {@link OptionalInt#empty()} when the root
     * command is unknown so the caller can fall back to legacy MITE command handling.
     */
    public OptionalInt tryPerformPrefixedCommand(CommandSourceStack sender, String command) {
        return tryPerformPrefixedCommand(sender, command, ignored -> OptionalInt.empty());
    }

    private static String extractRootLiteral(String command) {
        String trimmed = trimOptionalPrefix(command);
        int end = 0;
        while (end < trimmed.length() && !Character.isWhitespace(trimmed.charAt(end))) {
            end++;
        }
        return trimmed.substring(0, end);
    }

    public OptionalInt tryPerformPrefixedCommand(CommandSourceStack sender, String command,
                                                 Function<String, OptionalInt> legacy) {
        String clean = trimOptionalPrefix(command);
        if (clean.isEmpty()) return legacy.apply(command);
        var parsed = parseBox.parse(clean, ParseContext.of(sender, buildContext.registries()));
        var selected = selectCommand(sender, parsed, clean);
        if (selected == null) return OptionalInt.of(0);
        if (selected.isEmpty()) {
            String rootName = extractRootLiteral(selected.commandString());
            if (!rootName.isEmpty() && this.parseBox.dispatcher().getRoot().getChild(rootName) != null) {
                sender.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.generic.permission"));
                return OptionalInt.of(0);
            }
            // Preserve the original slash and spacing unless a listener replaced the parse.
            return legacy.apply(selected == parsed ? command : selected.commandString());
        }
        return OptionalInt.of(execute(sender, selected));
    }

    public static int performCommand(CommandSourceStack sender, ParseBox.Result parsed, String commandString) {
        var selected = selectCommand(sender, parsed, commandString);
        return selected == null ? 0 : execute(sender, selected);
    }

    @Nullable
    private static ParseBox.Result selectCommand(CommandSourceStack sender, ParseBox.Result parsed, String command) {
        var event = NeoForge.EVENT_BUS.post(new CommandEvent(sender, parsed));
        if (!event.isCanceled()) return event.getParseResults();
        Throwable error = event.getException();
        if (error != null) {
            sender.sendFailure(error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            System.getLogger(Commands.class.getName()).log(System.Logger.Level.ERROR, "/" + command, error);
        }
        return null;
    }

    private static int execute(CommandSourceStack sender, ParseBox.Result parsed) {
        ContextChain<CommandSourceStack> chain = finishParsing(parsed, sender);
        if (chain == null) {
            return 0;
        }
        try {
            return chain.executeAll(sender, (context, success, result) -> {});
        } catch (CommandSyntaxException e) {
            reportSyntaxException(sender, e);
            return 0;
        } catch (Exception e) {
            String detail = e.getMessage() == null ? e.getClass().getName() : e.getMessage();
            sender.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions("command.failed", detail));
            return 0;
        }
    }

    @Nullable
    private static ContextChain<CommandSourceStack> finishParsing(ParseBox.Result command, CommandSourceStack sender) {
        try {
            return command.unpack();
        } catch (CommandSyntaxException e) {
            reportSyntaxException(sender, e);
            return null;
        }
    }

    private static void reportSyntaxException(CommandSourceStack sender, CommandSyntaxException e) {
        sender.sendFailure(TranslatableMessage.toComponent(e.getRawMessage()));
        if (e.getInput() != null && e.getCursor() >= 0) {
            int cursor = Math.min(e.getInput().length(), e.getCursor());
            StringBuilder snippet = new StringBuilder();
            if (cursor > 10) {
                snippet.append("...");
            }
            snippet.append(e.getInput(), Math.max(0, cursor - 10), cursor);
            ChatMessageComponent context = ChatMessageComponent.createFromText(snippet.toString())
                    .setColor(EnumChatFormatting.GRAY);
            if (cursor < e.getInput().length()) {
                context.appendComponent(ChatMessageComponent.createFromText(e.getInput().substring(cursor))
                        .setColor(EnumChatFormatting.RED)
                        .setUnderline(true));
            }
            context.appendComponent(ChatMessageComponent.createFromTranslationKey("command.context.here")
                    .setColor(EnumChatFormatting.RED)
                    .setItalic(true));
            sender.sendSystemMessage(context);
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> literal(String literal) {
        return LiteralArgumentBuilder.literal(literal);
    }

    public static <T> RequiredArgumentBuilder<CommandSourceStack, T> argument(String name, ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    public static <T extends PermissionSetSupplier> PermissionProviderCheck<T> hasPermission(PermissionCheck permission) {
        return new PermissionProviderCheck<>(permission);
    }

    public static <T extends PermissionSetSupplier> PermissionProviderCheck<T> hasPermission(PermissionLevel level) {
        return hasPermission(CommandPermissionLevels.forLevel(level));
    }

    public static <T extends PermissionSetSupplier> PermissionProviderCheck<T> hasPermission(int level) {
        return hasPermission(CommandPermissionLevels.forLevel(level));
    }

    public static Predicate<String> createValidator(ParseFunction parser) {
        return value -> {
            try {
                parser.parse(new StringReader(value));
                return true;
            } catch (CommandSyntaxException ignored) {
                return false;
            }
        };
    }

    public static void validateParseResults(ParseResults<?> command) throws CommandSyntaxException {
        CommandSyntaxException parseException = getParseException(command);
        if (parseException != null) {
            throw parseException;
        }
    }

    @Nullable
    public static CommandSyntaxException getParseException(ParseResults<?> parse) {
        if (!parse.getReader().canRead()) {
            return null;
        }
        if (parse.getExceptions().size() == 1) {
            return parse.getExceptions().values().iterator().next();
        }
        return parse.getContext().getRange().isEmpty()
                ? CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().createWithContext(parse.getReader())
                : CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(parse.getReader());
    }

    public void sendCommands(ServerPlayer player) {
        ServerCommandNetwork.sendCommands(player);
    }

    public CommandDispatcher<CommandSourceStack> getDispatcher() {
        return this.dispatcher;
    }

    public SuggestionBox suggestionBox() {
        return this.suggestionBox;
    }

    public ParseBox parseBox() {
        return this.parseBox;
    }

    public CommandBuildContext buildContext() {
        return this.buildContext;
    }

    @FunctionalInterface
    public interface ParseFunction {
        void parse(StringReader reader) throws CommandSyntaxException;
    }

    public enum CommandSelection {
        ALL(true, true),
        DEDICATED(true, false),
        INTEGRATED(false, true);

        public final boolean includeDedicated;
        public final boolean includeIntegrated;

        CommandSelection(boolean includeDedicated, boolean includeIntegrated) {
            this.includeDedicated = includeDedicated;
            this.includeIntegrated = includeIntegrated;
        }
    }
}
