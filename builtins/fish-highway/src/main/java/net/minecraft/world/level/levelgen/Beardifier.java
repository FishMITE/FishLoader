package net.minecraft.world.level.levelgen;

import java.util.List;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.Piece;

/** Thin beard adjustment for rigid foundations. */
public final class Beardifier implements DensitySampler {
    private final List<? extends Piece<?>> pieces;
    public Beardifier(List<? extends StructureStart<?>> starts) {
        pieces = starts.stream().filter(StructureStart::adapt).flatMap(s -> s.pieces().stream()).toList();
    }
    public DensitySampler addTo(DensitySampler base) {
        if (pieces.isEmpty()) return base;
        return new DensitySampler() {
            @Override public float sampleValue(int x, int y, int z) {
                return base.sampleValue(x,y,z)+Beardifier.this.sampleValue(x,y,z);
            }
            @Override public float[] sampleColumn(int x, int z, org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange range) {
                float[] column = base.sampleColumn(x,z,range);
                for (int i = 0; i < column.length; i++) column[i] += Beardifier.this.sampleValue(x,range.minY()+i,z);
                return column;
            }
        };
    }
    @Override public float sampleValue(int x, int y, int z) {
        double value = 0;
        for (var piece : pieces) {
            var b = piece.bounds();
            int dx = Math.max(0,Math.max(b.minX()-x,x-b.maxX()));
            int dz = Math.max(0,Math.max(b.minZ()-z,z-b.maxZ()));
            value += 0.8*kernel(dx,y-b.minY(),dz);
            for (var joint : piece.connectors()) {
                var p = joint.pos();
                value += 0.4*kernel(x-p.x(),y-p.y(),z-p.z());
            }
        }
        return (float)value;
    }
    private static double kernel(int x, int y, int z) {
        if (x < -12 || x >= 12 || y < -12 || y >= 12 || z < -12 || z >= 12) return 0;
        double dy = y+0.5, d = x*x+dy*dy+z*z;
        return -dy/Math.sqrt(2*d)*Math.exp(-d/16);
    }
}
