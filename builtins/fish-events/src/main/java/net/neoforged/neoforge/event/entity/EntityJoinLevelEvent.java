package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public class EntityJoinLevelEvent extends EntityEvent implements ICancellableEvent {
    private final World level;

    public EntityJoinLevelEvent(Entity entity, World level) {
        super(entity);
        this.level = level;
    }

    public World getLevel() { return level; }
}
