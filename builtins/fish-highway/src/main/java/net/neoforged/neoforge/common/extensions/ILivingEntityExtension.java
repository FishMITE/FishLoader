package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.entity.ai.Brain;
import java.util.*;

public interface ILivingEntityExtension {
    default MobEffectInstance getEffect(Holder<MobEffect> effect) {
        return (MobEffectInstance) self().getActivePotionEffect(BuiltInRegistries.MOB_EFFECT.getId(effect.value()));
    }
    default boolean hasEffect(Holder<MobEffect> effect) { return getEffect(effect) != null; }
    @SuppressWarnings("unchecked")
    default Collection<MobEffectInstance> getActiveEffects() { return self().getActivePotionEffects(); }
    default boolean canBeAffected(MobEffectInstance instance) {
        return self().isPotionApplicable(instance) && instance.getEffect().value().canAffectEntity(instance, self());
    }
    default boolean addEffect(MobEffectInstance instance) { return addEffect(instance, null); }
    boolean addEffect(MobEffectInstance instance, Entity source);
    default float getEffectBlendFactor(Holder<MobEffect> effect, float partialTicks) {
        var instance = getEffect(effect);
        return instance == null ? 0 : instance.getBlendFactor(self(), partialTicks);
    }
    void forceAddEffect(MobEffectInstance instance, Entity source);
    MobEffectInstance removeEffectNoUpdate(Holder<MobEffect> effect);
    boolean removeEffect(Holder<MobEffect> effect);
    boolean removeAllEffects();

    /** Query without constructing a brain. */
    default java.util.Optional<Brain<?>> getBrainIfPresent() { return java.util.Optional.empty(); }

    /** Only mobs implementing Brain.Owner participate in the brain lifecycle. */
    default Brain<?> getBrain() {
        throw new IllegalStateException("Entity has no Brain.Owner");
    }

    default AttributeInstance getAttribute(Holder<Attribute> key) {
        return ((EntityLivingBase)this).getEntityAttribute(key.value());
    }
    private AttributeInstance requireAttribute(Holder<Attribute> key) {
        return Objects.requireNonNull(getAttribute(key), () -> "Missing " + key + " on " + getClass());
    }
    default double getAttributeValue(Holder<Attribute> key) { return requireAttribute(key).getAttributeValue(); }
    default double getAttributeBaseValue(Holder<Attribute> key) { return requireAttribute(key).getBaseValue(); }
    default ItemStack getItemBySlot(EquipmentSlot slot) { return ((EntityLivingBase)this).getCurrentItemOrArmor(slot.index()); }

    default EntityLivingBase self() { return (EntityLivingBase)this; }
    default boolean canBreatheUnderFluid(net.minecraft.world.level.material.Fluid fluid) {
        return Fluids.WATER.isSame(fluid) ? self().canBreatheUnderwater() : !fluid.settings.drowns();
    }
    record FluidMovement(Fluid fluid, FluidState state, net.minecraft.core.BlockPos position,
                         double depth, FluidState.Flow flow, float strafe, float forward, double gravity) {}

    /** Return true after handling displacement. Return false without moving to use default physics. */
    default boolean moveInFluid(FluidMovement movement) { return false; }
    default void onDamageTaken(net.neoforged.neoforge.common.damagesource.DamageContainer damage) {}

    default void goDownInLiquid(Fluid fluid) { self().motionY -= 0.04; }

    default void jumpInLiquid(List<Holder<Fluid>> fluids, double x, double y, double z) {
        var entity = self();
        entity.motionX += x;
        entity.motionY += y;
        entity.motionZ += z;
    }
}
