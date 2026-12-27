package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.Damage;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;

public final class KillCommand {
    private KillCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("kill")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .executes(ctx -> kill(ctx.getSource(), Collections.singleton(ctx.getSource().getEntityOrException())))
                .then(Commands.argument("targets", EntityArgument.entities())
                        .executes(ctx -> kill(ctx.getSource(), EntityArgument.getEntities(ctx, "targets")))));
    }

    private static int kill(CommandSourceStack source, Collection<? extends Entity> targets) {
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                living.attackEntityFrom(new Damage(DamageSource.outOfWorld, Float.MAX_VALUE)
                        .setToMaximumAmount()
                        .setIgnoreSpecificImmunities());
            } else {
                entity.setDead();
            }
        }
        if (targets.size() == 1) {
            source.sendSuccess("Killed " + targets.iterator().next().getEntityName(), true);
        } else {
            source.sendSuccess("Killed " + targets.size() + " entities", true);
        }
        return targets.size();
    }
}
