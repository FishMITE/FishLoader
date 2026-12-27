package net.neoforged.neoforge.event.level;

import net.minecraft.*;

public abstract class ChunkEvent extends LevelEvent {
    private final Chunk chunk;
    protected ChunkEvent(Chunk chunk) {
        super(chunk.worldObj);
        this.chunk = chunk;
    }
    public Chunk getChunk() { return chunk; }

    public static final class Load extends ChunkEvent {
        public Load(Chunk chunk) { super(chunk); }
    }

    public static final class Unload extends ChunkEvent {
        public Unload(Chunk chunk) { super(chunk); }
    }
}
