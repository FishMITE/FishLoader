package org.moddedmite.fishloader.builtin.worldgen.game;

import java.util.*;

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
    private void advance(Chunk c, Stage target) {
        var done = completed.get(c);
        if (done != null && done.compareTo(target) >= 0) return;
        if (target != Stage.EMPTY) advance(c,STAGES[target.ordinal()-1]);
        switch (target) {
            case STRUCTURE_REFERENCES -> neighbors(c,8,Stage.STRUCTURE_STARTS);
            // STRUCTURE_REFERENCES already advanced the full radius to STRUCTURE_STARTS.
            case BIOMES -> neighbors(c,1,Stage.NOISE_BIOMES);
            // The reference stage already required all starts within eight chunks.
            case FEATURES -> neighbors(c,1,Stage.TERRAIN);
            default -> {}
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
