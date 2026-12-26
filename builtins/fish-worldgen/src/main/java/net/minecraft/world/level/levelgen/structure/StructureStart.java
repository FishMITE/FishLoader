package net.minecraft.world.level.levelgen.structure;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.*;
import org.moddedmite.fishloader.builtin.worldgen.api.GenerationRegion;

public record StructureStart<S>(String id, int x, int z, int step, boolean adapt,
                                List<Piece<S>> pieces, List<Processor<S>> processors) {
    public StructureStart {
        pieces = List.copyOf(pieces);
        processors = List.copyOf(processors);
        for (var p : pieces) {
            var b = p.bounds();
            if ((b.minX() >> 4) < x-8 || (b.maxX() >> 4) > x+8 ||
                    (b.minZ() >> 4) < z-8 || (b.maxZ() >> 4) > z+8)
                throw new IllegalArgumentException("Structure exceeds reference radius " + id);
        }
    }
    public boolean intersects(int cx, int cz, int margin) {
        return pieces.stream().anyMatch(p -> p.bounds().intersectsChunk(cx,cz,margin));
    }
    public void place(GenerationRegion<S> region, int cx, int cz) {
        for (var piece : pieces) if (piece.bounds().intersectsChunk(cx,cz,0))
            piece.place(region,cx,cz,processors);
    }
}
