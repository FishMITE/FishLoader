package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.Collections;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.neoforge.common.extensions.ILivingEntityExtension;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;

public final class EffectCommands {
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
                                .then(Commands.argument("effect", ResourceArgument.resource(Registries.MOB_EFFECT))
                                        .executes(ctx -> clearEffect(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                ResourceArgument.getResource(ctx, "effect", Registries.MOB_EFFECT)
                                        )))))
                .then(Commands.literal("give")
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .then(Commands.argument("effect", ResourceArgument.resource(Registries.MOB_EFFECT))
                                        .executes(ctx -> giveEffect(ctx, null, 0, false))
                                        .then(duration(Commands.literal("infinite"), ctx -> -1))
                                        .then(duration(Commands.argument("seconds", IntegerArgument.integer(1, 1000000)),
                                                ctx -> IntegerArgument.getInteger(ctx, "seconds")))))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> duration(ArgumentBuilder<CommandSourceStack, ?> node,
            java.util.function.ToIntFunction<CommandContext<CommandSourceStack>> seconds) {
        return node.executes(ctx -> giveEffect(ctx, seconds.applyAsInt(ctx), 0, false))
                .then(Commands.argument("amplifier", IntegerArgument.integer(0, 255))
                        .executes(ctx -> giveEffect(ctx, seconds.applyAsInt(ctx), IntegerArgument.getInteger(ctx, "amplifier"), false))
                        .then(Commands.argument("hideParticles", BooleanArgument.bool())
                                .executes(ctx -> giveEffect(ctx, seconds.applyAsInt(ctx), IntegerArgument.getInteger(ctx, "amplifier"),
                                        BooleanArgument.getBool(ctx, "hideParticles")))));
    }

    private static int giveEffect(CommandContext<CommandSourceStack> ctx, Integer seconds, int amplifier, boolean hideParticles)
            throws CommandSyntaxException {
        var source = ctx.getSource();
        var targets = EntityArgument.getEntities(ctx, "targets");
        var effect = ResourceArgument.getResource(ctx, "effect", Registries.MOB_EFFECT);
        var potion = effect.value();
        int durationTicks = seconds == null ? (potion.isInstantaneous() ? 1 : 600)
                : potion.isInstantaneous() || seconds == -1 ? seconds : seconds * 20;
        int applied = 0;
        EntityLivingBase lastApplied = null;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living) {
                var instance = new MobEffectInstance(effect, durationTicks, amplifier, false, !hideParticles);
                if (!((ILivingEntityExtension)living).addEffect(instance, source.getEntity())) continue;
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
                            ChatMessageComponent.createFromTranslationKey(potion.getDescriptionId()),
                            effect.key().identifier().toString(),
                            amplifier,
                            target.getEntityName(),
                            seconds == null ? 30 : seconds
                    ),
                    true
            );
        } else {
            int count = applied;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.give.success.multiple",
                            ChatMessageComponent.createFromTranslationKey(potion.getDescriptionId()),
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
                if (!((ILivingEntityExtension)living).removeAllEffects()) continue;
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
            Holder.Reference<MobEffect> effect
    ) throws CommandSyntaxException {
        int cleared = 0;
        EntityLivingBase lastCleared = null;
        for (Entity entity : targets) {
            if (entity instanceof EntityLivingBase living && ((ILivingEntityExtension)living).removeEffect(effect)) {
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
                            ChatMessageComponent.createFromTranslationKey(effect.value().getDescriptionId()),
                            target.getEntityName()
                    ),
                    true
            );
        } else {
            int count = cleared;
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.effect.clear.specific.success.multiple",
                            ChatMessageComponent.createFromTranslationKey(effect.value().getDescriptionId()),
                            count
                    ),
                    true
            );
        }
        return cleared;
    }
}
