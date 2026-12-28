package org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler;

import java.util.*;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class ChunkScheduler {
    public enum Stage { EMPTY, STRUCTURE_STARTS, STRUCTURE_REFERENCES, NOISE_BIOMES, BIOMES, TERRAIN, FEATURES }
    public record Chunk(int x, int z) {}
    public interface Task { void run(Chunk chunk, Stage stage); }
    private final Map<Chunk,Stage> completed = new HashMap<>();
    private static final Stage[] STAGES = Stage.values();
    private final long[] counts = new long[STAGES.length];
    private final Task task;
    private boolean running;

    public ChunkScheduler(Task task) { this.task = Objects.requireNonNull(task); }
    public Stage status(Chunk chunk) { return completed.get(chunk); }
    public long count(Stage stage) { return counts[stage.ordinal()]; }

    boolean running() { return running; }

    public void request(Collection<Chunk> chunks, Stage target) {
        if (running) throw new IllegalStateException("Recursive generation");
        running = true;
        try {
            chunks.stream().distinct().sorted(Comparator.comparingInt(Chunk::x).thenComparingInt(Chunk::z))
                    .forEachOrdered(c -> advance(c,target));
        } finally {
            running = false;
        }
    }
    /** finishTarget merges isolated origins instead of running the shared FEATURES task. */
    void finishFeatures(Chunk target, Runnable merge) {
        if (running || completed.get(target) != Stage.TERRAIN) throw new IllegalStateException("Not ready for decoration");
        running = true;
        try {
            merge.run();
            completed.put(target,Stage.FEATURES);
            counts[Stage.FEATURES.ordinal()]++;
        } finally {
            running = false;
        }
    }

    private void advance(Chunk c, Stage target) {
        var done = completed.get(c);
        if (done != null && done.compareTo(target) >= 0) return;
        if (target != Stage.EMPTY) advance(c,STAGES[target.ordinal()-1]);
        var step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.valueOf(target.name()));
        for (var requirement : step.requirements().entrySet()) {
            // STRUCTURE_REFERENCES already covered the radius-8 start and empty windows.
            if (target.compareTo(Stage.STRUCTURE_REFERENCES) > 0 &&
                    requirement.getKey().compareTo(ChunkStatus.STRUCTURE_STARTS) <= 0) continue;
            neighbors(c,requirement.getValue(),Stage.valueOf(requirement.getKey().name()));
        }
        task.run(c,target);
        completed.put(c,target);
        counts[target.ordinal()]++;
    }
    private void neighbors(Chunk c, int radius, Stage stage) {
        for (int i = -radius; i <= radius; i++) for (int j = -radius; j <= radius; j++)
            advance(new Chunk(c.x+i,c.z+j),stage);
    }
}
