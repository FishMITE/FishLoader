package net.minecraft.world.level.levelgen.structure;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Piece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Processor;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex.Box;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureStartData;

public record StructureStart<S>(String id, int x, int z, int step, TerrainAdjustment adjustment,
                                List<Piece<S>> pieces, List<Processor<S>> processors) {
    public StructureStart(String id, int x, int z, int step, boolean adapt,
                          List<Piece<S>> pieces, List<Processor<S>> processors) {
        this(id, x, z, step, adapt ? TerrainAdjustment.BEARD_THIN : TerrainAdjustment.NONE, pieces, processors);
    }

    public StructureStart {
        pieces = List.copyOf(pieces);
        processors = List.copyOf(processors);
        if (adjustment == null) adjustment = TerrainAdjustment.NONE;
        for (var p : pieces) {
            var b = p.bounds();
            if ((b.minX() >> 4) < x - 8 || (b.maxX() >> 4) > x + 8 ||
                    (b.minZ() >> 4) < z - 8 || (b.maxZ() >> 4) > z + 8)
                throw new IllegalArgumentException("Structure exceeds reference radius " + id);
        }
    }

    public boolean adapt() {
        return this.adjustment != TerrainAdjustment.NONE;
    }

    public BoundingBox bounds() {
        var first = pieces.getFirst().bounds();
        int x0 = first.minX(), y0 = first.minY(), z0 = first.minZ();
        int x1 = first.maxX(), y1 = first.maxY(), z1 = first.maxZ();
        for (var piece : pieces) {
            var b = piece.bounds();
            x0 = Math.min(x0, b.minX()); y0 = Math.min(y0, b.minY()); z0 = Math.min(z0, b.minZ());
            x1 = Math.max(x1, b.maxX()); y1 = Math.max(y1, b.maxY()); z1 = Math.max(z1, b.maxZ());
        }
        return new BoundingBox(x0, y0, z0, x1, y1, z1);
    }

    public boolean intersects(int cx, int cz, int margin) {
        return pieces.stream().anyMatch(p -> p.bounds().intersectsChunk(cx, cz, margin));
    }

    private static Box box(BoundingBox b) {
        return new Box(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    public StructureStartData data(String dimension) {
        return new StructureStartData(dimension, id, x, z, box(bounds()), pieces.stream()
                .map(p -> new StructureStartData.Piece(p.template() == null ? id : p.template(), box(p.bounds()), p.pool())).toList(), 0);
    }

    public void placeInChunk(GenerationRegion<S> region, int cx, int cz) {
        for (var piece : pieces) if (piece.bounds().intersectsChunk(cx, cz, 0))
            piece.placeInWorld(region, cx, cz, processors);
    }
}
