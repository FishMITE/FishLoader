package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Damage;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;

public final class KillCommand {
    private KillCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("kill")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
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
            Entity target = targets.iterator().next();
            if (target == source.getEntity()) {
                source.sendSuccess(() -> ChatMessageComponent.createFromTranslationKey("commands.kill.success"), true);
            } else {
                String name = target.getEntityName();
                source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.kill.success.single", name), true);
            }
        } else {
            int count = targets.size();
            source.sendSuccess(() -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.kill.success.multiple", count), true);
        }
        return targets.size();
    }
}
