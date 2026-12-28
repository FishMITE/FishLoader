package net.minecraft.world.level.chunk.status;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import static net.minecraft.world.level.chunk.status.ChunkPyramid.*;
import static net.minecraft.world.level.chunk.status.ChunkStatus.*;

/** Synchronous handoff after generation or a validated read. The host owns lighting and publication. */
public interface ChunkStatusTasks<C> {
    void loadStructureStarts(C chunk);
    void dropNoiseBiomes(C chunk);
    void initializeLight(C chunk);
    void light(C chunk);
    void generateSpawn(C chunk);
    void full(C chunk);

    /** The supplier has completed FEATURES, including any custom decoration. A read error must propagate. */
    default C run(Optional<C> loaded, Supplier<C> generate) {
        C chunk = Objects.requireNonNull(loaded.orElseGet(generate));
        var pyramid = loaded.isPresent() ? LOADING_PYRAMID : GENERATION_PYRAMID;
        pyramid.advance(loaded.isPresent() ? null : FEATURES,FULL,step -> {
            switch (step.task()) {
                case passThrough -> {}
                case loadStructureStarts -> loadStructureStarts(chunk);
                case dropNoiseBiomes -> dropNoiseBiomes(chunk);
                case initializeLight -> initializeLight(chunk);
                case light -> light(chunk);
                case generateSpawn -> generateSpawn(chunk);
                case full -> full(chunk);
                default -> throw new IllegalStateException("Unexpected generation task "+step);
            }
        });
        return chunk;
    }
}
