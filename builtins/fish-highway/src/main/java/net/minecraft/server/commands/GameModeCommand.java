package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.EnumGameType;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameModeArgument;

public final class GameModeCommand {
    private GameModeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("gamemode")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("gamemode", GameModeArgument.gameMode())
                        .executes(ctx -> setMode(
                                ctx.getSource(),
                                Collections.singleton(ctx.getSource().getPlayerOrException()),
                                GameModeArgument.getGameMode(ctx, "gamemode")
                        ))
                        .then(Commands.argument("target", EntityArgument.players())
                                .executes(ctx -> setMode(
                                        ctx.getSource(),
                                        EntityArgument.getPlayers(ctx, "target"),
                                        GameModeArgument.getGameMode(ctx, "gamemode")
                                )))));
    }

    private static int setMode(CommandSourceStack source, Collection<ServerPlayer> targets, EnumGameType mode) {
        int count = 0;
        EnumGameType applied = null;
        boolean mixed = false;
        for (ServerPlayer player : targets) {
            var previous = player.theItemInWorldManager.getGameType();
            player.setGameType(mode);
            var current = player.theItemInWorldManager.getGameType();
            if (current == previous) continue;
            mixed |= applied != null && applied != current;
            applied = current;
            count++;
        }
        if (count == 0) return 0;
        if (mixed) {
            source.sendSuccess("Changed game mode for " + count + " players", true);
            return count;
        }
        String modeName = applied.name().toLowerCase(java.util.Locale.ROOT);
        if (targets.size() == 1) {
            ServerPlayer only = targets.iterator().next();
            if (source.getEntity() == only) {
                source.sendSuccess("Set own game mode to " + modeName, true);
            } else {
                source.sendSuccess("Set " + only.getEntityName() + "'s game mode to " + modeName, true);
            }
        } else {
            source.sendSuccess("Set " + count + " players' game mode to " + modeName, true);
        }
        return count;
    }
}
