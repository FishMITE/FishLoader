package org.moddedmite.fishloader.builtin.highway.game.serialization;

import net.minecraft.world.level.chunk.storage.SerializableChunkData;

import java.nio.file.Path;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.mixin.serialization.AnvilAccess;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.ExtendedChunk;

/** Synchronous owner-thread I/O. Only an absent region entry may fall through to generation. */
public final class ExtendedChunkLoader implements IChunkLoader {
    private final RegionStorage storage;
    private final Dimensions.Provider provider;
    private final AnvilAccess codec;

    public ExtendedChunkLoader(Path directory, Dimensions.Provider provider) {
        this.provider = provider;
        storage = new RegionStorage(directory.resolve("region"));
        codec = (AnvilAccess)(Object)new AnvilChunkLoader(directory.toFile());
    }

    private void check(World world) {
        var session = Dimensions.layout();
        if (world.provider != provider || session == null || session.owner() != Thread.currentThread()
                || session.server().worldServerForDimension(provider.dimensionId) != world)
            throw new RegistrySerializationException("Foreign or stale chunk loader");
    }

    public synchronized Chunk loadChunk(World world,int x,int z) {
        check(world);
        try {
            var bytes = storage.read(x,z);
            if (bytes.isEmpty()) return null;
            var level = SerializableChunkData.parse(bytes.get(),provider,x,z);
            var chunk = codec.highway$read(world,level);
            ExtendedChunk.of(chunk).relight();
            return chunk;
        } catch (Exception failure) {
            throw new RegistrySerializationException("Cannot read extended chunk "+provider.key+" "+x+","+z+" "+failure.getMessage(),failure);
        }
    }

    public synchronized void saveChunk(World world,Chunk chunk) {
        check(world);
        int x=chunk.xPosition, z=chunk.zPosition;
        try {
            world.checkSessionLock();
            var data = ExtendedChunk.of(chunk);
            var old = storage.read(x,z);
            long revision = old.isEmpty() ? 0 : SerializableChunkData.parse(old.get(),provider,x,z)
                    .getCompoundTag(SerializableChunkData.KEY).getLong("Revision");
            if (chunk.worldObj != world || revision != data.revision)
                throw new RegistrySerializationException("Stale chunk revision");
            var level = new NBTTagCompound();
            codec.highway$write(chunk,world,level);
            var bytes = SerializableChunkData.write(level);
            SerializableChunkData.parse(bytes,provider,x,z);
            storage.write(x,z,bytes);
            data.revision++;
        } catch (Exception failure) {
            chunk.isModified = true;
            throw new RegistrySerializationException("Cannot save extended chunk "+provider.key+" "+x+","+z+" "+failure.getMessage(),failure);
        }
    }

    public void saveExtraChunkData(World world,Chunk chunk) {}
    public void chunkTick() {}
    public void saveExtraData() {}
}
