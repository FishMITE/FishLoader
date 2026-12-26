package net.neoforged.neoforge.event.tick;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public abstract class PlayerTickEvent extends PlayerEvent {

    protected PlayerTickEvent(EntityPlayer entity) {
        super(entity);
    }

    public static final class Pre extends PlayerTickEvent {
        public Pre(EntityPlayer value) { super(value); }
    }

    public static final class Post extends PlayerTickEvent {
        public Post(EntityPlayer value) { super(value); }
    }
}
