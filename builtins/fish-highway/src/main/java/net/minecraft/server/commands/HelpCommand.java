package net.minecraft.server.commands;

import com.google.common.collect.Iterables;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.tree.CommandNode;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.PrimitiveArguments;

public final class HelpCommand {
    private static final SimpleCommandExceptionType ERROR_FAILED =
            new SimpleCommandExceptionType(new LiteralMessage("Unknown command or insufficient permissions"));

    private HelpCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("help")
                .executes(ctx -> {
                    Map<CommandNode<CommandSourceStack>, String> usage =
                            dispatcher.getSmartUsage(dispatcher.getRoot(), ctx.getSource());
                    for (String line : usage.values()) {
                        ctx.getSource().sendSuccess("/" + line, false);
                    }
                    return usage.size();
                })
                .then(Commands.argument("command", PrimitiveArguments.greedyString())
                        .executes(ctx -> {
                            String query = PrimitiveArguments.getString(ctx, "command");
                            ParseResults<CommandSourceStack> parsed = dispatcher.parse(query, ctx.getSource());
                            if (parsed.getContext().getNodes().isEmpty()) {
                                throw ERROR_FAILED.create();
                            }
                            Map<CommandNode<CommandSourceStack>, String> usage = dispatcher.getSmartUsage(
                                    Iterables.getLast(parsed.getContext().getNodes()).getNode(),
                                    ctx.getSource()
                            );
                            for (String line : usage.values()) {
                                ctx.getSource().sendSuccess("/" + parsed.getReader().getString() + " " + line, false);
                            }
                            return usage.size();
                        })));
    }
}
