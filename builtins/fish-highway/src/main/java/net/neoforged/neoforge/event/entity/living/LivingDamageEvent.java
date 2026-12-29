package net.neoforged.neoforge.event.entity.living;

import net.minecraft.DamageSource;
import net.minecraft.EntityLivingBase;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;

public abstract class LivingDamageEvent extends LivingEvent {
    protected LivingDamageEvent(EntityLivingBase entity) { super(entity); }

    /** After protection and before absorption. */
    public static final class Pre extends LivingDamageEvent {
        private final DamageContainer container;

        public Pre(EntityLivingBase entity, DamageContainer container) {
            super(entity);
            this.container = container;
        }
        public DamageContainer getContainer() { return container; }
        public DamageSource getSource() { return container.getSource(); }
        public float getOriginalDamage() { return container.getOriginalDamage(); }
        public float getNewDamage() { return container.getNewDamage(); }
        public void setNewDamage(float value) { container.setNewDamage(value); }
    }

    /** A snapshot taken after the health write, independent of subsequent changes to the container. */
    public static final class Post extends LivingDamageEvent {
        private final DamageSource source;
        private final float original, inflicted, health, blocked, shield;
        private final int invulnerabilityTicks;
        private final boolean sideEffects;
        private final float[] reductions;

        public Post(EntityLivingBase entity, DamageContainer container) {
            super(entity);
            source = container.getSource();
            original = container.getOriginalDamage();
            inflicted = container.getInflictedDamage();
            health = container.getNewDamage();
            blocked = container.getBlockedDamage();
            shield = container.getShieldDamage();
            invulnerabilityTicks = container.getPostAttackInvulnerabilityTicks();
            sideEffects = container.shouldCauseSideEffects();
            var types = Reduction.values();
            reductions = new float[types.length];
            for (var type : types) reductions[type.ordinal()] = container.getReduction(type);
        }
        public DamageSource getSource() { return source; }
        public float getOriginalDamage() { return original; }
        public float getInflictedDamage() { return inflicted; }
        public float getHealthDamage() { return health; }
        public float getBlockedDamage() { return blocked; }
        public float getShieldDamage() { return shield; }
        public int getPostAttackInvulnerabilityTicks() { return invulnerabilityTicks; }
        public boolean shouldCauseSideEffects() { return sideEffects; }
        public float getReduction(Reduction type) { return reductions[type.ordinal()]; }
    }
}
