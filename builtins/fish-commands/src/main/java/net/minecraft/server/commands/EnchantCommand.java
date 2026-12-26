package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import net.minecraft.Enchantment;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.ItemStack;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.PrimitiveArguments;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class EnchantCommand {
    public static final ResourceKey<Registry<Enchantment>> ENCHANTMENT_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("enchantment"));
    private static final Dynamic2CommandExceptionType ERROR_LEVEL_TOO_HIGH =
            new Dynamic2CommandExceptionType((level, max) -> new LiteralMessage(level + " is higher than the maximum level of " + max + " supported by that enchantment"));
    private static final SimpleCommandExceptionType ERROR_NOTHING_HAPPENED =
            new SimpleCommandExceptionType(new LiteralMessage("Nothing changed. The target is either not holding an item or the enchantment cannot be applied"));

    private EnchantCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("enchant")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.argument("targets", EntityArgument.entities())
                        .then(Commands.argument("enchantment", ResourceArgument.resource(ENCHANTMENT_REGISTRY))
                                .executes(ctx -> enchant(
                                        ctx.getSource(),
                                        EntityArgument.getEntities(ctx, "targets"),
                                        ResourceArgument.getResource(ctx, "enchantment", ENCHANTMENT_REGISTRY),
                                        1
                                ))
                                .then(Commands.argument("level", PrimitiveArguments.integer(1))
                                        .executes(ctx -> enchant(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                ResourceArgument.getResource(ctx, "enchantment", ENCHANTMENT_REGISTRY),
                                                PrimitiveArguments.getInteger(ctx, "level")
                                        ))))));
    }

    private static int enchant(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            Holder.Reference<Enchantment> holder,
            int level
    ) throws CommandSyntaxException {
        Enchantment enchantment = holder.value();
        int maxLevel = Math.max(1, enchantment.getNumLevels());
        if (level > maxLevel) {
            throw ERROR_LEVEL_TOO_HIGH.create(level, maxLevel);
        }
        int applied = 0;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                ItemStack held = living.getHeldItemStack();
                if (held != null) {
                    held.addEnchantment(enchantment, level);
                    applied++;
                }
            }
        }
        if (applied == 0) {
            throw ERROR_NOTHING_HAPPENED.create();
        }
        source.sendSuccess("Applied enchantment " + holder.key().identifier() + " " + level + " to " + applied + " target(s)", true);
        return applied;
    }
}
