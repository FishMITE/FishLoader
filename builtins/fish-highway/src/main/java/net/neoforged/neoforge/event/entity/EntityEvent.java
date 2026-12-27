package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class EntityEvent extends Event {
    private final Entity entity;

    protected EntityEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() { return entity; }
}
