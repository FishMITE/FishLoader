package net.minecraft.world.level.levelgen.structure.placement;

import java.util.HashSet;
import net.minecraft.world.level.levelgen.WorldgenRandom;

@FunctionalInterface
public interface StructurePlacement {
    boolean isStructureChunk(long seed, int x, int z);

    static StructurePlacement dimensionOrigin() { return (seed,x,z) -> x == 0 && z == 0; }

    static StructurePlacement randomSpread(int spacing, int separation, int salt, boolean triangular) {
        if (spacing <= separation || separation < 0 || spacing > 4096) throw new IllegalArgumentException("Spacing");
        int bound = spacing - separation;
        return (seed,x,z) -> {
            var random = new WorldgenRandom(WorldgenRandom.Algorithm.LEGACY.newInstance(0));
            random.setLargeFeatureWithSalt(seed,Math.floorDiv(x,spacing),Math.floorDiv(z,spacing),salt);
            int dx = triangular ? (random.nextInt(bound)+random.nextInt(bound))/2 : random.nextInt(bound);
            int dz = triangular ? (random.nextInt(bound)+random.nextInt(bound))/2 : random.nextInt(bound);
            return Math.floorMod(x,spacing) == dx && Math.floorMod(z,spacing) == dz;
        };
    }

    record Chunk(int x, int z) {}
    static StructurePlacement concentricRings(long seed, int distance, int spread, int count) {
        if (distance <= 0 || spread <= 0 || count <= 0) throw new IllegalArgumentException("Ring settings");
        var positions = new HashSet<Chunk>();
        var random = WorldgenRandom.Algorithm.LEGACY.newInstance(seed);
        double angle = random.nextDouble()*Math.TAU;
        int ring = 0, used = 0;
        for (int i = 0; i < count; i++) {
            double radius = distance*(4.0+6.0*ring+2.5*(random.nextDouble()-0.5));
            positions.add(new Chunk((int)Math.round(Math.cos(angle)*radius),(int)Math.round(Math.sin(angle)*radius)));
            random.fork();
            angle += Math.TAU/spread;
            if (++used == spread) {
                used = 0;
                spread += 2*spread/(++ring+1);
                spread = Math.min(spread,count-i);
                angle += random.nextDouble()*Math.TAU;
            }
        }
        return (world,x,z) -> {
            if (world != seed) throw new IllegalArgumentException("Ring seed mismatch");
            return positions.contains(new Chunk(x,z));
        };
    }

    default StructurePlacement excluding(StructurePlacement other, int radius) {
        if (radius < 0 || radius > 16) throw new IllegalArgumentException("Exclusion radius");
        return (seed,x,z) -> {
            if (!isStructureChunk(seed,x,z)) return false;
            for (int i = -radius; i <= radius; i++) for (int j = -radius; j <= radius; j++)
                if (other.isStructureChunk(seed,x+i,z+j)) return false;
            return true;
        };
    }
}
