package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.network.WorldgenChunkData;
import org.spongepowered.asm.mixin.*;

@Mixin(ChunkProviderClient.class)
public abstract class ClientChunkCacheMixin implements WorldgenChunkData.Cache {
    @Shadow private World worldObj;
    @Shadow public LongHashMap chunkMapping;
    @Shadow public abstract void unloadChunk(int x,int z);

    @Override public Chunk highway$current(int x,int z) {
        return (Chunk)chunkMapping.getValueByKey(ChunkCoordIntPair.chunkXZ2Int(x,z));
    }

    @Override public void highway$publish(int x,int z,Chunk snapshot) {
        var range = ExtendedChunk.layout(worldObj).physical();
        long key = ChunkCoordIntPair.chunkXZ2Int(x,z);
        var current = (Chunk)chunkMapping.getValueByKey(key);
        if (snapshot==null) {
            if (current!=null) unloadChunk(x,z);
        } else if (current==null) {
            snapshot.isChunkLoaded = true;
            chunkMapping.add(key,snapshot);
            worldObj.addTileEntity(snapshot.chunkTileEntityMap.values());
            for (Object tile : snapshot.chunkTileEntityMap.values().toArray())
                ((net.neoforged.neoforge.common.extensions.IBlockEntityExtension)tile).onLoad();
        } else if (current!=snapshot) {
            // Retain tracked entities and references to this column across FULL refreshes.
            var data = ExtendedChunk.of(current);
            var incoming = ExtendedChunk.of(snapshot);
            current.storageArrays = snapshot.storageArrays;
            current.heightMap = snapshot.heightMap;
            current.precipitationHeightMap = snapshot.precipitationHeightMap;
            System.arraycopy(snapshot.getBiomeArray(),0,current.getBiomeArray(),0,256);
            System.arraycopy(incoming.biomes,0,data.biomes,0,data.biomes.length);
            data.revision++;
            for (Object tile : current.chunkTileEntityMap.values()) ((TileEntity)tile).invalidate();
            current.chunkTileEntityMap.clear();
            for (Object tile : snapshot.chunkTileEntityMap.values()) current.addTileEntity((TileEntity)tile);
        }
        worldObj.markBlockRangeForRenderUpdate(x*16-1,range.minY(),z*16-1,x*16+16,range.getMaxY(),z*16+16);
    }
}
