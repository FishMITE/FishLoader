package net.neoforged.neoforge.event.entity.living;

import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.extensions.ILivingEntityExtension;

public abstract class MobEffectEvent extends LivingEvent {
    private final MobEffectInstance effect;

    protected MobEffectEvent(EntityLivingBase entity, MobEffectInstance effect) {
        super(entity);
        this.effect = effect;
    }
    public MobEffectInstance getEffectInstance() { return effect; }

    public static class Applicable extends MobEffectEvent {
        public enum Result { APPLY, DEFAULT, DO_NOT_APPLY }
        private Result result = Result.DEFAULT;
        private final Entity source;
        public Applicable(EntityLivingBase entity, MobEffectInstance effect, Entity source) {
            super(entity, effect);
            this.source = source;
        }
        public void setResult(Result value) { result = java.util.Objects.requireNonNull(value); }
        public Result getResult() { return result; }
        public Entity getEffectSource() { return source; }
        public boolean getApplicationResult() {
            return result == Result.APPLY || result == Result.DEFAULT &&
                    ((ILivingEntityExtension)getEntity()).canBeAffected(getEffectInstance());
        }
    }

    public static class Added extends MobEffectEvent {
        private final MobEffectInstance old;
        private final Entity source;
        public Added(EntityLivingBase entity, MobEffectInstance old, MobEffectInstance effect, Entity source) {
            super(entity, effect);
            this.old = old;
            this.source = source;
        }
        public MobEffectInstance getOldEffectInstance() { return old; }
        public Entity getEffectSource() { return source; }
    }

    public static class Remove extends MobEffectEvent implements ICancellableEvent {
        private final Holder<MobEffect> type;
        public Remove(EntityLivingBase entity, Holder<MobEffect> type) {
            super(entity, ((ILivingEntityExtension)entity).getEffect(type));
            this.type = type;
        }
        public Remove(EntityLivingBase entity, MobEffectInstance effect) {
            super(entity, effect);
            this.type = effect.getEffect();
        }
        public Holder<MobEffect> getEffect() { return type; }
    }

    public static class Expired extends MobEffectEvent implements ICancellableEvent {
        public Expired(EntityLivingBase entity, MobEffectInstance effect) { super(entity, effect); }
    }
}
