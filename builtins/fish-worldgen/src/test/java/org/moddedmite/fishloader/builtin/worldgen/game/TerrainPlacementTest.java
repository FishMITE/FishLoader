package org.moddedmite.fishloader.builtin.worldgen.game;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate;
import net.minecraft.world.level.levelgen.carver.*;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.Feature.Pos;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.placement.*;
import org.moddedmite.fishloader.builtin.worldgen.api.HeightRange;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TerrainPlacementTest {
    private static final HeightRange RANGE = new HeightRange(-16,32);
    private static final DensitySampler ZERO = (x,y,z) -> 0, ONE = (x,y,z) -> 1;
    private static final Aquifer.FluidPicker PICKER = Aquifer.FluidPicker.global(4,-12);
    private static final BlockPredicate<String> AIR = BlockPredicate.matching("air"::equals);
    private static final BlockPredicate<String> ROCK = BlockPredicate.matching("rock"::equals);

    private MemoryRegion<String> region() {
        return new MemoryRegion<>(RANGE,0,0,1,1,List.of("air","rock","water","lava","sand","ore","leaf"));
    }

    @Test void weightedRigidElementsAndLegacyPools() {
        var codec = WorldgenRegistries.POOL.codec();
        var json = JsonParser.parseString("""
                {"elements":[{"weight":3,"element":{"element_type":"single_pool_element",
                 "projection":"rigid","location":"example:post"}}]}
                """).getAsJsonObject();
        var pool = codec.parse(JsonOps.INSTANCE,json).getOrThrow();
        assertEquals(3,pool.templates().size());
        assertEquals(pool,codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,pool).getOrThrow()).getOrThrow());
        json.getAsJsonArray("elements").get(0).getAsJsonObject().addProperty("weight",0);
        assertTrue(codec.parse(JsonOps.INSTANCE,json).error().isPresent());
        json.add("templates",JsonParser.parseString("[\"example:post\"]"));
        assertTrue(codec.parse(JsonOps.INSTANCE,json).error().isPresent());
        json.remove("elements");
        assertEquals(1,codec.parse(JsonOps.INSTANCE,json).getOrThrow().templates().size());
    }

    @Test void anchorsAndClipping() {
        assertTrue(NoiseSettings.CODEC.parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"min_y\":-1,\"height\":32}")).error().isPresent());
        assertTrue(NoiseSettings.create(16,32).clampToHeightAccessor(RANGE).isEmpty());
        assertEquals(new HeightRange(-16,16),NoiseSettings.create(-32,32).clampToHeightAccessor(RANGE).orElseThrow());
        var gradient = new DensityTypes(RANGE).build().snapshot().decode(JsonParser.parseString("""
                {"type":"gradient","axis":"y","from_coordinate":{"above_bottom":1},
                 "to_coordinate":{"below_top":0},"from_value":1,"to_value":-1}
                """));
        assertEquals(1,gradient.sampleValue(0,-15,0));
        assertEquals(-1,gradient.sampleValue(0,15,0));
    }

    @Test void localAquiferHandlesNegativeCellsAndLava() {
        var random = RandomSource.create(1234).forkPositional();
        DensitySampler high = (x,y,z) -> 100;
        var wet = new Aquifer.NoiseBasedAquifer(new Aquifer.Config(high,ZERO,ONE,ZERO,ZERO,ZERO),PICKER,random);
        var dry = new Aquifer.NoiseBasedAquifer(new Aquifer.Config(high,ZERO,ONE,ZERO,ZERO,ONE),PICKER,random);
        assertEquals(Aquifer.State.AIR,dry.computeSubstance(-31,-4,-1,-1).state());
        assertEquals(Aquifer.State.WATER,wet.computeSubstance(-31,-4,-1,-1).state());
        assertEquals(Aquifer.State.LAVA,wet.computeSubstance(-31,-13,-1,-1).state());
        assertEquals(Aquifer.SOLID,wet.computeSubstance(-31,-13,-1,1));
        var bounded = new Aquifer.NoiseBasedAquifer(new Aquifer.Config(high,ZERO,ONE,ZERO,ZERO,ZERO),PICKER,random,4);
        for (int x : new int[]{-31,0,15,16,256,-31}) {
            assertEquals(wet.computeSubstance(x,-4,-1,-1),bounded.computeSubstance(x,-4,-1,-1));
            assertEquals(4,bounded.cachedCells());
        }
        bounded.clearCache();
        assertEquals(0,bounded.cachedCells());
        boolean update = false;
        for (int x = -32; x < 32; x++) update |= wet.computeSubstance(x,-12,0,-1).update();
        assertTrue(update);
    }

    private ChunkTerrainBuilder<String> terrain() {
        var palette = new ChunkTerrainBuilder.Palette<>("air","water","lava","rock",
                s -> s.equals("rock") || s.equals("sand"), s -> false);
        return new ChunkTerrainBuilder<>((x,y,z) -> y < 0 && y != -6 ? 1 : -1,
                Aquifer.createDisabled(PICKER),palette,(x,y,z) -> "lake",
                MaterialRules.sequence(List.of(MaterialRules.condition(
                        c -> c.stoneAbove() == 1 && !c.dry() && c.biome().equals("lake"),MaterialRules.block("sand")),
                        MaterialRules.block("rock"))));
    }

    @Test void surfaceSnapshotAndCavities() {
        var area = region();
        var result = terrain().fillChunk(area,0,0,null,null);
        assertEquals("water",area.get(0,-6,0));
        assertEquals("sand",area.get(0,-1,0));
        assertEquals("rock",area.get(0,-2,0));
        assertEquals(4,result.surface().getFirstAvailable(0,0));
        assertEquals(0,result.floor().getFirstAvailable(0,0));
        area.set(0,9,0,"rock");
        assertEquals(4,result.surface().getFirstAvailable(0,0));
    }

    @Test void bothCarversAreClippedAndOrderIndependent() {
        var height = HeightProvider.constant(VerticalAnchor.absolute(-5));
        for (WorldCarver carver : List.<WorldCarver>of(new CaveWorldCarver(1,height,2,1,-1),
                new CanyonWorldCarver(1,height,3,2,60,3))) {
            WorldCarver.Sources sources = (x,z) -> x == 0 && z == 0 ? List.of(carver) : List.of();
            var left = region();
            var right = region();
            for (int i = 0; i < 2; i++) {
                var mask = WorldCarver.mask(44,i,0,RANGE,sources);
                var result = terrain().fillChunk(left,i,0,mask,null);
                for (int x = i*16; x < i*16+16; x++) for (int z = 0; z < 16; z++) {
                    int surface = RANGE.minY(), floor = RANGE.minY();
                    for (int y = RANGE.minY(); y < RANGE.endY(); y++) {
                        String state = left.get(x,y,z);
                        if (!state.equals("air")) surface = y+1;
                        if (state.equals("rock") || state.equals("sand")) floor = y+1;
                    }
                    assertEquals(surface,result.surface().getFirstAvailable(x,z));
                    assertEquals(floor,result.floor().getFirstAvailable(x,z));
                }
                if (i == 0) assertEquals("air",left.get(16,-2,0));
                terrain().fillChunk(right,1-i,0,WorldCarver.mask(44,1-i,0,RANGE,sources),null);
            }
            int carved = 0;
            for (int x = 0; x < 32; x++) for (int z = 0; z < 16; z++) for (int y = -16; y < 16; y++) {
                assertEquals(left.get(x,y,z),right.get(x,y,z));
                if (y < 0 && y != -6 && left.get(x,y,z).equals("water")) carved++;
            }
            assertTrue(carved > 0);
        }
    }

    @Test void placementUsesDepthFirstRandomOrderAndFilters() {
        var area = region();
        var seen = new ArrayList<Integer>();
        var expected = new ArrayList<Integer>();
        var r = RandomSource.create(1);
        var ref = RandomSource.create(1);
        Feature<String> feature = (w,random,p) -> {
            seen.add(p.x());
            seen.add(random.nextInt());
            return true;
        };
        var chain = new PlacedFeature<>(feature,List.of(PlacementModifier.count(10),PlacementModifier.inSquare(),
                PlacementModifier.filter((w,p) -> p.x() < 8)));
        for (int i = 0; i < 10; i++) {
            int x = ref.nextInt(16);
            ref.nextInt(16);
            if (x < 8) {
                expected.add(x);
                expected.add(ref.nextInt());
            }
        }
        var rejected = new ArrayList<Pos>();
        assertTrue(new FeaturePlacer<>(area).place(chain,r,new Pos(0,0,0),
                (i,p,n) -> { if (i == 2 && n == 0) rejected.add(p); }));
        assertEquals(expected,seen);
        assertEquals(10-seen.size()/2,rejected.size());
        assertEquals(ref.nextLong(),r.nextLong());
    }

    @Test void oreVeinAndStandaloneOreUseDifferentInputs() {
        var vein = new OreVeinRule<>("ore","raw","filler",0,ONE,ONE,(x,y,z) -> -1,
                RandomSource.create(7).forkPositional());
        assertEquals("ore",vein.apply(new MaterialRules.Context(0,-4,0,2,1,0,0,0,"lake")));
        var area = region();
        terrain().fillChunk(area,0,0,null,null);
        var ore = new OreFeature<>(ROCK,"ore",24,0,AIR);
        assertTrue(ore.place(area,RandomSource.create(7),new Pos(8,-9,8)));
        assertFalse(ore.place(area,RandomSource.create(7),new Pos(8,-9,8)));
    }

    @Test void treePreflightsObstacles() {
        var area = region();
        var tree = new TreeFeature<>(4,0,2,ROCK,AIR,BlockStateProvider.simple("rock"),
                BlockStateProvider.simple("leaf"),null,List.of());
        area.set(8,0,8,"rock");
        area.set(8,3,8,"rock");
        assertFalse(tree.place(area,RandomSource.create(3),new Pos(8,1,8)));
        assertEquals("air",area.get(8,1,8));
        area.set(8,3,8,"air");
        assertTrue(tree.place(area,RandomSource.create(3),new Pos(8,1,8)));
        assertEquals("leaf",area.get(8,5,8));
    }
}
