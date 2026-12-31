package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.item.component.DeathProtection;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.KnockbackHooks;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.*;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.BrainAccess;
import org.moddedmite.fishloader.builtin.highway.game.events.DamageDefense;
import org.moddedmite.fishloader.builtin.highway.game.events.DropCapture;
import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction.*;

@Mixin(EntityLivingBase.class)
public abstract class LivingEvents {
    @ModifyVariable(method="heal(FLnet/minecraft/EnumEntityFX;)V", at=@At("HEAD"), argsOnly=true)
    private float fish$heal(float amount) {
        if (amount <= 0) return amount;
        var event = EVENT_BUS.post(new LivingHealEvent((EntityLivingBase)(Object)this, amount));
        return event.isCanceled() ? 0 : event.getAmount();
    }

    @Unique private boolean fish$knockbackDenied;

    // The short overload picks a direction and updates the hurt yaw before delegating.
    @WrapMethod(method="knockBack(Lnet/minecraft/Entity;F)Z")
    private boolean fish$attempt(Entity attacker, float strength, Operation<Boolean> original) {
        var self = (EntityLivingBase)(Object)this;
        float yaw = self.attackedAtYaw;
        boolean previous = fish$knockbackDenied;
        fish$knockbackDenied = false;
        try {
            boolean result = original.call(attacker, strength);
            if (fish$knockbackDenied) self.attackedAtYaw = yaw;
            return result && !fish$knockbackDenied;
        } finally {
            fish$knockbackDenied = previous;
        }
    }

    @WrapMethod(method="knockBack(Lnet/minecraft/Entity;FDD)V")
    private void fish$knockback(Entity attacker, float strength, double x, double z, Operation<Void> original) {
        var self = (EntityLivingBase)(Object)this;
        var event = KnockbackHooks.resolve(self, strength, x, z);
        if (event == null) {
            fish$knockbackDenied = true;
            return;
        }
        double dx = event.getRatioX(), dz = event.getRatioZ();
        double length = Math.hypot(dx, dz);
        if (dx != x || dz != z) self.attackedAtYaw = (float)Math.toDegrees(Math.atan2(dz, dx)) - self.rotationYaw;
        // Native normalization narrows the length to a float.
        if (length < Float.MIN_NORMAL || length > Float.MAX_VALUE) {
            dx /= length;
            dz /= length;
        }
        original.call(attacker, event.getStrength(), dx, dz);
    }

    @Unique private DamageContainer fish$hit;

    @WrapMethod(method="attackEntityFrom")
    private EntityDamageResult fish$incoming(Damage damage, Operation<EntityDamageResult> original) {
        var self = (EntityLivingBase)(Object)this;
        var previous = fish$hit;
        try {
            var result = original.call(damage);
            if (result != null && result.entityLostHealth() && self instanceof EntityLiving mob
                    && mob instanceof net.minecraft.world.entity.ai.Brain.Owner<?> && mob.worldObj instanceof WorldServer level)
                ((BrainAccess) mob).highway$brainRuntime().hit(level, damage.getSource());
            return result;
        } finally {
            fish$hit = previous;
        }
    }

    // The base entity, death and fire-immunity checks have all succeeded.
    @Inject(method="attackEntityFrom", at=@At(value="INVOKE", target="Lnet/minecraft/Damage;isAnvil()Z"), cancellable=true)
    private void fish$admit(Damage damage, CallbackInfoReturnable<EntityDamageResult> ci) {
        var self = (EntityLivingBase)(Object)this;
        var hit = fish$hit = new DamageContainer(damage.getSource(), damage.getAmount());
        hit.setPostAttackInvulnerabilityTicks(self.maxHurtResistantTime);
        if (EVENT_BUS.post(new LivingIncomingDamageEvent(self, hit)).isCanceled()) {
            ci.setReturnValue(null);
            return;
        }
        damage.setAmount(hit.getNewDamage());
        if (!self.worldObj.isRemote) EnchantmentHooks.beforeHit(self, damage);
    }

    @Inject(method="attackEntityFromHelper", at=@At("HEAD"))
    private void fish$prepare(Damage damage, EntityDamageResult result, CallbackInfoReturnable<EntityDamageResult> ci) {
        var self = (EntityLivingBase)(Object)this;
        fish$hit.setNewDamage(damage.getAmount());
        if (self.hurtResistantTime > self.maxHurtResistantTime / 2) {
            fish$hit.setShouldCauseSideEffects(false);
            fish$hit.setPostAttackInvulnerabilityTicks(self.hurtResistantTime);
        }
    }

    @WrapOperation(method="attackEntityFromHelper", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;knockBack(Lnet/minecraft/Entity;F)Z"))
    private boolean fish$impulse(EntityLivingBase target, Entity attacker, float strength, Operation<Boolean> original) {
        return fish$hit.shouldCauseSideEffects() && original.call(target, attacker, strength);
    }

    @ModifyVariable(method="attackEntityFrom", index=3, at=@At("LOAD"))
    private boolean fish$effects(boolean fullHit) { return fullHit && fish$hit.shouldCauseSideEffects(); }

    @ModifyExpressionValue(method="attackEntityFromHelper", at=@At(value="FIELD", ordinal=1,
            target="Lnet/minecraft/EntityLivingBase;maxHurtResistantTime:I", opcode=Opcodes.GETFIELD))
    private int fish$cooldown(int vanilla) { return fish$hit.getPostAttackInvulnerabilityTicks(); }

    // The first read decides whether this hit qualifies. Only modify the subtraction on a stronger hit.
    @ModifyExpressionValue(method="attackEntityFromHelper", at=@At(value="FIELD", ordinal=1,
            target="Lnet/minecraft/EntityLivingBase;lastDamage:F", opcode=Opcodes.GETFIELD))
    private float fish$resistance(float previous) {
        fish$hit.setReduction(INVULNERABILITY, previous);
        return fish$hit.getReduction(INVULNERABILITY);
    }

    @ModifyExpressionValue(method="getProtection", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;getNaturalDefense(Lnet/minecraft/DamageSource;)F"))
    private float fish$innate(float value) {
        if (DamageDefense.CURRENT.isBound() && DamageDefense.CURRENT.get().target == (Object)this)
            DamageDefense.CURRENT.get().innate = value;
        return value;
    }

    @ModifyExpressionValue(method="getProtection", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;getProtectionFromArmor(Lnet/minecraft/DamageSource;Z)F"))
    private float fish$armor(float value) {
        if (DamageDefense.CURRENT.isBound() && DamageDefense.CURRENT.get().target == (Object)this)
            DamageDefense.CURRENT.get().enchantedArmor = value;
        return value;
    }

    @WrapOperation(method="attackEntityFromHelper", at=@At(value="INVOKE",
            target="Lnet/minecraft/Damage;applyTargetDefenseModifiers(Lnet/minecraft/EntityLivingBase;Lnet/minecraft/EntityDamageResult;)F"))
    private float fish$defense(Damage damage, EntityLivingBase target, EntityDamageResult result, Operation<Float> original) {
        var hit = fish$hit;
        hit.setNewDamage(damage.getAmount());
        float after = ScopedValue.where(DamageDefense.CURRENT, new DamageDefense(target, hit))
                .call(() -> original.call(damage, target, result));
        hit.setNewDamage(after);
        int ticks = hit.getPostAttackInvulnerabilityTicks();
        EVENT_BUS.post(new LivingDamageEvent.Pre(target, hit));
        if (ticks != hit.getPostAttackInvulnerabilityTicks()) target.hurtResistantTime = hit.getPostAttackInvulnerabilityTicks();
        hit.captureInflictedDamage();
        return hit.getInflictedDamage();
    }

    @ModifyExpressionValue(method="attackEntityFromHelper", at=@At(value="INVOKE", target="Ljava/lang/Math;max(FF)F"))
    private float fish$absorb(float remaining) {
        fish$hit.setReduction(ABSORPTION, fish$hit.getInflictedDamage() - remaining);
        return fish$hit.getNewDamage();
    }

    // R196 subtracts health loss from non-player absorption a second time. The first
    // write already consumed the modified absorption amount for every living entity.
    @WrapWithCondition(method="attackEntityFromHelper", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/EntityLivingBase;setAbsorptionAmount(F)V"))
    private boolean fish$skipSecondDrain(EntityLivingBase target, float value) { return false; }

    @ModifyVariable(method="attackEntityFromHelper", index=5, at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityDamageResult;startTrackingHealth(F)V"))
    private float fish$finalDamage(float vanilla, @Share("highwayProtection") LocalRef<DeathProtection> protection) {
        var self = (EntityLivingBase)(Object)this;
        // A fully absorbed hit and fractional Pre overrides must survive R196's one-point floor.
        float loss = fish$hit.getNewDamage();
        if (self.getHealth() > 0 && loss >= self.getHealth()) {
            protection.set(DeathProtection.consume(self, fish$hit.getSource()));
            if (protection.get() != null || EVENT_BUS.post(new LivingDeathEvent(self, fish$hit.getSource())).isCanceled())
                return Math.max(0, self.getHealth() - 1);
        }
        return loss;
    }

    @Inject(method="attackEntityFromHelper", at=@At(value="INVOKE", shift=At.Shift.AFTER,
            target="Lnet/minecraft/EntityDamageResult;finishTrackingHealth(F)Lnet/minecraft/EntityDamageResult;"))
    private void fish$postDamage(Damage damage, EntityDamageResult result, CallbackInfoReturnable<EntityDamageResult> ci, @Share("highwayProtection") LocalRef<DeathProtection> protection) {
        var self = (EntityLivingBase)(Object)this;
        if (protection.get() != null) {
            self.setHealth(1);
            for (var effect : protection.get().deathEffects()) effect.apply(self);
        }
        fish$hit.setNewDamage(result.getAmountOfHealthLost());
        var post = new LivingDamageEvent.Post(self, fish$hit);
        if (result.entityLostHealth()) ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)self).onDamageTaken(fish$hit);
        if (self.worldObj instanceof WorldServer level && result.entityLostHealth()) {
            for (var effect : java.util.List.copyOf(((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)self).getActiveEffects()))
                effect.onMobHurt(level, self, damage.getSource(), result.getAmountOfHealthLost());
            EnchantmentHooks.afterHit(self, damage);
        }
        EVENT_BUS.post(post);
    }

    @WrapOperation(method="attackEntityFrom", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;onDeath(Lnet/minecraft/DamageSource;)V"))
    private void fish$drops(EntityLivingBase self, DamageSource source, Operation<Void> original) {
        if (self.worldObj.isRemote) original.call(self, source);
        else DropCapture.death(self, source, () -> original.call(self, source));
    }

    @Inject(method = "jump", at = @At("RETURN"))
    private void fish$jump(CallbackInfo ci) {
        EVENT_BUS.post(new LivingEvent.LivingJumpEvent((EntityLivingBase)(Object)this));
    }

    @Inject(method="swingArm", at=@At("HEAD"), cancellable=true)
    private void highway$swing(CallbackInfo ci) {
        var entity = (EntityLivingBase)(Object)this;
        var held = entity.getHeldItemStack();
        if (held != null && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)held)
                .onEntitySwing(entity, net.minecraft.world.InteractionHand.MAIN_HAND)) ci.cancel();
    }
}
