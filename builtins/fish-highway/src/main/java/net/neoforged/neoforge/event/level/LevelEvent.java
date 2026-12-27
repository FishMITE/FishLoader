package net.neoforged.neoforge.event.level;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class LevelEvent extends Event {
    private final World level;
    protected LevelEvent(World level) { this.level = level; }
    public World getLevel() { return level; }

    public static final class Load extends LevelEvent {
        public Load(World level) { super(level); }
    }

    public static final class Save extends LevelEvent {
        public Save(World level) { super(level); }
    }

    public static final class Unload extends LevelEvent {
        public Unload(World level) { super(level); }
    }
}
