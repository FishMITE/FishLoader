package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.Potion;
import net.minecraft.PotionEffect;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.PrimitiveArguments;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class EffectCommands {
    public static final ResourceKey<Registry<Potion>> POTION_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("potion"));
    private static final SimpleCommandExceptionType ERROR_GIVE_FAILED =
            new SimpleCommandExceptionType(new LiteralMessage("Unable to apply this effect (the target is either immune to effects, or has something stronger)"));
    private static final SimpleCommandExceptionType ERROR_CLEAR_EVERYTHING_FAILED =
            new SimpleCommandExceptionType(new LiteralMessage("Target has no effects to remove"));

    private EffectCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("effect")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(Commands.literal("clear")
                        .executes(ctx -> clearEffects(ctx.getSource(), Collections.singleton(ctx.getSource().getEntityOrException())))
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .executes(ctx -> clearEffects(ctx.getSource(), EntityArgument.getEntities(ctx, "targets")))
                                .then(Commands.argument("effect", ResourceArgument.resource(POTION_REGISTRY))
                                        .executes(ctx -> clearEffect(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY)
                                        )))))
                .then(Commands.literal("give")
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .then(Commands.argument("effect", ResourceArgument.resource(POTION_REGISTRY))
                                        .executes(ctx -> giveEffect(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                30,
                                                0,
                                                false
                                        ))
                                        .then(Commands.argument("seconds", PrimitiveArguments.integer(1, 1000000))
                                                .executes(ctx -> giveEffect(
                                                        ctx.getSource(),
                                                        EntityArgument.getEntities(ctx, "targets"),
                                                        ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                        PrimitiveArguments.getInteger(ctx, "seconds"),
                                                        0,
                                                        false
                                                ))
                                                .then(Commands.argument("amplifier", PrimitiveArguments.integer(0, 255))
                                                        .executes(ctx -> giveEffect(
                                                                ctx.getSource(),
                                                                EntityArgument.getEntities(ctx, "targets"),
                                                                ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                                PrimitiveArguments.getInteger(ctx, "seconds"),
                                                                PrimitiveArguments.getInteger(ctx, "amplifier"),
                                                                false
                                                        ))
                                                        .then(Commands.argument("hideParticles", BooleanArgument.bool())
                                                                .executes(ctx -> giveEffect(
                                                                        ctx.getSource(),
                                                                        EntityArgument.getEntities(ctx, "targets"),
                                                                        ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                                        PrimitiveArguments.getInteger(ctx, "seconds"),
                                                                        PrimitiveArguments.getInteger(ctx, "amplifier"),
                                                                        BooleanArgument.getBool(ctx, "hideParticles")
                                                                )))))))));
    }

    private static int giveEffect(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            Holder.Reference<Potion> effect,
            int seconds,
            int amplifier,
            boolean ambient
    ) throws CommandSyntaxException {
        Potion potion = effect.value();
        int durationTicks = seconds * 20;
        int applied = 0;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                living.addPotionEffect(new PotionEffect(potion.getId(), durationTicks, amplifier, ambient));
                applied++;
            }
        }
        if (applied == 0) {
            throw ERROR_GIVE_FAILED.create();
        }
        source.sendSuccess("Applied effect " + effect.key().identifier() + " to " + applied + " target(s)", true);
        return applied;
    }

    private static int clearEffects(CommandSourceStack source, Collection<? extends Entity> targets) throws CommandSyntaxException {
        int cleared = 0;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                living.clearActivePotions();
                cleared++;
            }
        }
        if (cleared == 0) {
            throw ERROR_CLEAR_EVERYTHING_FAILED.create();
        }
        source.sendSuccess("Removed every effect from " + cleared + " target(s)", true);
        return cleared;
    }

    private static int clearEffect(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            Holder.Reference<Potion> effect
    ) throws CommandSyntaxException {
        int id = effect.value().getId();
        int cleared = 0;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living && living.getActivePotionEffect(id) != null) {
                living.removePotionEffect(id);
                cleared++;
            }
        }
        if (cleared == 0) {
            throw ERROR_CLEAR_EVERYTHING_FAILED.create();
        }
        source.sendSuccess("Removed effect " + effect.key().identifier() + " from " + cleared + " target(s)", true);
        return cleared;
    }
}
