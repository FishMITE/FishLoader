package example;

import org.moddedmite.fishloader.builtin.highway.game.worldgen.density.DensityTypes;

import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.level.chunk.*;
import java.util.*;
import net.minecraft.world.level.levelgen.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.*;
import net.fabricmc.api.ModInitializer;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockStateAccess;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.*;

public final class WorldServerRoundTripTest implements ModInitializer {
    private static final String PASS = System.getProperty("worldgen.pass");
    private static final HeightRange RANGE = new HeightRange(-64,384);
    private static final Identifier KEY = Identifier.parse("test:markers");
    private static final Identifier BIOME = Identifier.parse("probe:grass");

    private static final Identifier NOISE = Identifier.parse("test:noise");
    private static final Identifier CAVE = Identifier.parse("test:cave");
    private static final int[] MARKERS = {-64,-1,0,255,256,319};

    private static List<BlockState> states() {
        return List.of(BlockState.AIR, BlockState.of(Block.stone,0),BlockState.of(Block.cobblestone,0),
                BlockState.of(Block.oreGold,0),BlockState.of(Block.oreIron,0),
                BlockState.of(Block.oreCoal,0),BlockState.of(Block.oreDiamond,0),BlockState.of(Block.chest,2),BlockState.of(Block.waterStill,0));
    }

    private static ChunkGeneratorFactory noise() {
        var rock = BlockState.of(Block.stone,0);
        var water = BlockState.of(Block.waterStill,0);
        var lava = BlockState.of(Block.lavaStill,0);
        var states = List.of(BlockState.AIR,rock,water,lava);
        var palette = new ChunkTerrainBuilder.Palette<>(BlockState.AIR,water,lava,rock,rock::equals,s -> false);
        var layout = new DimensionManifest.Layout(new HeightRange(0,256),new HeightRange(0,128),
                256,false,false,0,"minecraft:noise",1,1,"2".repeat(64));
        return new ChunkGeneratorFactory(layout,seed -> {
            var loader = new WorldgenPacks<BlockState>(id -> rock,DensityTypes::new);
            var pack = new WorldgenPacks.Pack("sample",Path.of(System.getProperty("worldgen.pack")),0);
            try (var session = loader.session(seed,WorldgenRandom.Algorithm.LEGACY)) {
                var loaded = session.load(List.of(pack),l -> {});
                return new NoiseBasedChunkGenerator<>(loaded.snapshot(),NOISE,states,palette,-64);
            } catch (java.io.IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        },Map.of(CAVE,BiomeGenBase.plains),states);
    }

    private static void check(boolean success,String field) {
        if (!success) throw new AssertionError(field);
    }

    private static final class Marker extends Block {
        static final BooleanProperty ACTIVE = BooleanProperty.create("active");
        Marker() { super(BlockBehaviour.Properties.of().material(Material.stone).extendedStateProperties(ACTIVE)); }
    }

    private Marker marker;
    private int terrainCalls;
    public void onInitialize() {
        var slots = org.moddedmite.fishloader.builtin.highway.api.LegacyBindings.of(Block.class);
        for (int id=256;id<8192;id++) slots.reserveSlot(id);
        marker = Highway.registerBlockOnly(Identifier.parse("worldgen_probe:marker"),Marker::new);
        Highway.registerTerrainPass(Identifier.parse("worldgen_probe:terrain"),(world,terrain) -> {
            if (world.provider instanceof Dimensions.Provider p && p.key.equals(KEY)
                    && terrain.chunkX()==-30 && terrain.chunkZ()==41) {
                terrainCalls++;
                check(terrain.get(3,-64,4).getBlock()==Block.stone,"terrain pass order");
                terrain.set(9,319,8,BlockState.of(Block.stone,0));
            }
        });
        Dimensions.register(save -> Map.of(KEY,new ChunkGeneratorFactory(
                new DimensionManifest.Layout(RANGE,RANGE,384,true,false,64,"probe:test",1,1,"1".repeat(64)),
                seed -> {
                    check(seed==196,"seed "+seed);
                    return new Source();
                }, Map.of(BIOME,BiomeGenBase.plains), states()),NOISE,noise()));
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class,event -> {
            try {
                for (int id : Dimensions.layout().ids()) {
                    var world=event.getServer().worldServerForDimension(id);
                    if (Dimensions.layout().keys().get(id).equals(KEY)) verify(world);
                    else verifyNoise(world);
                }
                Files.createFile(Path.of(PASS+".passed"));
            } catch (Throwable failure) {
                failure.printStackTrace();
            } finally {
                event.getServer().initiateShutdown();
            }
        });
    }

    private void verifyNoise(WorldServer world) throws Exception {
        world.getChunkFromChunkCoords(-30,41);
        int x=-480,z=656;
        check(!world.hasSkylight() && world.provider.hasNoSky && world.getSavedSkylightValue(x,255,z)==0,"no sky");
        check(world.getBlockId(x,127,z)==Block.stone.blockID,"noise top");
        for (int y=128;y<255;y++) check(world.getBlockId(x,y,z)==0,"noise air "+y);
        if (PASS.equals("create")) check(world.setBlock(x,255,z,Block.glowStone.blockID,0,0),"high light");
        check(world.getSavedBlocklightValue(x,254,z)==14,"block light");
        world.saveAllChunks(true,null);
    }

    private static NBTTagCompound itemTag;

    private void verify(WorldServer world) throws Exception {
        itemTag = new NBTTagCompound();
        check(new EntityItem(world,-464.5,0.5,660.5,new ItemStack(Block.stone,1,0))
                .writeToNBTOptional(itemTag),"item tag");
        verifyRecovery(world);
        check(Dimensions.getChunkNow(world,-30,41)==null,"unexpected load");
        if (PASS.equals("reopen")) verifyDamage(world);
        var found = world.getChunkProvider().findClosestStructure(world,"test:span",-450,0,660);
        check(found!=null && found.x==-465 && found.y==-1,"locate");
        check(Dimensions.getChunkNow(world,-30,41)==null,"locate loaded target");
        var chunk = world.getChunkFromChunkCoords(-30,41);
        verifySpan(world,chunk);
        var entries = ((StructureIndex.Holder)(Object)chunk).highway$structures().entries();
        check(entries.size()==1 && entries.getFirst().bounds().y0()==-64,"structure");
        check(chunk.getBlockStorageArray().length==24,"section count");
        int x=-477,z=660;
        check(Dimensions.getBiome(world,x,-64,z).orElseThrow().equals(BIOME),"biome");
        for (int i=0;i<MARKERS.length;i++) {
            int y=MARKERS[i];
            if (PASS.equals("create")) {
                check(world.getBlockId(x,y,z)==states().get(i+1).getBlock().blockID,"generated "+y);
                check(world.setBlock(x,y,z,Block.dirt.blockID,0,0),"write "+y);
            }
            check(world.getBlockId(x,y,z)==Block.dirt.blockID,"saved "+y);
        }
        check(world.hasSkylight() && chunk.hasSkylight(),"sky flag");
        check(world.getHeightValue(x,z)==320 && world.getHeightValue(x+1,z)==-64,"height map");
        check(world.getSavedSkylightValue(x+1,-64,z)==15 && world.getSavedSkylightValue(x,319,z)==0,"sky column");
        for (int y : new int[]{-65,320}) check(!world.setBlock(x,y,z,Block.dirt.blockID,0,0),"bounds "+y);
        for (int y : new int[]{-1,255}) {
            check(world.setBlock(x-3,y,z,Block.glowStone.blockID,0,0),"lamp");
            check(world.getFullBlockLightValue(x-3,y,z)==15 && world.getBlockLightValue(x-3,y,z)==15,"full light");
            world.getChunkFromChunkCoords(-31,41);
            check(world.getSavedBlocklightValue(x-4,y+1,z)==13,"edge "+y);
            check(world.setBlock(x-3,y,z,0,0,0),"remove");
            check(world.getSavedBlocklightValue(x-4,y+1,z)==0,"dark "+y);
        }
        if (PASS.equals("create")) {
            check(world.setBlock(x+2,-1,z,Block.chest.blockID,2,0),"chest");
            var chest = (TileEntityChest)world.getBlockTileEntity(x+2,-1,z);
            chest.setInventorySlotContents(0,new ItemStack(Block.stone,3,0));
        }
        var chest = (TileEntityChest)world.getBlockTileEntity(x+2,-1,z);
        check(chest.getStackInSlot(0).stackSize==3,"chest contents");
        var access = (WorldBlockStateAccess)(Object)world;
        var pos = new BlockPos(x+3,256,z);
        var active = ((BlockStateAccess)(Object)marker).defaultBlockState().setValue(Marker.ACTIVE,true);
        check(marker.blockID>4095,"narrow id "+marker.blockID);
        if (PASS.equals("create")) check(access.setBlock(pos,active,0),"wide write");
        check(access.getBlockState(pos).equals(active),"wide state");
        var entity = new EntityItem(world);
        entity.setPosition(x+1,-1,z);
        chunk.addEntity(entity);
        for (int y : new int[]{-1,0,255,256}) {
            entity.setPosition(x+1,y,z);
            world.updateEntityWithOptionalForce(entity,false);
            var lists = chunk.getEntityListsForReadingOnly();
            check(lists[RANGE.sectionIndex(y)].contains(entity),"bucket "+y);
            check(Arrays.stream(lists).filter(list -> list.contains(entity)).count()==1,"duplicate");
            check(world.getEntitiesWithinAABB(EntityItem.class,entity.boundingBox).contains(entity),"query "+y);
        }
        chunk.removeEntity(entity);
        for (int y : new int[]{-1,256}) {
            var pool = world.getWorldVec3Pool();
            check(world.getBlockCollisionForPhysicalReach(pool.getVecFromPool(x+.5,y+.5,z-2),
                    pool.getVecFromPool(x+.5,y+.5,z+.5))!=null,"ray "+y);
            entity.setPosition(x+.5,y+.25,z+.5);
            check(!world.getCollidingBlockBounds(entity.boundingBox,entity).isEmpty(),"collision "+y);
        }
        world.saveAllChunks(true,null);
        world.theChunkProviderServer.unloadChunksIfNotNearSpawn(-30,41);
        world.theChunkProviderServer.unloadQueuedChunks();
        check(Dimensions.getChunkNow(world,-30,41)==null,"unload");
        var neighbor = world.getChunkFromChunkCoords(-29,41);
        check(world.getBlockId(-464,-1,660)==Block.stone.blockID,"span neighbor");
        var located = world.getChunkProvider().findClosestStructure(world,"test:span",-464,0,660);
        check(located!=null && located.x==-465,"stored start");
        check(Dimensions.getChunkNow(world,-30,41)==null,"neighbor forced load");
        world.getChunkFromChunkCoords(-30,41);
        verifySpan(world,world.getChunkFromChunkCoords(-30,41));
        check(access.getBlockState(pos).equals(active),"wide state after unload");
        check(world.getBlockId(-471,319,664)==Block.stone.blockID,"terrain edit");
        check(terrainCalls==(PASS.equals("create") ? 1 : 0),"unexpected terrain calls "+terrainCalls);
        world.saveAllChunks(true,null);
    }

    private void verifyDamage(WorldServer world) throws Exception {
        // Corrupt a disposable test record, then restore the bytes for the normal reopen test.
        var region = Dimensions.layout().directory().resolve("DIM"+world.getDimensionId()+"/region/r.-1.1.mca");
        byte[] good = Files.readAllBytes(region), damaged = good.clone();
        int sector = java.nio.ByteBuffer.wrap(good).getInt(4*(2+9*32))>>>8;
        damaged[sector*4096+5] ^= 1;
        try {
            Files.write(region,damaged);
            try {
                world.getChunkFromChunkCoords(-30,41);
                throw new AssertionError("accepted corrupt chunk");
            } catch (IllegalStateException expected) {
                check(expected.getMessage().contains("Cannot load chunk"),"wrong failure "+expected);
            }
            check(Dimensions.getChunkNow(world,-30,41)==null,"published corrupt chunk");
            check(Arrays.equals(damaged,Files.readAllBytes(region)),"rewrote corruption");
        } finally {
            Files.write(region,good);
        }
    }

    // Each checkpoint owns a distinct region. Reopen a copy of its bytes in the next server JVM.
    private void verifyRecovery(WorldServer world) throws Exception {
        for (int phase=0;phase<3;phase++) {
            int cx=96+32*phase, cz=91;
            var region = Dimensions.layout().directory().resolve("DIM"+world.getDimensionId()+"/region/r."+(cx>>5)+".2.mca");
            var snapshot = Path.of("checkpoint-"+phase+".mca");
            if (PASS.equals("create")) {
                var chunk = world.getChunkFromChunkCoords(cx,cz);
                if (phase>0) {
                    var pending = world.getPendingBlockUpdates(chunk,true);
                    check(pending!=null && pending.size()==1,"consume pending");
                    world.setBlock(cx*16+8,-1,cz*16+8,Block.dirt.blockID,0,0);
                    if (phase==2) world.saveAllChunks(true,null);
                }
                Files.copy(region,snapshot);
            } else {
                Files.copy(snapshot,region,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                var chunk = world.getChunkFromChunkCoords(cx,cz);
                var pending = world.getPendingBlockUpdates(chunk,false);
                check((pending==null ? 0 : pending.size())==(phase==2 ? 0 : 1),"checkpoint tick "+phase);
                check(chunk.getBlockID(8,-1,8)==(phase==2 ? Block.dirt : Block.stone).blockID,"checkpoint state "+phase);
            }
        }
    }

    private void verifySpan(WorldServer world,Chunk chunk) {
        check(world.getBlockMetadata(-465,-1,660)==2,"structure chest facing");
        var chest = (TileEntityChest)world.getBlockTileEntity(-465,-1,660);
        check(chest!=null && chest.getStackInSlot(0).stackSize==2,"generated chest");
        long items = 0;
        for (var bucket : chunk.getEntityListsForReadingOnly())
            for (Object value : bucket) if (value instanceof EntityItem) items++;
        check(items==1,"generated entity count "+items);
        var pending = (List<?>)world.getPendingBlockUpdates(chunk,false);
        check(pending!=null && pending.stream().map(NextTickListEntry.class::cast)
                .filter(e -> e.yCoord==-1 && (e.xCoord==-468 || e.xCoord==-467)).count()==2,"generated ticks "+pending);
    }

    private static final class Source implements ChunkGenerator<BlockState,Identifier,NBTTagCompound> {
        public HeightRange getHeightAccessor() { return RANGE; }
        public HeightRange getHeightAccessorForGeneration() { return RANGE; }
        public Set<Identifier> possibleBiomes() { return Set.of(BIOME); }
        public Identifier getNoiseBiome(int x,int y,int z) { return BIOME; }
        public List<StructureStartData> createStructures(int x,int z) {
            if (x!=-30 || z!=41) return List.of();
            var box = new StructureIndex.Box(-465,-1,660,-464,0,660);
            return List.of(new StructureStartData(KEY.toString(),"test:span",x,z,box,
                    List.of(new StructureStartData.Piece("test:room",box,"test:pool")),0));
        }
        public void buildTerrain(int x,int z,ChunkAccess<BlockState,NBTTagCompound> out) {
            check(!PASS.equals("reopen") || x!=-30 || z!=41,"regeneration");
            if (z==91 && x>=96 && x<=160 && x%32==0) {
                check(PASS.equals("create"),"checkpoint regeneration");
                out.setBlockState(8,-1,8,states().get(1));
                var stone = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(Block.stone).toString();
                out.getBlockTicks().schedule(stone,x*16+8,-1,z*16+8,600,0,1);
            }
            if (z==41 && (x==-30 || x==-29)) {
                out.addReferenceForStructure("test:span",-30,41);
                if (x==-29) out.setBlockState(0,-1,4,states().get(1));
                else {
                    out.setStartForStructure(createStructures(x,z).getFirst());
                    out.setBlockState(15,-1,4,BlockState.of(Block.chest,2));
                    var chest = new TileEntityChest();
                    chest.xCoord=-465;
                    chest.yCoord=-1;
                    chest.zCoord=660;
                    chest.setInventorySlotContents(0,new ItemStack(Block.stone,2,0));
                    var tag = new NBTTagCompound();
                    chest.writeToNBT(tag);
                    out.setBlockEntityNbt(tag);
                    out.addEntity(itemTag);
                    out.setBlockState(12,-1,4,states().get(1));
                    out.setBlockState(13,-1,4,BlockState.of(Block.waterStill,0));
                    var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
                    out.getBlockTicks().schedule(blocks.getKey(Block.stone).toString(),-468,-1,660,600,1,0);
                    out.getFluidTicks().schedule(blocks.getKey(Block.waterStill).toString(),-467,-1,660,600,1,1);
                }
            }
            out.addStructureBounds("test:gallery",new int[]{x*16,-64,z*16,x*16+15,319,z*16+15});
            for (int i=0;i<MARKERS.length;i++) out.setBlockState(3,MARKERS[i],4,states().get(i+1));
        }
    }
}
