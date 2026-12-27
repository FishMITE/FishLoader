package net.neoforged.neoforge.event.entity;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public class EntityTravelToDimensionEvent extends EntityEvent implements ICancellableEvent {
    private final int dimension;

    public EntityTravelToDimensionEvent(Entity entity, int dimension) {
        super(entity);
        this.dimension = dimension;
    }

    public int getDimension() { return dimension; }
}
