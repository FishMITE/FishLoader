package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

public abstract class LivingDamageEvent extends LivingEvent {
    private final DamageSource source;
    private final float originalDamage;

    protected LivingDamageEvent(EntityLivingBase entity, DamageSource source, float originalDamage) {
        super(entity);
        this.source = source;
        this.originalDamage = originalDamage;
    }

    public DamageSource getSource() { return source; }

    public float getOriginalDamage() { return originalDamage; }

    public static final class Pre extends LivingDamageEvent {
        private final DamageContainer container;
        public Pre(EntityLivingBase entity, DamageSource source, float original, float amount) {
            this(entity, original, new DamageContainer(source, original));
            setNewDamage(amount);
        }
        public Pre(EntityLivingBase entity, float original, DamageContainer container) {
            super(entity, container.getSource(), original);
            this.container = container;
        }
        public DamageContainer getContainer() { return container; }
        public float getNewDamage() { return container.getNewDamage(); }
        public void setNewDamage(float value) { container.setNewDamage(value); }
    }

    public static final class Post extends LivingDamageEvent {
        private final DamageContainer container;
        public Post(EntityLivingBase entity, DamageSource source, float original, float lost) {
            super(entity, source, original);
            var tracker = new DamageContainer.Tracker(source, original);
            tracker.finish(lost);
            tracker.close();
            container = tracker.view();
        }
        public Post(EntityLivingBase entity, float original, DamageContainer.Tracker tracker) {
            super(entity, tracker.view().getSource(), original);
            container = tracker.view();
        }
        public DamageContainer getContainer() { return container; }
        public float getHealthDamage() { return container.getHealthDamage(); }
    }
}
