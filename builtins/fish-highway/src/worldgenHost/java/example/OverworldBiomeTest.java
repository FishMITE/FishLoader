package example;

import java.util.Arrays;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.biome.OverworldBiomes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;

final class OverworldBiomeTest {
    private static final Identifier GROVE = Identifier.parse("worldgen_probe:grove");
    private static int[] original;
    private static final class Grove extends BiomeGenBase {
        Grove(int slot) { super(slot); }
    }

    private static int[] sample(int x, int width) {
        var land = new GenLayer(1L) {
            @Override public int[] getInts(int x, int z, int w, int h, int scale) {
                var cells = new int[w*h];
                Arrays.fill(cells, 1);
                return cells;
            }
        };
        var layer = new GenLayerBiome(200L, land, WorldType.DEFAULT);
        layer.initWorldGenSeed(196L);
        return Arrays.copyOf(layer.getInts(x,-64,width,128,1), width*128);
    }

    static void register() {
        original = sample(-64,128);
        var grove = OverworldBiomes.register(GROVE, 120, Grove::new);
        OverworldBiomes.replace(BiomeGenBase.forest, grove, 0.15f);
        OverworldBiomes.replace(BiomeGenBase.forest, BiomeGenBase.plains, 0.10f);
    }

    static void verify(WorldServer world) {
        var full = sample(-64,128);
        var part = sample(-16,32);
        int forest = 0, grove = 0, plains = 0;
        for (int i=0;i<full.length;i++) {
            int x = i % 128;
            if (x >= 48 && x < 80 && full[i] != part[i/128*32 + x-48]) throw new AssertionError("Window-dependent biome");
            if (original[i] != BiomeGenBase.forest.biomeID) {
                if (original[i] != full[i]) throw new AssertionError("Unrelated biome changed");
                continue;
            }
            forest++;
            if (full[i] == 120) grove++;
            else if (full[i] == BiomeGenBase.plains.biomeID) plains++;
            else if (full[i] != original[i]) throw new AssertionError("Unknown replacement");
        }
        if (forest == 0 || Math.abs((double)grove/forest-.15) > .03 || Math.abs((double)plains/forest-.10) > .03)
            throw new AssertionError("Unexpected shares " + forest + "/" + grove + "/" + plains);
        if (!GROVE.equals(BiomeRules.idOf(BiomeGenBase.biomeList[120]))
                || !BiomeRules.matchesTag(Identifier.parse("minecraft:is_overworld"),GROVE))
            throw new AssertionError("Missing overworld registry binding");

        // Check the final Voronoi layer and the actual column bytes, including after a fresh JVM reopens the save.
        int x = 60448, z = 18656; // Seed 196, default R196 overworld.
        if (world.getWorldChunkManager().getBiomeGenAt(x,z).biomeID != 120)
            throw new AssertionError("Grove absent from final overworld layer");
        var chunk = world.getChunkFromChunkCoords(x>>4,z>>4);
        if ((chunk.getBiomeArray()[0] & 255) != 120 || world.getBiomeGenForCoords(x,z) != BiomeGenBase.biomeList[120])
            throw new AssertionError("Missing grove in overworld chunk");
    }
}
