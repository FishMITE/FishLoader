package distribution;

import java.util.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenTypes;
import net.fabricmc.api.ModInitializer;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.Layout;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenPacks;

/** External caller, compiled against the distribution and mapped game API only. */
public final class Extension implements ModInitializer {
    private static final Identifier A = Identifier.parse("test:markers"), B = Identifier.parse("test:noise");
    private static final Identifier BIOME = Identifier.parse("test:cave");
    private static final HeightRange RANGE = new HeightRange(-64,384);

    private static final class Ore extends Block {
        Ore() { super(Material.stone,new BlockConstants()); }
    }

    public void onInitialize() {
        if (Loader.getInstance().getEnvironmentType()==net.fabricmc.api.EnvType.SERVER)
            org.moddedmite.fishloader.builtin.highway.game.Highway.registerBlock(Identifier.parse("test:ore"),Ore::new);
        var stone = BlockState.of(Block.stone,0);
        var water = BlockState.of(Block.waterStill,0);
        var lava = BlockState.of(Block.lavaStill,0);
        var states = List.of(BlockState.AIR,stone,water,lava);
        var biomes = Map.of(BIOME,BiomeGenBase.plains);
        Dimensions.register(save -> Map.of(
                A,new ChunkGeneratorFactory(new Layout(RANGE,RANGE,384,true,false,64,"test:markers",1,1,"1".repeat(64)),
                        seed -> new Markers(stone),biomes,states)));
        var platform = Identifier.parse("test:platform");
        Dimensions.registerGenerator(platform,Platform.CODEC);
        if ("upgrade".equals(System.getProperty("distribution.pass")))
            Dimensions.upgradePolicy(platform,org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest.UpgradePolicy.NEW_CHUNKS_ONLY);
        for (var key : List.of(B,platform)) Dimensions.registerDefinition(key,save -> {
            if ("reopen".equals(System.getProperty("distribution.pass")))
                throw new AssertionError("Reopened dimension consulted its original pack");
            var data = Loader.getInstance().getModContainer("terrain_extension").orElseThrow().findPath("data").orElseThrow();
            var settings = new DimensionDefinition.Settings(0,Map.of(BIOME,Identifier.parse("plains")));
            var packs = new ArrayList<WorldgenPacks.Pack>();
            packs.add(new WorldgenPacks.Pack("terrain_extension",data,0));
            if ("upgrade".equals(System.getProperty("distribution.pass"))) {
                if (!key.equals(platform)) throw new AssertionError("unexpected upgrade "+key);
                var override = java.nio.file.Path.of("platform-update");
                var dir = java.nio.file.Files.createDirectories(override.resolve("test/dimension"));
                java.nio.file.Files.writeString(dir.resolve("platform.json"),
                        java.nio.file.Files.readString(data.resolve("test/dimension/platform.json")).replace("127","120"));
                packs.add(new WorldgenPacks.Pack("upgrade",override,1));
                settings = new DimensionDefinition.Settings(0,2,2,settings.algorithm(),settings.lavaLevel(),
                        settings.rock(),settings.water(),settings.lava(),settings.extraBlocks(),settings.biomes());
            }
            return DimensionDefinition.capture(key,settings,packs);
        });
    }

    private record Platform(int y) implements WorldgenTypes.Generator<BlockState> {
        static final MapCodec<Platform> CODEC = Codec.intRange(0,127).fieldOf("y").xmap(Platform::new,Platform::y);
        public MapCodec<Platform> codec() { return CODEC; }
        public ChunkGenerator<BlockState,Identifier,NBTTagCompound> compile(WorldgenTypes.Context<BlockState> context) {
            return new ChunkGenerator<>() {
                public HeightRange getHeightAccessor() { return context.physical(); }
                public HeightRange getHeightAccessorForGeneration() { return context.generation(); }
                public Set<Identifier> possibleBiomes() { return Set.of(BIOME); }
                public Identifier getNoiseBiome(int x,int y,int z) { return BIOME; }
                public void buildTerrain(int cx,int cz,ChunkAccess<BlockState,NBTTagCompound> out) {
                    out.setBlockState(3,y,4,context.states().apply(Identifier.parse("stone")));
                }
            };
        }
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
