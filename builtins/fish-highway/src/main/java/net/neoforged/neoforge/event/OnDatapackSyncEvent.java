package net.neoforged.neoforge.event;

import java.util.stream.Stream;
import net.minecraft.ServerConfigurationManager;
import net.minecraft.ServerPlayer;
import net.neoforged.bus.api.Event;

/** A single joining player, or all players after a successful server reload. */
public final class OnDatapackSyncEvent extends Event {
    private final ServerConfigurationManager players;
    private final ServerPlayer player;

    public OnDatapackSyncEvent(ServerConfigurationManager players, ServerPlayer player) {
        this.players = players;
        this.player = player;
    }

    public ServerConfigurationManager getPlayerList() { return players; }
    public ServerPlayer getPlayer() { return player; }
    @SuppressWarnings("unchecked")
    public Stream<ServerPlayer> getRelevantPlayers() {
        return player == null ? players.playerEntityList.stream() : Stream.of(player);
    }
}
