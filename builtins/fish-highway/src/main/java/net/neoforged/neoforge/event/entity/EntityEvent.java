package net.neoforged.neoforge.event.entity;

import java.util.Objects;
import net.minecraft.Entity;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.bus.api.*;

public abstract class EntityEvent extends Event {
    private final Entity entity;

    protected EntityEvent(Entity entity) {
        this.entity = entity;
    }

    public Entity getEntity() { return entity; }

    /** Base entity construction has finished. Subclass fields may still be uninitialized. */
    public static final class EntityConstructing extends EntityEvent {
        public EntityConstructing(Entity entity) { super(entity); }
    }

    public static final class EnteringSection extends EntityEvent {
        private final long from, to;
        public EnteringSection(Entity entity, long from, long to) {
            super(entity);
            this.from = from;
            this.to = to;
        }
        public long getPackedOldPos() { return from; }
        public long getPackedNewPos() { return to; }
        public SectionPos getOldPos() { return SectionPos.of(from); }
        public SectionPos getNewPos() { return SectionPos.of(to); }
        public boolean didChunkChange() { return (from >> 20) != (to >> 20); }
    }

    public static final class Size extends EntityEvent {
        private final Pose pose;
        private final EntityDimensions oldSize;
        private EntityDimensions newSize;

        public Size(Entity entity, Pose pose, EntityDimensions size) { this(entity, pose, size, size); }
        public Size(Entity entity, Pose pose, EntityDimensions oldSize, EntityDimensions newSize) {
            super(entity);
            this.pose = pose;
            this.oldSize = oldSize;
            this.newSize = newSize;
        }
        public Pose getPose() { return pose; }
        public EntityDimensions getOldSize() { return oldSize; }
        public EntityDimensions getNewSize() { return newSize; }
        public void setNewSize(EntityDimensions value) { newSize = Objects.requireNonNull(value); }
    }
}
