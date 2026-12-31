package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import net.minecraft.ChatMessageComponent;
import net.minecraft.ItemStack;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;

public final class GiveCommand {
    private static final int MAX_GIVE_COUNT = 64 * 100;

    private GiveCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("give")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("item", ItemArgument.item())
                                .executes(ctx -> giveItem(
                                        ctx.getSource(),
                                        ItemArgument.getItem(ctx, "item"),
                                        EntityArgument.getPlayers(ctx, "targets"),
                                        1
                                ))
                                .then(Commands.argument("count", IntegerArgument.integer(1, MAX_GIVE_COUNT))
                                        .executes(ctx -> giveItem(
                                                ctx.getSource(),
                                                ItemArgument.getItem(ctx, "item"),
                                                EntityArgument.getPlayers(ctx, "targets"),
                                                IntegerArgument.getInteger(ctx, "count")
                                        ))))));
    }

    private static int giveItem(CommandSourceStack source, ItemInput itemInput, Collection<ServerPlayer> targets, int count) {
        int maxStack = Math.max(1, itemInput.getItem().getItemStackLimit(itemInput.metadata(), 0));
        String displayName = resolveDisplayName(itemInput);
        int itemId = itemInput.getItem().itemID;
        for (ServerPlayer player : targets) {
            int remaining = count;
            while (remaining > 0) {
                int batch = Math.min(maxStack, remaining);
                ItemStack stack = itemInput.createItemStack(batch);
                player.inventory.addItemStackToInventoryOrDropIt(stack);
                remaining -= batch;
            }
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.give.success",
                            displayName,
                            itemId,
                            count,
                            player.getEntityName()
                    ),
                    true
            );
        }
        return targets.size();
    }

    private static String resolveDisplayName(ItemInput itemInput) {
        try {
            ItemStack sample = itemInput.createItemStack(1);
            String name = itemInput.getItem().getItemDisplayName(sample);
            if (name != null && !name.isBlank()) {
                return name;
            }
        } catch (Throwable ignored) {
        }
        return itemInput.item().key().identifier().toString();
    }
}
