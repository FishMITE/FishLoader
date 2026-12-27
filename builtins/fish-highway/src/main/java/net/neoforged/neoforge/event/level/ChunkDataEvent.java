package net.neoforged.neoforge.event.level;

import net.minecraft.Chunk;
import net.minecraft.NBTTagCompound;

/** The live Anvil Level compound. Store mod values under a namespaced key during Save. */
public abstract class ChunkDataEvent extends ChunkEvent {
    private final NBTTagCompound data;

    protected ChunkDataEvent(Chunk chunk, NBTTagCompound data) {
        super(chunk);
        this.data = data;
    }

    public NBTTagCompound getData() { return data; }

    public static final class Load extends ChunkDataEvent {
        public Load(Chunk chunk, NBTTagCompound data) { super(chunk, data); }
    }

    public static final class Save extends ChunkDataEvent {
        public Save(Chunk chunk, NBTTagCompound data) { super(chunk, data); }
    }
}
