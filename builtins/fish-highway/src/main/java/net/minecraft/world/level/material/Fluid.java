package net.minecraft.world.level.material;

import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.BuiltInRegistries;

public class Fluid {
    public static final class Properties {
        int delay = 5, drop = 1, distance = 4, light;
        boolean sources, evaporates, extinguishes, drowns;
        double drag = .8, push = .014, buoyancy, fallMultiplier = 1;
        public static Properties of() { return new Properties(); }
        public Properties tickDelay(int v) { delay = v; return this; }
        public Properties dropOff(int v) { drop = v; return this; }
        public Properties slopeFindDistance(int v) { distance = v; return this; }
        public Properties lightLevel(int v) { light = v; return this; }
        public Properties renewable() { sources = true; return this; }
        public Properties evaporatesInHell() { evaporates = true; return this; }
        public Properties extinguishes() { extinguishes = true; return this; }
        public Properties drowns() { drowns = true; return this; }
        public Properties buoyancy(double value) { buoyancy = value; return this; }
        public Properties fallDistanceMultiplier(double value) { fallMultiplier = value; return this; }
        public Properties movement(double drag, double push) { this.drag = drag; this.push = push; return this; }
    }

    public record Settings(int delay, int drop, int distance, int light, boolean sources,
                           boolean evaporates, boolean extinguishes, boolean drowns, double drag, double push, double buoyancy, double fallMultiplier) {}
    public final Settings settings;
    private final FluidState[] states = new FluidState[16];

    public Fluid() { this(Properties.of()); }
    protected Fluid(Properties p) {
        if (p.delay < 1 || p.drop < 1 || p.drop > 7 || p.distance < 0 || p.distance > 8
                || p.light < 0 || p.light > 15 || !(p.drag >= 0 && p.drag <= 1) || !Double.isFinite(p.push)
                || !Double.isFinite(p.buoyancy) || !(p.fallMultiplier >= 0 && p.fallMultiplier <= 1))
            throw new IllegalArgumentException("Invalid fluid properties");
        settings = new Settings(p.delay,p.drop,p.distance,p.light,p.sources,p.evaporates,
                p.extinguishes,p.drowns,p.drag,p.push,p.buoyancy,p.fallMultiplier);
        for (int i=0;i<16;i++) states[i] = new FluidState(this,i);
    }
    /** Temperature in kelvin. Unspecified fluids use ambient temperature. */
    public int getTemperature() {
        var data = BuiltInRegistries.FLUID.wrapAsHolder(this).getData(
                net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps.FLUID_TEMPERATURES);
        return data == null ? 300 : data.kelvin();
    }

    public boolean isEmpty() { return this == Fluids.EMPTY; }
    public boolean is(TagKey<Fluid> tag) { return BuiltInRegistries.FLUID.wrapAsHolder(this).is(tag); }
    public boolean isSame(Fluid other) {
        return this == other || other != null && source() == other.source();
    }

    private Fluid source() {
        if (this == Fluids.FLOWING_WATER) return Fluids.WATER;
        if (this == Fluids.FLOWING_LAVA) return Fluids.LAVA;
        if (this == Fluids.FLOWING_MILK) return Fluids.MILK;
        return this;
    }

    public FluidState defaultFluidState() { return states[source() == this ? 0 : 1]; }

    public FluidState state(int metadata) {
        if (metadata == 0) return source().states[0];
        if (this == Fluids.WATER) return Fluids.FLOWING_WATER.states[metadata];
        if (this == Fluids.LAVA) return Fluids.FLOWING_LAVA.states[metadata];
        if (this == Fluids.MILK) return Fluids.FLOWING_MILK.states[metadata];
        return states[metadata];
    }
}
