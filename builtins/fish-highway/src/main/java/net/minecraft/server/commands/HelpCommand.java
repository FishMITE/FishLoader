package net.minecraft.server.commands;

import com.google.common.collect.Iterables;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.CommandNode;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class HelpCommand {
    private static final SimpleCommandExceptionType ERROR_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "commands.help.failed",
                    "Unknown command or insufficient permissions"
            ));

    private HelpCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var help = dispatcher.register(Commands.literal("help")
                .executes(ctx -> listHelp(dispatcher, ctx.getSource()))
                .then(Commands.argument("command", StringArgument.greedyString())
                        .executes(ctx -> showCommandHelp(dispatcher, ctx.getSource(), StringArgument.getString(ctx, "command")))));
        dispatcher.register(Commands.literal("?")
                .executes(ctx -> listHelp(dispatcher, ctx.getSource()))
                .redirect(help));
    }

    private static int listHelp(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source) {
        Map<CommandNode<CommandSourceStack>, String> usage =
                dispatcher.getSmartUsage(dispatcher.getRoot(), source);
        for (String line : usage.values()) {
            source.sendSuccess("/" + line, false);
        }
        return usage.size();
    }

    private static int showCommandHelp(
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSourceStack source,
            String query
    ) throws CommandSyntaxException {
        ParseResults<CommandSourceStack> parsed = dispatcher.parse(query, source);
        if (parsed.getContext().getNodes().isEmpty()) {
            throw ERROR_FAILED.create();
        }
        Map<CommandNode<CommandSourceStack>, String> usage = dispatcher.getSmartUsage(
                Iterables.getLast(parsed.getContext().getNodes()).getNode(),
                source
        );
        for (String line : usage.values()) {
            source.sendSuccess("/" + parsed.getReader().getString() + " " + line, false);
        }
        return usage.size();
    }
}
