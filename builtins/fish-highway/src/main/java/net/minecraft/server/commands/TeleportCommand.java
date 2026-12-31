package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.ServerPlayer;
import net.minecraft.Vec3;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.PlayerTravel;

public final class TeleportCommand {
    private TeleportCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var node = dispatcher.register(Commands.literal("teleport")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                .then(Commands.argument("location", Vec3Argument.vec3())
                        .executes(ctx -> teleportToPos(
                                ctx.getSource(),
                                Collections.singleton(ctx.getSource().getEntityOrException()),
                                ctx.getSource().getLevel(),
                                Vec3Argument.getCoordinates(ctx, "location"),
                                null
                        ))
                        .then(Commands.literal("in")
                                .then(Commands.argument("dimension", DimensionArgument.dimension())
                                        .executes(ctx -> teleportToPos(
                                                ctx.getSource(),
                                                Collections.singleton(ctx.getSource().getEntityOrException()),
                                                DimensionArgument.getDimension(ctx, "dimension"),
                                                Vec3Argument.getCoordinates(ctx, "location"),
                                                null
                                        )))))
                .then(Commands.argument("targets", EntityArgument.entities())
                        .executes(ctx -> teleportToEntity(
                                ctx.getSource(),
                                Collections.singleton(ctx.getSource().getEntityOrException()),
                                EntityArgument.getEntity(ctx, "targets")
                        ))
                        .then(Commands.argument("location", Vec3Argument.vec3())
                                .executes(ctx -> teleportToPos(
                                        ctx.getSource(),
                                        EntityArgument.getEntities(ctx, "targets"),
                                        ctx.getSource().getLevel(),
                                        Vec3Argument.getCoordinates(ctx, "location"),
                                        null
                                ))
                                .then(Commands.argument("rotation", RotationArgument.rotation())
                                        .executes(ctx -> teleportToPos(
                                                ctx.getSource(),
                                                EntityArgument.getEntities(ctx, "targets"),
                                                ctx.getSource().getLevel(),
                                                Vec3Argument.getCoordinates(ctx, "location"),
                                                RotationArgument.getRotation(ctx, "rotation")
                                        )))
                                .then(Commands.literal("in")
                                        .then(Commands.argument("dimension", DimensionArgument.dimension())
                                                .executes(ctx -> teleportToPos(
                                                        ctx.getSource(),
                                                        EntityArgument.getEntities(ctx, "targets"),
                                                        DimensionArgument.getDimension(ctx, "dimension"),
                                                        Vec3Argument.getCoordinates(ctx, "location"),
                                                        null
                                                )))))
                        .then(Commands.argument("destination", EntityArgument.entity())
                                .executes(ctx -> teleportToEntity(
                                        ctx.getSource(),
                                        EntityArgument.getEntities(ctx, "targets"),
                                        EntityArgument.getEntity(ctx, "destination")
                                )))));
        dispatcher.register(Commands.literal("tp")
                .requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
                .redirect(node));
    }

    private static int teleportToEntity(CommandSourceStack source, Collection<? extends Entity> targets, Entity destination) {
        WorldServer targetLevel = destination.worldObj instanceof WorldServer ws ? ws : source.getLevel();
        int moved = 0;
        for (Entity entity : targets) {
            if (performTeleport(source, entity, targetLevel, destination.posX, destination.posY, destination.posZ,
                    destination.rotationYaw, destination.rotationPitch)) moved++;
        }
        if (moved == 0) return 0;
        if (targets.size() == 1) {
            String targetName = targets.iterator().next().getEntityName();
            String destinationName = destination.getEntityName();
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions("commands.tp.success", targetName, destinationName),
                    true
            );
        } else {
            int count = moved;
            String destinationName = destination.getEntityName();
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.teleport.success.entity.multiple",
                            count,
                            destinationName
                    ),
                    true
            );
        }
        return moved;
    }

    private static int teleportToPos(
            CommandSourceStack source,
            Collection<? extends Entity> targets,
            @Nullable WorldServer targetLevel,
            Coordinates position,
            @Nullable Coordinates rotation
    ) throws CommandSyntaxException {
        Vec3 pos = position.getPosition(source);
        float[] rot = rotation != null ? rotation.getRotation(source) : null;
        int moved = 0;
        for (Entity entity : targets) {
            float yaw = rot != null ? rot[0] : entity.rotationYaw;
            float pitch = rot != null ? rot[1] : entity.rotationPitch;
            if (performTeleport(source, entity, targetLevel, pos.xCoord, pos.yCoord, pos.zCoord, yaw, pitch)) moved++;
        }
        if (moved == 0) return 0;
        if (targets.size() == 1) {
            String targetName = targets.iterator().next().getEntityName();
            String xText = String.format(Locale.ROOT, "%.2f", pos.xCoord);
            String yText = String.format(Locale.ROOT, "%.2f", pos.yCoord);
            String zText = String.format(Locale.ROOT, "%.2f", pos.zCoord);
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.tp.success.coordinates",
                            targetName,
                            xText,
                            yText,
                            zText
                    ),
                    true
            );
        } else {
            int count = moved;
            String coordsText = String.format(Locale.ROOT, "%.2f, %.2f, %.2f", pos.xCoord, pos.yCoord, pos.zCoord);
            source.sendSuccess(
                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.teleport.success.location.multiple",
                            count,
                            coordsText
                    ),
                    true
            );
        }
        return moved;
    }

    private static boolean performTeleport(
            CommandSourceStack source,
            Entity entity,
            @Nullable WorldServer targetLevel,
            double x,
            double y,
            double z,
            float yaw,
            float pitch
    ) {
        if (targetLevel != null && entity.worldObj != targetLevel) {
            int targetDim = targetLevel.provider.dimensionId;
            if (entity instanceof ServerPlayer player) {
                if (targetLevel.provider instanceof Dimensions.Provider || player.worldObj.provider instanceof Dimensions.Provider) {
                    var task = PlayerTravel.teleportCommand(player,targetLevel,new PlayerTravel.Position(x,y,z),
                            () -> Commands.hasPermission(Commands.LEVEL_OWNERS).test(source));
                    if (task.result().isEmpty()) {
                        source.sendSuccess(
                                () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                                        "commands.teleport.transfer.preparing",
                                        player.getEntityName()
                                ),
                                false
                        );
                    }
                    task.completion().thenAccept(result -> {
                        if (result == PlayerTravel.Result.MOVED) {
                            player.playerNetServerHandler.setPlayerLocation(x, y, z, yaw, pitch);
                            source.sendSuccess(
                                    () -> ChatMessageComponent.createFromTranslationWithSubstitutions(
                                            "commands.teleport.transfer.success",
                                            player.getEntityName(),
                                            DimensionArgument.fromNumericDimensionId(targetDim)
                                    ),
                                    true
                            );
                        } else {
                            source.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions(
                                    "commands.teleport.transfer.failed.reason",
                                    player.getEntityName(),
                                    result
                            ));
                        }
                    });
                    return false; // No completed move in this command tick.
                } else if (source.getServer() != null && source.getServer().getConfigurationManager() != null) {
                    source.getServer().getConfigurationManager().transferPlayerToDimension(player, targetDim);
                }
                // A travel listener may have vetoed the transfer. Never reposition in the source world.
                if (player.worldObj != targetLevel || player.dimension != targetDim) {
                    source.sendFailure(ChatMessageComponent.createFromTranslationWithSubstitutions(
                            "commands.teleport.transfer.failed",
                            player.getEntityName(),
                            DimensionArgument.fromNumericDimensionId(targetDim)
                    ));
                    return false;
                }
            } else {
                entity.travelToDimension(targetDim);
            }
        }
        entity.mountEntity(null);
        if (entity instanceof ServerPlayer player && player.playerNetServerHandler != null) {
            player.playerNetServerHandler.setPlayerLocation(x, y, z, yaw, pitch);
        } else if (entity instanceof EntityLivingBase living) {
            living.setLocationAndAngles(x, y, z, yaw, pitch);
            living.setPositionAndUpdate(x, y, z);
        } else {
            entity.setLocationAndAngles(x, y, z, yaw, pitch);
        }
        return true;
    }
}
