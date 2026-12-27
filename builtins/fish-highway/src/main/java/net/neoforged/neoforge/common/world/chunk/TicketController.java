package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public record TicketController(Identifier id, LoadingValidationCallback callback) {
    public TicketController { Objects.requireNonNull(id); }
    public TicketController(Identifier id) { this(id, null); }
    public boolean forceChunk(WorldServer level, BlockPos owner, int x, int z, boolean add, boolean forceNaturalSpawning) {
        return ForcedChunkManager.change(level, this, owner, x, z, add, forceNaturalSpawning);
    }
    public boolean forceChunk(WorldServer level, UUID owner, int x, int z, boolean add, boolean forceNaturalSpawning) {
        return ForcedChunkManager.change(level, this, owner, x, z, add, forceNaturalSpawning);
    }
    public boolean forceChunk(WorldServer level, Entity owner, int x, int z, boolean add, boolean forceNaturalSpawning) {
        if (owner.worldObj != level) throw new IllegalArgumentException("Wrong owner world");
        return forceChunk(level, owner.getUniqueID(), x, z, add, forceNaturalSpawning);
    }
    /** Zero keeps the lease until close or level unload. */
    public ForcedChunkManager.Lease acquire(WorldServer level, int x, int z, long ticks, boolean spawn) {
        return ForcedChunkManager.acquire(level, this, x, z, ticks, spawn);
    }
}
