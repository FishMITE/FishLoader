package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.EntityEvent;

public abstract class LivingEvent extends EntityEvent {

    protected LivingEvent(EntityLivingBase entity) {
        super(entity);
    }

    @Override public EntityLivingBase getEntity() { return (EntityLivingBase) super.getEntity(); }

    public static final class LivingJumpEvent extends LivingEvent {
        public LivingJumpEvent(EntityLivingBase entity) { super(entity); }
    }

    public static final class LivingVisibilityEvent extends LivingEvent {
        private final Entity lookingEntity;
        private double modifier;

        public LivingVisibilityEvent(EntityLivingBase target, Entity lookingEntity, double originalMultiplier) {
            super(target);
            this.lookingEntity = lookingEntity;
            this.modifier = originalMultiplier;
        }
        public Entity getLookingEntity() { return lookingEntity; }
        public double getVisibilityModifier() { return modifier; }
        public void modifyVisibility(double factor) { modifier *= factor; }
    }
}
