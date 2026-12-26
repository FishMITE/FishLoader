package net.neoforged.neoforge.event.tick;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class LevelTickEvent extends Event {
    private final World level;

    protected LevelTickEvent(World level) {
        this.level = level;
    }

    public World getLevel() { return level; }

    public static final class Pre extends LevelTickEvent {
        public Pre(World value) { super(value); }
    }

    public static final class Post extends LevelTickEvent {
        public Post(World value) { super(value); }
    }
}
