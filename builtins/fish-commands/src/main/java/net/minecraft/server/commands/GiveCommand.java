package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.PrimitiveArguments;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;

public final class GiveCommand {
    private static final int MAX_GIVE_COUNT = 64 * 100;

    private GiveCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("give")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("item", ItemArgument.item())
                                .executes(ctx -> giveItem(
                                        ctx.getSource(),
                                        ItemArgument.getItem(ctx, "item"),
                                        EntityArgument.getPlayers(ctx, "targets"),
                                        1
                                ))
                                .then(Commands.argument("count", PrimitiveArguments.integer(1, MAX_GIVE_COUNT))
                                        .executes(ctx -> giveItem(
                                                ctx.getSource(),
                                                ItemArgument.getItem(ctx, "item"),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                PrimitiveArguments.getInteger(ctx, "count")
                                        ))))));
    }

    private static int giveItem(CommandSourceStack source, ItemInput itemInput, Collection<ServerPlayer> targets, int count) {
        int maxStack = Math.max(1, itemInput.getItem().getItemStackLimit(itemInput.metadata(), 0));
        for (ServerPlayer player : targets) {
            int remaining = count;
            while (remaining > 0) {
                int batch = Math.min(maxStack, remaining);
                ItemStack stack = itemInput.createItemStack(batch);
                player.inventory.addItemStackToInventoryOrDropIt(stack);
                remaining -= batch;
            }
        }
        String itemName = itemInput.item().key().identifier().toString();
        if (targets.size() == 1) {
            ServerPlayer only = targets.iterator().next();
            source.sendSuccess("Gave " + count + " [" + itemName + "] to " + only.getEntityName(), true);
        } else {
            source.sendSuccess("Gave " + count + " [" + itemName + "] to " + targets.size() + " players", true);
        }
        return targets.size();
    }
}
