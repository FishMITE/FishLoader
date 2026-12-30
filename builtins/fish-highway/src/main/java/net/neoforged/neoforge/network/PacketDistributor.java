package net.neoforged.neoforge.network;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentNetwork;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;

public final class PacketDistributor {
    private PacketDistributor() {}

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload, CustomPacketPayload... more) {
        var handler = player.playerNetServerHandler;
        if (handler == null) throw new IllegalStateException("No active connection");
        var session = PayloadSession.of(handler.getNetManager());
        session.send(PacketFlow.CLIENTBOUND, payload);
        for (var next : more) session.send(PacketFlow.CLIENTBOUND, next);
    }

    private static void broadcast(List<?> players, Predicate<ServerPlayer> filter,
                                  CustomPacketPayload first, CustomPacketPayload[] more) {
        PayloadSession.Prepared preparedFirst = null;
        PayloadSession.Prepared[] preparedMore = more.length == 0 ? null : new PayloadSession.Prepared[more.length];
        var firstId = first.type().id();
        for (Object candidate : players.toArray()) {
            if (!(candidate instanceof ServerPlayer player) || player.playerNetServerHandler == null
                    || player.playerNetServerHandler.connectionClosed || !filter.test(player)) continue;
            var session = PayloadSession.of(player.playerNetServerHandler.getNetManager());
            if (session.hasChannel(firstId)) {
                if (preparedFirst == null) preparedFirst = PayloadSession.prepare(PacketFlow.CLIENTBOUND, first);
                try {
                    session.sendPrepared(preparedFirst);
                } catch (RuntimeException ex) {
                    System.getLogger("FishPayload").log(System.Logger.Level.WARNING,
                            "Failed to send " + firstId + " to player", ex);
                }
            }
            for (int i = 0; i < more.length; i++) {
                var next = more[i];
                var nextId = next.type().id();
                if (!session.hasChannel(nextId)) continue;
                if (preparedMore[i] == null) preparedMore[i] = PayloadSession.prepare(PacketFlow.CLIENTBOUND, next);
                try {
                    session.sendPrepared(preparedMore[i]);
                } catch (RuntimeException ex) {
                    System.getLogger("FishPayload").log(System.Logger.Level.WARNING,
                            "Failed to send " + nextId + " to player", ex);
                }
            }
        }
    }

    public static void sendToAllPlayers(CustomPacketPayload payload, CustomPacketPayload... more) {
        broadcast(MinecraftServer.getServer().getConfigurationManager().playerEntityList, p -> true, payload, more);
    }

    public static void sendToPlayersInDimension(WorldServer level, CustomPacketPayload payload, CustomPacketPayload... more) {
        broadcast(level.playerEntities, p -> p.worldObj == level, payload, more);
    }

    public static void sendToPlayersNear(WorldServer level, ServerPlayer excluded, double x, double y, double z,
                                         double radius, CustomPacketPayload payload, CustomPacketPayload... more) {
        if (!Double.isFinite(radius) || radius < 0) throw new IllegalArgumentException("Invalid radius");
        broadcast(level.playerEntities, p -> p != excluded && p.worldObj == level
                && p.getDistanceSq(x, y, z) < radius * radius, payload, more);
    }

    public static void sendToPlayersTrackingChunk(WorldServer level, ChunkCoordIntPair pos,
                                                  CustomPacketPayload payload, CustomPacketPayload... more) {
        broadcast(level.playerEntities, p -> p.worldObj == level && level.getPlayerManager()
                .isPlayerWatchingChunk(p, pos.chunkXPos, pos.chunkZPos), payload, more);
    }

    public static void sendToPlayersTrackingEntity(Entity entity, CustomPacketPayload payload, CustomPacketPayload... more) {
        tracking(entity, false, payload, more);
    }

    public static void sendToPlayersTrackingEntityAndSelf(Entity entity, CustomPacketPayload payload, CustomPacketPayload... more) {
        tracking(entity, true, payload, more);
    }

    private static void tracking(Entity entity, boolean self, CustomPacketPayload payload, CustomPacketPayload[] more) {
        if (!(entity.worldObj instanceof WorldServer world)) throw new IllegalArgumentException("Expected server entity");
        var tracker = (AttachmentNetwork.Tracking) world.getEntityTracker();
        broadcast(world.playerEntities, p -> p.worldObj == world && (p == entity ? self : tracker.highway$tracks(entity, p)),
                payload, more);
    }
}
