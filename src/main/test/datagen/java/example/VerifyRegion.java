package example;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.*;
import static example.WorldgenData.id;

/** Headless fixture only. Exercise actual traversal order with separate requests. */
public final class VerifyRegion {
    private static final int MIN = -16, SIZE = 48;
    private static final Map<String,Integer> COLORS = Map.of("air",0xe1f1fa,"rock",0x464855,
            "water",0x268ddb,"marker",0xe5a842,"log",0x884523,"leaf",0x53924a,"ore",0xb49999);

    public static void main(String[] args) throws IOException {
        org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap.beginDataGeneration(() ->
                SymmetricPair.register(org.moddedmite.fishloader.api.event.ModEvents.get("highway_example")));
        var snapshot = PackCheck.packs().reload(123,WorldgenRandom.Algorithm.XOROSHIRO,List.of(Path.of(args[0])));
        var output = Files.createDirectories(Path.of(args[1]));
        var range = snapshot.settings(id("wet")).heights();
        var chunks = new ArrayList<Chunk>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) chunks.add(new Chunk(x,z));
        var region = new MemoryRegion<>(range,0,0,2,2,PackCheck.PALETTE);
        var pipeline = PackCheck.wetPipeline(snapshot,region);
        var cold = pipeline.profile(chunks,Stage.FEATURES);
        var repeat = pipeline.profile(chunks.reversed(),Stage.FEATURES);
        if (cold.stages().get(Stage.TERRAIN).chunks() != 25 || cold.stages().get(Stage.FEATURES).chunks() != 9
                || repeat.stages().values().stream().anyMatch(s -> s.chunks() != 0 || s.nanos() != 0))
            throw new AssertionError("Unexpected stage counts: "+cold+" / "+repeat);
        var other = new MemoryRegion<>(range,0,0,2,2,PackCheck.PALETTE);
        var reverse = PackCheck.wetPipeline(snapshot,other);
        for (var chunk : chunks.reversed()) reverse.request(List.of(chunk),Stage.FEATURES);

        var map = new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_RGB);
        var bed = new BufferedImage(SIZE,SIZE,BufferedImage.TYPE_INT_RGB);
        var slice = new BufferedImage(SIZE,range.height(),BufferedImage.TYPE_INT_RGB);
        var csv = new StringBuilder("x,z,surface_y,floor_y\n");
        for (int z = MIN; z < MIN+SIZE; z++) for (int x = MIN; x < MIN+SIZE; x++) {
            var key = new Chunk(x >> 4,z >> 4);
            var a = pipeline.terrain(key).orElseThrow();
            var b = reverse.terrain(key).orElseThrow();
            int top = a.surface().getFirstAvailable(x,z), floor = a.floor().getFirstAvailable(x,z);
            if (top != b.surface().getFirstAvailable(x,z) || floor != b.floor().getFirstAvailable(x,z))
                throw new AssertionError("Height mismatch at "+x+","+z);
            csv.append(x+","+z+","+top+","+floor+"\n");
            map.setRGB(x-MIN,z-MIN,0x010101*((top-range.minY())*255/range.height()));
            bed.setRGB(x-MIN,z-MIN,0x010101*((floor-range.minY())*255/range.height()));
            for (int y = range.minY(); y < range.endY(); y++) {
                var state = region.get(x,y,z);
                if (!state.equals(other.get(x,y,z))) throw new AssertionError("State mismatch at "+x+","+y+","+z);
                if (z == 6) slice.setRGB(x-MIN,range.endY()-1-y,COLORS.get(state));
            }
        }
        Files.writeString(output.resolve("heights.csv"),csv);
        ImageIO.write(map,"png",output.resolve("surface.png").toFile());
        ImageIO.write(bed,"png",output.resolve("floor.png").toFile());
        ImageIO.write(slice,"png",output.resolve("section.png").toFile());
        Files.writeString(output.resolve("profile.txt"),"cold "+cold+"\nrepeat "+repeat+"\n");
    }
}
