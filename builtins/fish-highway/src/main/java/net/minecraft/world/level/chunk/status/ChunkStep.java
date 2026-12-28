package net.minecraft.world.level.chunk.status;

import java.util.Map;
import net.minecraft.world.level.chunk.status.ChunkPyramid.Task;

public record ChunkStep(ChunkStatus status, Task task, int blockStateWriteRadius, Map<ChunkStatus,Integer> requirements) {
    public ChunkStep {
        requirements = Map.copyOf(requirements);
    }
    ChunkStep(ChunkStatus status, Task task) { this(status,task,-1,Map.of()); }
    ChunkStep(ChunkStatus status, Task task, ChunkStatus from, int radius) {
        this(status,task,-1,Map.of(from,radius));
    }
}
