package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.Entity;

/** Records the origin of entities until the chunk publishes its first batch to the world. */
public interface ChunkEntityJoins {
    void highway$markRestored(Entity entity);
}
