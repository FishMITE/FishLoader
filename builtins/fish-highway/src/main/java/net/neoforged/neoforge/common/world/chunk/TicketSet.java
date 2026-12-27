package net.neoforged.neoforge.common.world.chunk;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

public record TicketSet(Set<Long> normal, Set<Long> naturalSpawning) {
    public TicketSet {
        normal = Set.copyOf(normal);
        naturalSpawning = Set.copyOf(naturalSpawning);
    }
    public Set<Long> getChunks(boolean spawning) { return spawning ? naturalSpawning : normal; }
    public boolean isEmpty() { return normal.isEmpty() && naturalSpawning.isEmpty(); }
}
