package net.minecraft.world.level.levelgen.feature;

import java.util.HashSet;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.GenerationRegion;

public record OreFeature<S>(List<Target<S>> targets, int size, float discardOnAirExposure) implements Feature<S> {
    public interface Match<S> {
        boolean test(GenerationRegion<S> region, RandomSource random, S state);
    }
    public record Target<S>(Match<S> match, S state) {}

    public OreFeature {
        targets = List.copyOf(targets);
        if (size < 0 || size > 64 || !(discardOnAirExposure >= 0 && discardOnAirExposure <= 1))
            throw new IllegalArgumentException("Invalid ore settings");
    }

    boolean replace(GenerationRegion<S> region, RandomSource random, Pos p) {
        S existing = region.get(p.x(), p.y(), p.z());
        for (var target : targets) {
            if (!target.match.test(region, random, existing)) continue;
            if (discardOnAirExposure > 0 && (discardOnAirExposure == 1 || random.nextFloat() < discardOnAirExposure)
                    && exposed(region, p)) continue;
            region.set(p.x(), p.y(), p.z(), target.state);
            return true;
        }
        return false;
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
                        if (p.writable(region) && seen.add(p)) placed |= replace(region, r, p);
                    }
        }
        return placed;
    }

    private boolean exposed(GenerationRegion<S> region, Pos p) {
        var context = PlacementContext.of(region);
        for (int d : new int[]{-1,1}) {
            if (air(region, context, p.offset(d,0,0)) || air(region, context, p.offset(0,d,0))
                    || air(region, context, p.offset(0,0,d))) return true;
        }
        return false;
    }

    private boolean air(GenerationRegion<S> region, PlacementContext<S> context, Pos p) {
        return p.writable(region) && context.isAir(region.get(p.x(), p.y(), p.z()));
    }
}
