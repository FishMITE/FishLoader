package net.neoforged.neoforge.event.level;

import java.util.List;
import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class ExplosionEvent extends LevelEvent {
    private final Explosion explosion;
    protected ExplosionEvent(World level, Explosion explosion) {
        super(level);
        this.explosion = explosion;
    }
    public Explosion getExplosion() { return explosion; }

    public static final class Start extends ExplosionEvent implements ICancellableEvent {
        public Start(World level, Explosion explosion) { super(level, explosion); }
    }

    public static final class Detonate extends ExplosionEvent {
        private final List<Entity> entities;
        public Detonate(World level, Explosion explosion, List<Entity> entities) {
            super(level, explosion);
            this.entities = entities;
        }
        public List<Entity> getAffectedEntities() { return entities; }
        @SuppressWarnings("unchecked")
        public List<ChunkPosition> getAffectedBlocks() { return getExplosion().affectedBlockPositions; }
    }
}
