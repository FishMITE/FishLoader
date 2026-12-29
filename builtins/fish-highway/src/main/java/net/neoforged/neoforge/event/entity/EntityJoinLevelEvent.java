package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public class EntityJoinLevelEvent extends EntityEvent implements ICancellableEvent {
    private final World level;
    private final boolean loadedFromDisk;

    public EntityJoinLevelEvent(Entity entity, World level) {
        this(entity, level, false);
    }

    public EntityJoinLevelEvent(Entity entity, World level, boolean loadedFromDisk) {
        super(entity);
        this.level = level;
        this.loadedFromDisk = loadedFromDisk;
    }

    public World getLevel() { return level; }

    /** True for an entity restored from server chunk NBT, before it enters the world's entity list. */
    public boolean loadedFromDisk() { return loadedFromDisk; }
}
