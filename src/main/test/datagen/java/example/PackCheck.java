package example;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.MemoryRegion;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.WorldgenPipeline;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import java.util.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.carver.*;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.scheduler.ChunkScheduler.*;

final class PackCheck {
    private static Identifier id(String path) { return Identifier.parse("example:"+path); }
    static final List<String> PALETTE = List.of("air","rock","marker","water","log","leaf","ore");

    static final net.neoforged.neoforge.registries.datamaps.DataMapType<WorldgenRegistries.Biome, Integer> RAIN =
            net.neoforged.neoforge.registries.datamaps.DataMapType.builder(id("rain"),
                    WorldgenRegistries.BIOME.key(), com.mojang.serialization.Codec.INT).build();

    static WorldgenPacks<String> packs() {
        var states = new HashMap<Identifier,String>();
        PALETTE.forEach(state -> states.put(id(state),state));
        return new WorldgenPacks<>(states::get,DensityTypes::new,Map.of(),AtHeight.types(),Pillar.types(),PaintAbove.types()).withDataMap(RAIN);
    }

    static WorldgenPipeline<String,Identifier> wetPipeline(WorldgenPacks.Snapshot<String> snapshot,
                                                          MemoryRegion<String> region) {
        var palette = new ChunkTerrainBuilder.Palette<>("air","air","air","rock",
                s -> s.equals("rock") || s.equals("marker"),"marker"::equals);
        return snapshot.pipeline(id("wet"),JsonParser.parseString("""
                {"type":"fixed","biome":"example:karst"}
                """).getAsJsonObject(),region,palette,-8);
    }

    static Runnable wetSession(WorldgenPacks.Snapshot<String> snapshot, int expectedSea) {
        var region = new MemoryRegion<>(snapshot.settings(id("wet")).heights(),0,0,1,1,PALETTE);
        var pipeline = wetPipeline(snapshot,region);
        return () -> {
            var center = new Chunk(0,0);
            pipeline.request(List.of(center),Stage.FEATURES);
            if (pipeline.status(center) != Stage.FEATURES || pipeline.count(Stage.TERRAIN) != 9)
                throw new AssertionError("Incomplete terrain window");
            for (int y = 11; y <= 15; y++) {
                String expected = y >= 12 && y <= 14 ? "log" : "air";
                if (!expected.equals(region.get(3,y,6)) || !expected.equals(region.get(7,y,6))
                        || !region.get(5,y,6).equals("air")) throw new AssertionError("Custom pillar at "+y);
            }
            int flooded = 0;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                if (!region.get(x,0,z).equals("marker") || !region.get(x,expectedSea-1,z).equals("water")
                        || !region.get(x,expectedSea,z).equals("air")) throw new AssertionError("Wet session sea "+expectedSea);
                if (region.get(x,2,z).equals("water")) flooded++;
            }
            if (flooded == 0) throw new AssertionError("No flooded carving");
        };
    }

    static void checkPaint(WorldgenPacks.Snapshot<String> snapshot, String lower) {
        checkPaint(snapshot,lower,false);
    }

    static void checkPaint(WorldgenPacks.Snapshot<String> snapshot, String lower, boolean adapt) {
        var region = new MemoryRegion<>(snapshot.settings(id("test")).heights(),0,0,1,1,PALETTE);
        var palette = new ChunkTerrainBuilder.Palette<>("air","air","air","rock","rock"::equals,s -> false);
        var source = JsonParser.parseString("""
                {"type":"fixed","biome":"example:plain"}
                """).getAsJsonObject();
        var pipeline = snapshot.pipeline(id("test"),source,region,palette,-8);
        var center = new Chunk(0,0);
        pipeline.request(List.of(center),Stage.FEATURES);
        if (pipeline.references(center).getFirst().adapt() != adapt) throw new AssertionError("Terrain adaptation");
        if (!lower.equals(region.get(8,4,8)) || !"marker".equals(region.get(8,5,8)))
            throw new AssertionError("Processor chain at absolute Y=4 and Y=5");
    }

    static void verify(WorldgenPacks.Snapshot<String> original) {
        var plain = original.lookup().registryOrThrow(WorldgenRegistries.BIOME.key()).get(id("plain")).orElseThrow();
        if (!Integer.valueOf(8).equals(plain.getData(RAIN))) throw new AssertionError("Missing biome data map");
        var blocks = new ChunkTerrainBuilder.Palette<>("air","water","air","rock","rock"::equals,s -> false);
        var basin = new NoiseBasedChunkGenerator<>(original,id("basin"),PALETTE,blocks,-8);
        var ridge = new NoiseBasedChunkGenerator<>(original,id("ridge"),PALETTE,blocks,-8);
        if (basin.environment().sunAngle()!=180 || basin.environment().skyColor()!=0x305080
                || basin.environment().fogColor()!=0x203040 || basin.environment().ambient()!=0.35f
                || basin.coordinateScale()!=2 || ridge.environment().sunAngle()!=-1)
            throw new AssertionError("Dimension environment binding");
        var terrain = original.settings(id("test"));
        wetSession(original,7).run();
        var source = JsonParser.parseString("""
                {"type":"multi_noise","preset":"example:test"}
                """).getAsJsonObject();
        var region = new MemoryRegion<>(terrain.heights(),0,0,1,1,PALETTE);
        var palette = new ChunkTerrainBuilder.Palette<>("air","air","air","rock","rock"::equals,s -> false);
        var builder = terrain.builder(palette,(x,y,z) -> id("plain"),-8);
        var wet = original.settings(id("wet"));
        var first = wet.builder(palette,(x,y,z) -> id("plain"),-8);
        var second = wet.builder(palette,(x,y,z) -> id("plain"),-8);
        if (!(first.aquifer() instanceof Aquifer.NoiseBasedAquifer cache) || first.aquifer() == second.aquifer())
            throw new AssertionError("Aquifer isolation");
        var left = new MemoryRegion<>(wet.heights(),0,0,1,1,PALETTE);
        var right = new MemoryRegion<>(wet.heights(),0,0,1,1,PALETTE);
        var updates = first.fillChunk(left,-1,0,null,null).updates();
        first.fillChunk(left,0,0,null,null);
        cache.clearCache();
        second.fillChunk(right,0,0,null,null);
        if (!updates.equals(second.fillChunk(right,-1,0,null,null).updates())) throw new AssertionError("Fluid updates");
        for (int x = -16; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
            String expected = y <= 1 ? "marker" : y < 4 ? "ore" : y < 7 ? "water" : "air";
            if (!expected.equals(left.get(x,y,z)) || !expected.equals(right.get(x,y,z)))
                throw new AssertionError("Wet terrain at "+x+","+y+","+z+" got "+left.get(x,y,z));
        }
        var sources = original.carvers((x,y,z) -> id(x == -4 && y == 0 && z == 0 ? "karst" : "plain"));
        var selected = sources.at(-1,0);
        var holders = WorldCarver.LIST_CODEC.parse(original.lookup().jsonOps(),
                JsonParser.parseString("[\"example:cave\",\"example:canyon\"]")).getOrThrow();
        if (!holders.stream().map(holder -> holder.value()).toList().equals(selected))
            throw new AssertionError("Carver holder binding");
        if (!sources.at(0,0).isEmpty() || selected.size() != 2 || !(selected.get(0) instanceof CaveWorldCarver)
                || !(selected.get(1) instanceof CanyonWorldCarver)) throw new AssertionError("Carver binding");
        var west = WorldgenPipeline.createCarvingMask(123,new ChunkPos(-1,0),terrain.settings().anchorContext(),terrain.heights(),sources);
        var east = WorldgenPipeline.createCarvingMask(123,ChunkPos.ZERO,terrain.settings().anchorContext(),terrain.heights(),sources);
        boolean crossing = false;
        for (int y = 0; y < 4; y++) for (int z = 0; z < 16; z++)
            crossing |= west.getColumn(15,z).isCarved(y) && east.getColumn(0,z).isCarved(y);
        if (!crossing) throw new AssertionError("Missing cross-border carving");
        var carved = new MemoryRegion<>(terrain.heights(),0,0,1,1,PALETTE);
        builder.fillChunk(carved,0,0,east,null);
        var protectedPalette = new ChunkTerrainBuilder.Palette<>("air","air","air","rock","rock"::equals,"rock"::equals);
        terrain.builder(protectedPalette,(x,y,z) -> id("plain"),-8).fillChunk(carved,-1,0,west,null);
        for (int y = 0; y < 4; y++) for (int z = 0; z < 16; z++)
            if (!carved.get(-1,y,z).equals("rock") || !carved.get(0,y,z).equals(east.getColumn(0,z).isCarved(y) ? "air" : "rock"))
                throw new AssertionError("Carver protection");
        var pipeline = original.pipeline(id("test"),source,region,palette,-8);
        pipeline.request(List.of(new Chunk(0,0)),Stage.FEATURES);
        if (!region.get(0,3,0).equals("rock") || !region.get(0,4,0).equals("air")
                || !region.get(8,4,8).equals("marker") || !region.get(2,5,2).equals("marker")) throw new AssertionError("Terrain and placement");

        if (!region.get(8,5,8).equals("marker") || !region.get(12,4,12).equals("log")
                || !region.get(12,7,12).equals("leaf")) throw new AssertionError("Vertical joint and tree");
        int ores = 0;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            for (int y = 0; y < 4; y++) if (region.get(x,y,z).equals("ore")) ores++;
        if (ores == 0) throw new AssertionError("Missing ore");

        int hash = 1;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            for (int y = 0; y < 16; y++) hash = 31*hash + region.get(x,y,z).hashCode();
        if (hash != -314066336) throw new AssertionError("Unexpected seed 123 chunk hash " + hash);
        System.out.println("Worldgen pack chunk verified " + hash);
    }
}
