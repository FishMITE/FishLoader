package distribution;

import java.io.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

/** External caller, compiled against the distribution and mapped game API only. */
public final class Extension implements ModInitializer {
    private static final Identifier A = Identifier.parse("test:markers"), B = Identifier.parse("test:noise");
    private static final Identifier BIOME = Identifier.parse("test:cave");
    private static final HeightRange RANGE = new HeightRange(-64,384);

    public void onInitialize() {
        var data = Loader.getInstance().getModContainer("terrain_extension").orElseThrow().findPath("data").orElseThrow();
        var stone = BlockState.of(Block.stone,0);
        var water = BlockState.of(Block.waterStill,0);
        var lava = BlockState.of(Block.lavaStill,0);
        var states = List.of(BlockState.AIR,stone,water,lava);
        var palette = new ChunkTerrainBuilder.Palette<>(BlockState.AIR,water,lava,stone,stone::equals,s -> false);
        var biomes = Map.of(BIOME,BiomeGenBase.plains);
        Dimensions.register(save -> Map.of(
                A,new ChunkGeneratorFactory(new Layout(RANGE,RANGE,384,true,false,64,"test:markers",1,1,"1".repeat(64)),
                        seed -> new Markers(stone),biomes,states),
                B,new ChunkGeneratorFactory(new Layout(new HeightRange(0,256),new HeightRange(0,128),
                        256,false,false,0,"minecraft:noise",1,1,"2".repeat(64)),seed -> {
                    var loader = new WorldgenPacks<BlockState>(id -> stone,DensityTypes::new);
                    try (var session = loader.session(seed,WorldgenRandom.Algorithm.LEGACY)) {
                        var packs = List.of(new WorldgenPacks.Pack("terrain_extension",data,0));
                        var snapshot = session.load(packs,ignored -> {}).snapshot();
                        return new NoiseBasedChunkGenerator<>(snapshot,B,states,palette,-64);
                    } catch (IOException e) { throw new UncheckedIOException(e); }
                },biomes,states)));
    }

    private record Markers(BlockState stone) implements ChunkGenerator<BlockState,Identifier,NBTTagCompound> {
        public HeightRange getHeightAccessor() { return RANGE; }
        public HeightRange getHeightAccessorForGeneration() { return RANGE; }
        public Set<Identifier> possibleBiomes() { return Set.of(BIOME); }
        public Identifier getNoiseBiome(int x,int y,int z) { return BIOME; }
        public void buildTerrain(int cx,int cz,ChunkAccess<BlockState,NBTTagCompound> out) {
            for (int x=0;x<16;x++) for (int z=0;z<16;z++) out.setBlockState(x,-1,z,stone);
            for (int y : new int[]{-64,0,255,256,319}) out.setBlockState(3,y,4,stone);
        }
    }
}
