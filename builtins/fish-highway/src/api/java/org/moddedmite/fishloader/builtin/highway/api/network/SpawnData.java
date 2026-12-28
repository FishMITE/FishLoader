package org.moddedmite.fishloader.builtin.highway.api.network;

import java.nio.ByteBuffer;

/** Optional initial state for Highway non-living entities. Use the same field order on both sides. */
public interface SpawnData {
    int MAX_BYTES = 4096;

    /** Append fields using relative puts. Highway flips the buffer. */
    void writeSpawnData(ByteBuffer buffer);

    /** Consume the entire read-only buffer before the entity enters the client world. */
    void readSpawnData(ByteBuffer buffer);
}
