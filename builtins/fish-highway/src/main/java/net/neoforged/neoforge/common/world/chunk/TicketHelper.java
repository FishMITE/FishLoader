package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public final class TicketHelper {
    private final Set<ForcedChunkManager.Key> pending;
    TicketHelper(Set<ForcedChunkManager.Key> pending) { this.pending = pending; }
    public Map<BlockPos, TicketSet> getBlockTickets() { return snapshot(BlockPos.class); }
    public Map<UUID, TicketSet> getEntityTickets() { return snapshot(UUID.class); }
    private <T> Map<T, TicketSet> snapshot(Class<T> type) {
        Map<T, Set<Long>> regular = new HashMap<>(), spawning = new HashMap<>();
        Map<T, TicketSet> result = new HashMap<>();
        for (var k : pending) if (type.isInstance(k.owner())) {
            T owner = type.cast(k.owner());
            (k.spawn() ? spawning : regular).computeIfAbsent(owner, ignored -> new HashSet<>()).add(k.pos());
        }
        var owners = new HashSet<>(regular.keySet());
        owners.addAll(spawning.keySet());
        for (T owner : owners) result.put(owner, new TicketSet(regular.getOrDefault(owner, Set.of()), spawning.getOrDefault(owner, Set.of())));
        return Map.copyOf(result);
    }
    public void removeAllTickets(BlockPos owner) { pending.removeIf(k -> k.owner().equals(owner)); }
    public void removeAllTickets(UUID owner) { pending.removeIf(k -> k.owner().equals(owner)); }
    public void removeTicket(BlockPos owner, long pos, boolean spawn) { remove(owner, pos, spawn); }
    public void removeTicket(UUID owner, long pos, boolean spawn) { remove(owner, pos, spawn); }
    private void remove(Object owner, long pos, boolean spawn) {
        pending.removeIf(k -> k.owner().equals(owner) && k.pos() == pos && k.spawn() == spawn);
    }
}
