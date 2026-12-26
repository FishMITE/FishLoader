package net.minecraft.world.level.levelgen.structure;

import net.minecraft.world.level.levelgen.feature.Feature.Pos;

public record BoundingBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public BoundingBox {
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("Inverted bounds");
    }
    public boolean intersects(BoundingBox b) {
        return minX <= b.maxX && maxX >= b.minX && minY <= b.maxY && maxY >= b.minY
                && minZ <= b.maxZ && maxZ >= b.minZ;
    }
    public boolean intersectsChunk(int x, int z, int margin) {
        return minX <= x*16+15+margin && maxX >= x*16-margin && minZ <= z*16+15+margin && maxZ >= z*16-margin;
    }
    public BoundingBox include(Pos p) {
        return new BoundingBox(Math.min(minX,p.x()),Math.min(minY,p.y()),Math.min(minZ,p.z()),
                Math.max(maxX,p.x()),Math.max(maxY,p.y()),Math.max(maxZ,p.z()));
    }
}
