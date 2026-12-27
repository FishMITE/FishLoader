package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class MobEffectEvent extends Event {
    private final EntityLivingBase entity;
    private final PotionEffect effect;

    protected MobEffectEvent(EntityLivingBase entity, PotionEffect effect) {
        this.entity = entity;
        this.effect = new PotionEffect(effect);
    }
    public EntityLivingBase getEntity() { return entity; }
    public PotionEffect getEffectInstance() { return effect; }

    public static final class Applicable extends MobEffectEvent {
        public enum Result { DEFAULT, APPLY, DO_NOT_APPLY }
        private Result result = Result.DEFAULT;
        public Applicable(EntityLivingBase entity, PotionEffect effect) { super(entity,effect); }
        public void setResult(Result value) { result = java.util.Objects.requireNonNull(value); }
        public Result getResult() { return result; }
    }
    public static final class Added extends MobEffectEvent {
        private final PotionEffect old;
        public Added(EntityLivingBase entity, PotionEffect old, PotionEffect effect) {
            super(entity,effect);
            this.old = old;
        }
        public PotionEffect getOldEffectInstance() { return old; }
    }
    public static final class Remove extends MobEffectEvent implements ICancellableEvent {
        public Remove(EntityLivingBase entity, PotionEffect effect) { super(entity,effect); }
    }
    public static final class Expired extends MobEffectEvent implements ICancellableEvent {
        private int extension;
        public Expired(EntityLivingBase entity, PotionEffect effect) { super(entity,effect); }
        public int getExtension() { return extension; }
        public void setExtension(int ticks) { extension = Math.max(0,ticks); }
    }
}
