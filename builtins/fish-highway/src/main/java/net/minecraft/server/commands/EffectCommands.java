package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.Potion;
import net.minecraft.PotionEffect;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class EffectCommands {
    public static final ResourceKey<Registry<Potion>> POTION_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("potion"));
    private static final SimpleCommandExceptionType ERROR_GIVE_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "commands.effect.give.failed",
                    "Unable to apply this effect (the target is either immune to effects, or has something stronger)"
            ));
    private static final SimpleCommandExceptionType ERROR_CLEAR_EVERYTHING_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "commands.effect.clear.everything.failed",
                    "Target has no effects to remove"
            ));
    private static final SimpleCommandExceptionType ERROR_CLEAR_SPECIFIC_FAILED =
            new SimpleCommandExceptionType(TranslatableMessage.of(
                    "commands.effect.clear.specific.failed",
                    "Target doesn't have the requested effect"
            ));

    private EffectCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("effect")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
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
                                        .then(Commands.argument("seconds", IntegerArgument.integer(1, 1000000))
                                                .executes(ctx -> giveEffect(
                                                        ctx.getSource(),
                                                        EntityArgument.getEntities(ctx, "targets"),
                                                        ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                        IntegerArgument.getInteger(ctx, "seconds"),
                                                        0,
                                                        false
                                                ))
                                                .then(Commands.argument("amplifier", IntegerArgument.integer(0, 255))
                                                        .executes(ctx -> giveEffect(
                                                                ctx.getSource(),
                                                                EntityArgument.getEntities(ctx, "targets"),
                                                                ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                                IntegerArgument.getInteger(ctx, "seconds"),
                                                                IntegerArgument.getInteger(ctx, "amplifier"),
                                                                false
                                                        ))
                                                        .then(Commands.argument("hideParticles", BooleanArgument.bool())
                                                                .executes(ctx -> giveEffect(
                                                                        ctx.getSource(),
                                                                        EntityArgument.getEntities(ctx, "targets"),
                                                                        ResourceArgument.getResource(ctx, "effect", POTION_REGISTRY),
                                                                        IntegerArgument.getInteger(ctx, "seconds"),
                                                                        IntegerArgument.getInteger(ctx, "amplifier"),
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
        EntityLivingBase lastApplied = null;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                living.addPotionEffect(new PotionEffect(potion.getId(), durationTicks, amplifier, ambient));
                lastApplied = living;
                applied++;
            }
        }
        if (applied == 0) {
            throw ERROR_GIVE_FAILED.create();
        }
        if (applied == 1 && lastApplied != null) {
            EntityLivingBase target = lastApplied;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.success",
                            ChatMessageComponent.createFromTranslationKey(potion.getName()),
                            potion.getId(),
                            amplifier,
                            target.getEntityName(),
                            seconds
                    ),
                    true
            );
        } else {
            int count = applied;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.give.success.multiple",
                            ChatMessageComponent.createFromTranslationKey(potion.getName()),
                            count
                    ),
                    true
            );
        }
        return applied;
    }

    private static int clearEffects(CommandSourceStack source, Collection<? extends Entity> targets) throws CommandSyntaxException {
        int cleared = 0;
        EntityLivingBase lastCleared = null;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                living.clearActivePotions();
                lastCleared = living;
                cleared++;
            }
        }
        if (cleared == 0) {
            throw ERROR_CLEAR_EVERYTHING_FAILED.create();
        }
        if (cleared == 1 && lastCleared != null) {
            EntityLivingBase target = lastCleared;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.success.removed.all",
                            target.getEntityName()
                    ),
                    true
            );
        } else {
            int count = cleared;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.clear.everything.success.multiple",
                            count
                    ),
                    true
            );
        }
        return cleared;
    }

    private static int clearEffect(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            Holder.Reference<Potion> effect
    ) throws CommandSyntaxException {
        int id = effect.value().getId();
        int cleared = 0;
        EntityLivingBase lastCleared = null;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living && living.getActivePotionEffect(id) != null) {
                living.removePotionEffect(id);
                lastCleared = living;
                cleared++;
            }
        }
        if (cleared == 0) {
            throw ERROR_CLEAR_SPECIFIC_FAILED.create();
        }
        if (cleared == 1 && lastCleared != null) {
            EntityLivingBase target = lastCleared;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.success.removed",
                            ChatMessageComponent.createFromTranslationKey(effect.value().getName()),
                            target.getEntityName()
                    ),
                    true
            );
        } else {
            int count = cleared;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.clear.specific.success.multiple",
                            ChatMessageComponent.createFromTranslationKey(effect.value().getName()),
                            count
                    ),
                    true
            );
        }
        return cleared;
    }
}
