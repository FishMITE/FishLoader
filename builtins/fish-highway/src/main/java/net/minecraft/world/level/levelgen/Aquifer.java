package net.minecraft.world.level.levelgen;

import java.util.LinkedHashMap;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;

@FunctionalInterface
public interface Aquifer {
    enum State { AIR, SOLID, WATER, LAVA }
    record Sample(State state, boolean update) {
        private static final Sample[] VALUES = new Sample[State.values().length * 2];
        static {
            for (State s : State.values()) {
                VALUES[s.ordinal()*2] = new Sample(s,false);
                VALUES[s.ordinal()*2+1] = new Sample(s,true);
            }
        }
        static Sample of(State state, boolean update) {
            return VALUES[state.ordinal()*2 + (update ? 1 : 0)];
        }
    }
    Sample SOLID = Sample.of(State.SOLID, false);
    Sample computeSubstance(int x, int y, int z, float density);

    record FluidStatus(int fluidLevel, State fluidType) {
        public State at(int y) { return y < fluidLevel ? fluidType : State.AIR; }
    }

    interface FluidPicker {
        FluidStatus computeFluid(int x, int y, int z);

        static FluidPicker global(int sea, int lava) {
            var water = new FluidStatus(sea, State.WATER);
            var hot = new FluidStatus(lava, State.LAVA);
            return (x,y,z) -> y < Math.min(sea, lava) ? hot : water;
        }
    }

    static Aquifer createDisabled(FluidPicker picker) {
        return (x,y,z,d) -> d > 0 ? SOLID : Sample.of(picker.computeFluid(x,y,z).at(y), false);
    }

    record Config(DensitySampler surface, DensitySampler barrier, DensitySampler floodedness,
                  DensitySampler spread, DensitySampler lava, DensitySampler exclusion) {}

    /** One scratch cache per chunk or column query. Coordinates are global across chunk borders. */
    final class NoiseBasedAquifer implements Aquifer {
        private static final int[][] OFFSETS = {{0,0},{-2,-1},{-1,-1},{0,-1},{1,-1},
                {-3,0},{-2,0},{-1,0},{1,0},{-2,1},{-1,1},{0,1},{1,1}};
        private record Grid(int x, int y, int z) {}
        private record Cell(int x, int y, int z, FluidStatus fluid) {}
        private final LinkedHashMap<Grid, Cell> cells = new LinkedHashMap<>(256,0.75f,true);
        private final int capacity;
        private final Config config;
        private final FluidPicker picker;
        private final PositionalRandomFactory random;

        public NoiseBasedAquifer(Config config, FluidPicker picker, PositionalRandomFactory random) {
            this(config,picker,random,4096);
        }

        public int cachedCells() { return cells.size(); }
        public void clearCache() { cells.clear(); }

        public NoiseBasedAquifer(Config config, FluidPicker picker, PositionalRandomFactory random, int capacity) {
            if (capacity < 1) throw new IllegalArgumentException("Invalid cell capacity");
            this.capacity = capacity;
            this.config = config;
            this.picker = picker;
            this.random = random;
        }

        private Cell create(Grid g) {
            var r = random.at(g.x, g.y, g.z);
            int x = g.x * 16 + r.nextInt(10);
            int y = g.y * 12 + r.nextInt(9);
            int z = g.z * 16 + r.nextInt(10);
            return new Cell(x,y,z,fluid(x,y,z));
        }

        private FluidStatus fluid(int x, int y, int z) {
            var global = picker.computeFluid(x,y,z);
            int low = Integer.MAX_VALUE;
            boolean wet = false;
            for (int[] offset : OFFSETS) {
                int sx = x + offset[0]*16, sz = z + offset[1]*16;
                int surface = (int)Math.floor(config.surface.sampleValue(sx & ~3, 0, sz & ~3));
                low = Math.min(low, surface);
                boolean center = sx == x && sz == z;
                int level = surface + 8;
                if (center && y - 12 > level) return global;
                if (center || y + 12 > level) {
                    var above = picker.computeFluid(sx,level,sz);
                    if (above.at(level) != State.AIR) {
                        if (y + 12 > level) return above;
                        wet = true;
                    }
                }
            }
            double factor = wet ? Math.max(0, Math.min(1, 1 - (low + 8 - y)/64.0)) : 0;
            double flood = Math.min(1, Math.max(-1, config.floodedness.sampleValue(x,y,z)));
            int level;
            int gy = Math.floorDiv(y,40);
            if (config.exclusion.sampleValue(x,y,z) > 0 || flood <= 0.4 - 1.2*factor)
                return new FluidStatus(-32512, global.fluidType);
            if (flood > 0.8 - 1.1*factor) level = global.fluidLevel;
            else {
                float shift = config.spread.sampleValue(x >> 4, gy, z >> 4)*10;
                level = Math.min(low, gy*40 + 20 + 3*(int)Math.floor(shift/3.0));
            }
            boolean hot = level <= -10 && Math.abs(config.lava.sampleValue(x >> 6,gy,z >> 6)) > 0.3;
            return new FluidStatus(level, hot ? State.LAVA : global.fluidType);
        }

        private double pressure(int x, int y, int z, FluidStatus a, FluidStatus b) {
            if (a.at(y) != b.at(y) && a.at(y) != State.AIR && b.at(y) != State.AIR) return 2;
            if (a.fluidLevel == b.fluidLevel) return 0;
            double dy = y + 0.5 - (a.fluidLevel + b.fluidLevel)*0.5;
            double edge = Math.abs(a.fluidLevel - b.fluidLevel)*0.5 - Math.abs(dy);
            double gradient = dy > 0 ? edge/(edge > 0 ? 1.5 : 2.5) : (edge+3)/(edge > -3 ? 3 : 10);
            return 2*(gradient + (Math.abs(gradient) <= 2 ? config.barrier.sampleValue(x,y,z) : 0));
        }

        @Override public Sample computeSubstance(int x, int y, int z, float density) {
            if (density > 0) return SOLID;
            if (picker.computeFluid(x,y,z).at(y) == State.LAVA) return Sample.of(State.LAVA,false);
            int gx = (x-5) >> 4, gy = Math.floorDiv(y+1,12), gz = (z-5) >> 4;
            int[] d = {Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE};
            FluidStatus[] nearest = new FluidStatus[4];
            for (int i = gx; i <= gx+1; i++) for (int j = gy-1; j <= gy+1; j++) for (int k = gz; k <= gz+1; k++) {
                Cell c = cells.computeIfAbsent(new Grid(i,j,k), this::create);
                if (cells.size() > capacity) cells.pollFirstEntry();
                int dx = c.x-x, dy = c.y-y, dz = c.z-z;
                int distance = dx*dx + dy*dy + dz*dz;
                for (int n = 3; n >= 0 && distance <= d[n]; n--) {
                    if (n < 3) {
                        d[n+1] = d[n];
                        nearest[n+1] = nearest[n];
                    }
                    d[n] = distance;
                    nearest[n] = c.fluid;
                }
            }
            var a = nearest[0];
            var b = nearest[1];
            var c = nearest[2];
            State state = a.at(y);
            double ab = 1 - (d[1]-d[0])/25.0;
            if (ab <= 0) return Sample.of(state, d[1]-d[0] <= 44 && !a.equals(b));
            if (state == State.WATER && picker.computeFluid(x,y-1,z).at(y-1) == State.LAVA)
                return Sample.of(state,true);
            double ac = 1 - (d[2]-d[0])/25.0, bc = 1 - (d[2]-d[1])/25.0;
            if (density + ab*pressure(x,y,z,a,b) > 0
                    || ac > 0 && density + ab*ac*pressure(x,y,z,a,c) > 0
                    || bc > 0 && density + ab*bc*pressure(x,y,z,b,c) > 0) return SOLID;
            return Sample.of(state, !a.equals(b) || d[2]-d[1] <= 44 && !b.equals(c)
                    || d[3]-d[0] <= 44 && !a.equals(nearest[3]));
        }
    }
}
