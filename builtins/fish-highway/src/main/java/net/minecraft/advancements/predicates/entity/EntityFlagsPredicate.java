package net.minecraft.advancements.predicates.entity;

import net.minecraft.advancements.predicates.*;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;

/** Full 26.4 EntityFlagsPredicate. */
public record EntityFlagsPredicate(
        Optional<Boolean> isOnGround,
        Optional<Boolean> isOnFire,
        Optional<Boolean> isCrouching,
        Optional<Boolean> isSprinting,
        Optional<Boolean> isSwimming,
        Optional<Boolean> isFlying,
        Optional<Boolean> isBaby,
        Optional<Boolean> isInWater,
        Optional<Boolean> isFallFlying
) {
    public static final Codec<EntityFlagsPredicate> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.BOOL.optionalFieldOf("is_on_ground").forGetter(EntityFlagsPredicate::isOnGround),
            Codec.BOOL.optionalFieldOf("is_on_fire").forGetter(EntityFlagsPredicate::isOnFire),
            Codec.BOOL.optionalFieldOf("is_sneaking").forGetter(EntityFlagsPredicate::isCrouching),
            Codec.BOOL.optionalFieldOf("is_sprinting").forGetter(EntityFlagsPredicate::isSprinting),
            Codec.BOOL.optionalFieldOf("is_swimming").forGetter(EntityFlagsPredicate::isSwimming),
            Codec.BOOL.optionalFieldOf("is_flying").forGetter(EntityFlagsPredicate::isFlying),
            Codec.BOOL.optionalFieldOf("is_baby").forGetter(EntityFlagsPredicate::isBaby),
            Codec.BOOL.optionalFieldOf("is_in_water").forGetter(EntityFlagsPredicate::isInWater),
            Codec.BOOL.optionalFieldOf("is_fall_flying").forGetter(EntityFlagsPredicate::isFallFlying)
    ).apply(i, EntityFlagsPredicate::new));

    public boolean matches(Entity entity) {
        return entity != null && Runtime.matches(this, entity);
    }

    private static final class Runtime {
        static boolean matches(EntityFlagsPredicate p, Entity entity) {
            if (p.isOnGround.isPresent() && entity.onGround != p.isOnGround.get()) return false;
            if (p.isOnFire.isPresent() && entity.isBurning() != p.isOnFire.get()) return false;
            if (p.isCrouching.isPresent() && entity.isSneaking() != p.isCrouching.get()) return false;
            if (p.isSprinting.isPresent() && entity.isSprinting() != p.isSprinting.get()) return false;
            if (p.isInWater.isPresent() && entity.isInWater() != p.isInWater.get()) return false;
            if (p.isSwimming.isPresent() && (entity.isInWater() && entity.isSprinting()) != p.isSwimming.get()) return false;
            if (p.isFlying.isPresent() && p.isFlying.get()) return false;
            if (p.isFallFlying.isPresent() && p.isFallFlying.get()) return false;
            if (p.isBaby.isPresent() && entity instanceof EntityLivingBase living && living.isChild() != p.isBaby.get()) return false;
            return true;
        }
    }

    public static Builder flags() { return new Builder(); }
    public static final class Builder {
        private Optional<Boolean> isOnGround = Optional.empty();
        private Optional<Boolean> isOnFire = Optional.empty();
        private Optional<Boolean> isCrouching = Optional.empty();
        private Optional<Boolean> isSprinting = Optional.empty();
        private Optional<Boolean> isSwimming = Optional.empty();
        private Optional<Boolean> isFlying = Optional.empty();
        private Optional<Boolean> isBaby = Optional.empty();
        private Optional<Boolean> isInWater = Optional.empty();
        private Optional<Boolean> isFallFlying = Optional.empty();

        public Builder setOnGround(Boolean v) { isOnGround = Optional.of(v); return this; }
        public Builder setOnFire(Boolean v) { isOnFire = Optional.of(v); return this; }
        public Builder setCrouching(Boolean v) { isCrouching = Optional.of(v); return this; }
        public Builder setSprinting(Boolean v) { isSprinting = Optional.of(v); return this; }
        public Builder setSwimming(Boolean v) { isSwimming = Optional.of(v); return this; }
        public Builder setFlying(Boolean v) { isFlying = Optional.of(v); return this; }
        public Builder setIsBaby(Boolean v) { isBaby = Optional.of(v); return this; }
        public Builder setInWater(Boolean v) { isInWater = Optional.of(v); return this; }
        public Builder setFallFlying(Boolean v) { isFallFlying = Optional.of(v); return this; }
        public EntityFlagsPredicate build() {
            return new EntityFlagsPredicate(isOnGround, isOnFire, isCrouching, isSprinting, isSwimming, isFlying, isBaby, isInWater, isFallFlying);
        }
    }
}
