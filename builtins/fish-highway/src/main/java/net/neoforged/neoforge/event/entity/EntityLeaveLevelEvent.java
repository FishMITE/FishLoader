package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public class EntityLeaveLevelEvent extends EntityEvent {
    private final World level;

    public EntityLeaveLevelEvent(Entity entity, World level) {
        super(entity);
        this.level = level;
    }

    public World getLevel() { return level; }
}
