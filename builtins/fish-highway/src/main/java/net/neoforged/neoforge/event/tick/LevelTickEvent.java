package net.neoforged.neoforge.event.tick;

import java.util.function.BooleanSupplier;
import net.minecraft.World;
import net.neoforged.bus.api.*;

public abstract class LevelTickEvent extends Event {
    private final World level;
    private final BooleanSupplier hasTime;

    protected LevelTickEvent(BooleanSupplier hasTime, World level) {
        this.hasTime = hasTime;
        this.level = level;
    }

    public boolean hasTime() { return hasTime.getAsBoolean(); }
    public World getLevel() { return level; }

    public static final class Pre extends LevelTickEvent {
        public Pre(BooleanSupplier hasTime, World level) { super(hasTime, level); }
    }

    public static final class Post extends LevelTickEvent {
        public Post(BooleanSupplier hasTime, World level) { super(hasTime, level); }
    }
}
