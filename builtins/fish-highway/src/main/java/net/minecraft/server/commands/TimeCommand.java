package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatMessageComponent;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.server.MinecraftServer;

public final class TimeCommand {
    private TimeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("time")
                .requires(Commands.hasPermission(Commands.LEVEL_DEV))
                .then(Commands.literal("set")
                        .then(Commands.literal("day").executes(ctx -> setTime(ctx.getSource(), 1000L)))
                        .then(Commands.literal("noon").executes(ctx -> setTime(ctx.getSource(), 6000L)))
                        .then(Commands.literal("night").executes(ctx -> setTime(ctx.getSource(), 13000L)))
                        .then(Commands.literal("midnight").executes(ctx -> setTime(ctx.getSource(), 18000L)))
                        .then(Commands.argument("time", LongArgument.longArg(0L))
                                .executes(ctx -> setTime(ctx.getSource(), LongArgument.getLong(ctx, "time")))))
                .then(Commands.literal("add")
                        .then(Commands.argument("time", LongArgument.longArg(0L))
                                .executes(ctx -> addTime(ctx.getSource(), LongArgument.getLong(ctx, "time")))))
                .then(Commands.literal("query")
                        .then(Commands.literal("daytime").executes(ctx -> queryTime(ctx.getSource(), QueryType.DAYTIME)))
                        .then(Commands.literal("gametime").executes(ctx -> queryTime(ctx.getSource(), QueryType.GAMETIME)))
                        .then(Commands.literal("day").executes(ctx -> queryTime(ctx.getSource(), QueryType.DAY)))));
    }

    private enum QueryType {
        DAYTIME, GAMETIME, DAY
    }

    private static int setTime(CommandSourceStack source, long time) {
        MinecraftServer server = source.getServer();
        if (server != null && server.worldServers != null) {
            for (WorldServer level : server.worldServers) {
                if (level != null) {
                    level.setTotalWorldTime(time, true);
                }
            }
        } else if (source.getLevel() != null) {
            source.getLevel().setTotalWorldTime(time, true);
        }
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.set", time), true);
        return (int) (time % 24000L);
    }

    private static int addTime(CommandSourceStack source, long delta) {
        long resulting = 0L;
        MinecraftServer server = source.getServer();
        if (server != null && server.worldServers != null) {
            for (WorldServer level : server.worldServers) {
                if (level != null) {
                    long next = level.getTotalWorldTime() + delta;
                    level.setTotalWorldTime(next, true);
                    resulting = next;
                }
            }
        } else if (source.getLevel() != null) {
            resulting = source.getLevel().getTotalWorldTime() + delta;
            source.getLevel().setTotalWorldTime(resulting, true);
        }
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.added", delta), true);
        return (int) (resulting % 24000L);
    }

    private static int queryTime(CommandSourceStack source, QueryType type) {
        WorldServer level = source.getLevel();
        if (level == null) {
            source.sendFailure(ChatMessageComponent.createFromTranslationKey("commands.time.no_world"));
            return 0;
        }
        int result = switch (type) {
            case DAYTIME -> level.getTimeOfDay();
            case GAMETIME -> (int) (level.getTotalWorldTime() % Integer.MAX_VALUE);
            case DAY -> level.getDayOfWorld();
        };
        source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.time.query", result), false);
        return result;
    }
}
