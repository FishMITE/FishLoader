package org.moddedmite.fishloader.builtin.highway.api.worldgen;

import java.util.List;
import java.util.Objects;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Box;

/** Stable registry keys and absolute inclusive boxes. Piece order is significant. */
public record StructureStartData(String dimension, String key, int chunkX, int chunkZ, Box bounds,
                             List<Piece> pieces, int references) {
    public record Piece(String key, Box bounds, String pool) {
        public Piece {
            Objects.requireNonNull(key);
            Objects.requireNonNull(bounds);
            // Non-jigsaw pieces have no pool.
        }
    }

    public StructureStartData {
        Objects.requireNonNull(dimension);
        Objects.requireNonNull(key);
        Objects.requireNonNull(bounds);
        pieces = List.copyOf(pieces);
        if (references < 0) throw new IllegalArgumentException("Negative reference count");
        for (var piece : pieces) {
            var b = piece.bounds();
            if (!bounds.contains(b.x0(), b.y0(), b.z0()) || !bounds.contains(b.x1(), b.y1(), b.z1()))
                throw new IllegalArgumentException("Piece outside " + key);
        }
    }
}
