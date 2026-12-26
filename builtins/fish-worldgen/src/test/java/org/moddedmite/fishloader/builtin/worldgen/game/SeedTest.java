package org.moddedmite.fishloader.builtin.worldgen.game;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.synth.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class SeedTest {
    private static final Identifier CLOUD = Identifier.parse("test:cloud");
    private static final Identifier NETHER = Identifier.parse("nether/temperature");
    private static final NormalNoise PARAMETERS = new NormalNoise(-5, 4, 1, NormalNoise.Normalization.ENABLED,
            List.of(1d, 0d, 1d, 0.25));

    @Test void serverSequences() {
        try (var in = new Scanner(getClass().getResourceAsStream("/seed-26.4.1.txt"))) {
            for (int row = 0; row < 4; row++) {
                var algorithm = WorldgenRandom.Algorithm.valueOf(in.next());
                long seed = in.nextLong();
                var r = algorithm.newInstance(seed);
                assertEquals(in.nextLong(), r.nextLong());
                assertEquals(in.nextInt(), r.nextInt());
                assertEquals(in.nextInt(), r.nextInt(31));
                assertEquals(in.nextInt(), r.nextInt(1073741825));
                assertEquals(in.nextLong(), Double.doubleToLongBits(r.nextDouble()));
                var p = r.forkPositional();
                assertEquals(in.nextLong(), p.at(-111222, 15, 1000).nextLong());
                assertEquals(in.nextLong(), p.fromHashOf("test:seed").nextLong());
                assertEquals(in.nextLong(), p.fromSeed(-11).nextLong());
                var w = new WorldgenRandom(algorithm.newInstance(seed));
                long decoration = w.setDecorationSeed(seed, -16, 32);
                assertEquals(in.nextLong(), decoration);
                w.setFeatureSeed(decoration, 4, 6);
                assertEquals(in.nextLong(), w.nextLong());
                w.setLargeFeatureSeed(seed, -1, 2);
                assertEquals(in.nextLong(), w.nextLong());
                w.setLargeFeatureWithSalt(seed, 1, -2, 34);
                assertEquals(in.nextLong(), w.nextLong());
                var state = new RandomState(seed, algorithm, Map.of(CLOUD, PARAMETERS, NETHER, PARAMETERS));
                var perlin = new PerlinNoise(algorithm.newInstance(seed));
                var simplex = new SimplexNoise(algorithm.newInstance(seed));
                var blend = new BlendedNoise(0.25, 0.125, 80, 160, 8).compileSampler(algorithm.newInstance(seed));
                for (int[] point : new int[][]{{0,0,0},{-17,-13,19},{522,27,-301},{29999999,-64,-4731}}) {
                    int x = point[0], y = point[1], z = point[2];
                    int i = 0;
                    for (float value : new float[]{perlin.get(x,y,z), simplex.get(x,y,z), simplex.get(x,z),
                            state.noise(CLOUD).get(x,y,z), blend.sampleValue(x,y,z), state.noise(NETHER).get(x,y,z)}) {
                        assertEquals(in.nextInt(), Float.floatToRawIntBits(value), algorithm + " at " + x + " channel " + i++);
                    }
                }
            }
            assertFalse(in.hasNext());
        }
    }

    @Test void independentStreamsAndCaches() {
        var other = Identifier.parse("example:other");
        var definitions = Map.of(CLOUD, PARAMETERS, other, PARAMETERS);
        var a = new RandomState(6, WorldgenRandom.Algorithm.XOROSHIRO, definitions);
        var b = new RandomState(7, WorldgenRandom.Algorithm.XOROSHIRO, definitions);
        var reverse = new RandomState(6, WorldgenRandom.Algorithm.XOROSHIRO, definitions);
        float first = a.noise(CLOUD).get(1,2,3);
        assertNotEquals(first, b.noise(CLOUD).get(1,2,3));
        assertNotEquals(first, reverse.noise(other).get(1,2,3));
        assertEquals(first, reverse.noise(CLOUD).get(1,2,3));
        assertEquals(first, a.noise(CLOUD).get(1,2,3));
        assertSame(a.noise(CLOUD), a.noise(CLOUD));
        var w = new WorldgenRandom(new LegacyRandomSource(0));
        w.setLargeFeatureSeed(25, -9, 17);
        assertEquals(w.nextLong(), WorldgenRandom.forCarver(21, 4, -9, 17).nextLong());
    }
}
