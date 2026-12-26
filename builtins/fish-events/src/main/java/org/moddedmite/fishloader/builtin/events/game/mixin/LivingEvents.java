package org.moddedmite.fishloader.builtin.events.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.living.*;
import org.moddedmite.fishloader.builtin.events.game.DropCapture;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityLivingBase.class)
public abstract class LivingEvents {
    @ModifyVariable(method="heal(FLnet/minecraft/EnumEntityFX;)V", at=@At("HEAD"), argsOnly=true)
    private float fish$heal(float amount) {
        if (amount <= 0) return amount;
        var event = EVENT_BUS.post(new LivingHealEvent((EntityLivingBase)(Object)this, amount));
        return event.isCanceled() ? 0 : event.getAmount();
    }

    @ModifyVariable(method="knockBack(Lnet/minecraft/Entity;F)Z", at=@At("HEAD"), argsOnly=true)
    private float fish$knockback(float strength) {
        var event = EVENT_BUS.post(new LivingKnockBackEvent((EntityLivingBase)(Object)this, strength));
        return event.isCanceled() ? 0 : event.getStrength();
    }

    @Inject(method="attackEntityFrom", at=@At("HEAD"), cancellable=true)
    private void fish$incoming(Damage damage, CallbackInfoReturnable<EntityDamageResult> ci) {
        var self = (EntityLivingBase)(Object)this;
        var event = EVENT_BUS.post(new LivingIncomingDamageEvent(self, damage.getSource(), damage.getAmount()));
        if (event.isCanceled()) ci.setReturnValue(null);
        else if (event.getAmount() != damage.getAmount()) damage.setAmount(event.getAmount());
    }

    // MITE mutates Damage during defense calculations. Preserve the value for this invocation only.
    @Inject(method="attackEntityFromHelper", at=@At("HEAD"))
    private void fish$beforeDefense(Damage damage, EntityDamageResult result, CallbackInfoReturnable<EntityDamageResult> ci,
                                    @Share("fishBeforeDefense") LocalFloatRef before) {
        before.set(damage.getAmount());
    }

    // R196 local 5 is the final loss after absorption and the minimum-hit rule.
    @ModifyVariable(method="attackEntityFromHelper", index=5, at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityDamageResult;startTrackingHealth(F)V"))
    private float fish$finalDamage(float amount, Damage damage, EntityDamageResult result,
                                   @Share("fishBeforeDefense") LocalFloatRef before) {
        var self = (EntityLivingBase)(Object)this;
        var source = damage.getSource();
        float loss = EVENT_BUS.post(new LivingDamageEvent.Pre(self, source, before.get(), amount)).getNewDamage();
        if (self.getHealth() > 0 && loss >= self.getHealth()
                && EVENT_BUS.post(new LivingDeathEvent(self, source)).isCanceled())
            return Math.max(0, self.getHealth() - 1);
        return loss;
    }

    @Inject(method="attackEntityFromHelper", at=@At(value="INVOKE", shift=At.Shift.AFTER,
            target="Lnet/minecraft/EntityDamageResult;finishTrackingHealth(F)Lnet/minecraft/EntityDamageResult;"))
    private void fish$postDamage(Damage damage, EntityDamageResult result, CallbackInfoReturnable<EntityDamageResult> ci,
                                 @Share("fishBeforeDefense") LocalFloatRef before) {
        EVENT_BUS.post(new LivingDamageEvent.Post((EntityLivingBase)(Object)this, damage.getSource(),
                before.get(), result.getAmountOfHealthLost()));
    }

    // Wrap the virtual call so ServerPlayer and mod overrides participate even without super.onDeath.
    @WrapOperation(method="attackEntityFrom", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;onDeath(Lnet/minecraft/DamageSource;)V"))
    private void fish$drops(EntityLivingBase self, DamageSource source, Operation<Void> original) {
        if (self.worldObj.isRemote) original.call(self, source);
        else DropCapture.death(self, source, () -> original.call(self, source));
    }
}
