package net.neoforged.neoforge.event.tick;

import net.minecraft.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public abstract class EntityTickEvent extends EntityEvent {

    protected EntityTickEvent(Entity entity) {
        super(entity);
    }

    public static final class Pre extends EntityTickEvent implements ICancellableEvent {
        public Pre(Entity value) { super(value); }
    }

    public static final class Post extends EntityTickEvent {
        public Post(Entity value) { super(value); }
    }
}
