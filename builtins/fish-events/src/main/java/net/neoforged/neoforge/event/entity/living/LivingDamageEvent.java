package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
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
        private float amount;
        public Pre(EntityLivingBase entity, DamageSource source, float original, float amount) {
            super(entity, source, original);
            this.amount = amount;
        }
        public float getNewDamage() { return amount; }
        public void setNewDamage(float value) {
            if (!Float.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid damage " + value);
            amount = value;
        }
    }

    public static final class Post extends LivingDamageEvent {
        private final float lost;
        public Post(EntityLivingBase entity, DamageSource source, float original, float lost) {
            super(entity, source, original);
            this.lost = lost;
        }
        public float getHealthDamage() { return lost; }
    }
}
