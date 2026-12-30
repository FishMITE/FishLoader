package net.minecraft.world.level.levelgen.feature;

import java.util.HashSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.blockpredicates.TerrainPredicate;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record OreFeature<S>(TerrainPredicate<S> target, S ore, int size, float discardOnAirExposure,
                            TerrainPredicate<S> air) implements Feature<S> {
    public OreFeature {
        if (size < 1 || size > 64 || !(discardOnAirExposure >= 0 && discardOnAirExposure <= 1))
            throw new IllegalArgumentException("Invalid ore settings");
    }

    private record Sphere(double x, double y, double z, double radius) {}

    @Override public boolean place(GenerationRegion<S> region, RandomSource r, Pos origin) {
        double angle = r.nextFloat()*(float)Math.PI;
        double dx = Math.sin(angle)*size/8, dz = Math.cos(angle)*size/8;
        int y0 = origin.y()+r.nextInt(3)-2, y1 = origin.y()+r.nextInt(3)-2;
        Sphere[] path = new Sphere[size];
        for (int i = 0; i < size; i++) {
            float t = (float)i/size;
            double radius = ((Math.sin(Math.PI*t)+1)*r.nextDouble()*size/16+1)/2;
            path[i] = new Sphere(origin.x()+dx*(1-2*t),y0+(y1-y0)*t,origin.z()+dz*(1-2*t),radius);
        }
        var seen = new HashSet<Pos>();
        boolean placed = false;
        for (Sphere s : path) {
            for (int x = (int)Math.floor(s.x-s.radius); x <= s.x+s.radius; x++)
                for (int y = (int)Math.floor(s.y-s.radius); y <= s.y+s.radius; y++)
                    for (int z = (int)Math.floor(s.z-s.radius); z <= s.z+s.radius; z++) {
                        double a = x+0.5-s.x, b = y+0.5-s.y, c = z+0.5-s.z;
                        if (a*a+b*b+c*c >= s.radius*s.radius) continue;
                        Pos p = new Pos(x,y,z);
                        if (!p.writable(region) || !seen.add(p) || !target.test(region,p)) continue;
                        if (discardOnAirExposure > 0 && (discardOnAirExposure == 1 || r.nextFloat() < discardOnAirExposure)
                                && exposed(region,p)) continue;
                        region.set(x,y,z,ore);
                        placed = true;
                    }
        }
        return placed;
    }

    private boolean exposed(GenerationRegion<S> region, Pos p) {
        for (int d : new int[]{-1,1})
            if (air.test(region,p.offset(d,0,0)) || air.test(region,p.offset(0,d,0))
                    || air.test(region,p.offset(0,0,d))) return true;
        return false;
    }
}
