package net.minecraft.world.level.chunk.status;

import java.util.*;
import java.util.function.Consumer;
import static net.minecraft.world.level.chunk.status.ChunkStatus.*;

/** Direct requirements. The previous status of the center is always implicit. */
public final class ChunkPyramid {
    public enum Task {
        passThrough, generateStructureStarts, generateStructureReferences, generateNoiseBiomes, upscaleBiomes,
        buildTerrain, generateFeatures, initializeLight, light, generateSpawn, full, loadStructureStarts, dropNoiseBiomes
    }

    public static final ChunkPyramid GENERATION_PYRAMID = new ChunkPyramid(List.of(
            new ChunkStep(EMPTY,Task.passThrough),
            new ChunkStep(STRUCTURE_STARTS,Task.generateStructureStarts),
            new ChunkStep(STRUCTURE_REFERENCES,Task.generateStructureReferences,STRUCTURE_STARTS,8),
            new ChunkStep(NOISE_BIOMES,Task.generateNoiseBiomes,EMPTY,8),
            new ChunkStep(BIOMES,Task.upscaleBiomes,NOISE_BIOMES,1),
            new ChunkStep(TERRAIN,Task.buildTerrain,0,Map.of(STRUCTURE_STARTS,8)),
            new ChunkStep(FEATURES,Task.generateFeatures,1,Map.of(STRUCTURE_STARTS,8,TERRAIN,1)),
            new ChunkStep(INITIALIZE_LIGHT,Task.initializeLight),
            new ChunkStep(LIGHT,Task.light,INITIALIZE_LIGHT,1),
            new ChunkStep(SPAWN,Task.generateSpawn,FEATURES,1),
            new ChunkStep(FULL,Task.full)));

    public static final ChunkPyramid LOADING_PYRAMID = new ChunkPyramid(GENERATION_PYRAMID.steps.stream()
            .map(step -> switch (step.status()) {
                case STRUCTURE_STARTS -> new ChunkStep(STRUCTURE_STARTS,Task.loadStructureStarts);
                case FEATURES -> new ChunkStep(FEATURES,Task.dropNoiseBiomes);
                case INITIALIZE_LIGHT, LIGHT, FULL -> step;
                default -> new ChunkStep(step.status(),Task.passThrough);
            }).toList());

    private final List<ChunkStep> steps;
    private ChunkPyramid(List<ChunkStep> steps) { this.steps = steps; }

    public ChunkStep getStepTo(ChunkStatus status) { return steps.get(status.ordinal()); }

    /** Run only the remaining center tasks. The caller supplies neighbor readiness and host operations. */
    public void advance(ChunkStatus completed, ChunkStatus target, Consumer<ChunkStep> run) {
        int start = completed == null ? 0 : completed.ordinal()+1;
        for (int i=start;i<=target.ordinal();i++) run.accept(steps.get(i));
    }
}
