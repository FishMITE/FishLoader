package net.minecraft.server.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.Collections;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.ServerPlayer;
import net.minecraft.Vec3;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.RotationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;

public final class TeleportCommand {
    private TeleportCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var node = dispatcher.register(Commands.literal("teleport")
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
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
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .redirect(node));
    }

    private static int teleportToEntity(CommandSourceStack source, Collection<? extends Entity> targets, Entity destination) {
        WorldServer targetLevel = destination.worldObj instanceof WorldServer ws ? ws : source.getLevel();
        for (Entity entity : targets) {
            performTeleport(source, entity, targetLevel, destination.posX, destination.posY, destination.posZ,
                    destination.rotationYaw, destination.rotationPitch);
        }
        if (targets.size() == 1) {
            source.sendSuccess("Teleported " + targets.iterator().next().getEntityName() + " to " + destination.getEntityName(), true);
        } else {
            source.sendSuccess("Teleported " + targets.size() + " entities to " + destination.getEntityName(), true);
        }
        return targets.size();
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
        for (Entity entity : targets) {
            float yaw = rot != null ? rot[0] : entity.rotationYaw;
            float pitch = rot != null ? rot[1] : entity.rotationPitch;
            performTeleport(source, entity, targetLevel, pos.xCoord, pos.yCoord, pos.zCoord, yaw, pitch);
        }
        String coordsText = String.format(java.util.Locale.ROOT, "%.2f, %.2f, %.2f", pos.xCoord, pos.yCoord, pos.zCoord);
        if (targets.size() == 1) {
            source.sendSuccess("Teleported " + targets.iterator().next().getEntityName() + " to " + coordsText, true);
        } else {
            source.sendSuccess("Teleported " + targets.size() + " entities to " + coordsText, true);
        }
        return targets.size();
    }

    private static void performTeleport(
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
            if (entity instanceof ServerPlayer player && source.getServer() != null && source.getServer().getConfigurationManager() != null) {
                source.getServer().getConfigurationManager().transferPlayerToDimension(player, targetDim);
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
    }
}
