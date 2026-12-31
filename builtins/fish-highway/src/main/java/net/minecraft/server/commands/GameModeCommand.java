package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EnumGameType;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameModeArgument;

public final class GameModeCommand {
    private GameModeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("gamemode")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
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
        for (ServerPlayer player : targets) {
            var previous = player.theItemInWorldManager.getGameType();
            player.setGameType(mode);
            var current = player.theItemInWorldManager.getGameType();
            if (current == previous) continue;
            player.fallDistance = 0.0F;
            count++;
            logGamemodeChange(source, player, current);
        }
        return count;
    }

    private static void logGamemodeChange(CommandSourceStack source, ServerPlayer player, EnumGameType mode) {
        ChatMessageComponent modeComponent = ChatMessageComponent.createFromTranslationKey("gameMode." + mode.getName());
        if (source.getEntity() == player) {
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.gamemode.success.self", modeComponent),
                    true
            );
        } else {
            player.sendChatToPlayer(ChatMessageComponent.createFromTranslationKey("gameMode.changed"));
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.gamemode.success.other",
                            player.getEntityName(),
                            modeComponent
                    ),
                    true
            );
        }
    }
}
