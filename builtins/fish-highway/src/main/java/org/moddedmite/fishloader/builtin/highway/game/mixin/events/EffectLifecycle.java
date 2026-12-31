package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.neoforged.neoforge.event.entity.living.*;

@Mixin(EntityLivingBase.class)
public abstract class EffectLifecycle {
    @Shadow protected EntityPlayer attackingPlayer;

    @Redirect(method="onDeathUpdate",at=@At(value="INVOKE",target="Lnet/minecraft/EntityLivingBase;getExperienceValue()I"))
    private int fish$experience(EntityLivingBase self) {
        int xp = EnchantmentHooks.mobExperience(attackingPlayer, self, self.getExperienceValue());
        var event = EVENT_BUS.post(new LivingExperienceDropEvent(self,attackingPlayer,xp,xp));
        return event.isCanceled() ? 0 : Math.max(0,event.getDroppedExperience());
    }

    @Redirect(method="addPotionEffect",at=@At(value="INVOKE",target="Lnet/minecraft/EntityLivingBase;isPotionApplicable(Lnet/minecraft/PotionEffect;)Z"))
    private boolean fish$allowed(EntityLivingBase self,PotionEffect effect) {
        if (self.worldObj.isRemote) return self.isPotionApplicable(effect);
        return switch (EVENT_BUS.post(new MobEffectEvent.Applicable(self,effect)).getResult()) {
            case DEFAULT -> self.isPotionApplicable(effect);
            case APPLY -> true;
            case DO_NOT_APPLY -> false;
        };
    }

    @WrapMethod(method="addPotionEffect")
    private void fish$add(PotionEffect effect,Operation<Void> original) {
        var self = (EntityLivingBase)(Object)this;
        if (self.worldObj.isRemote) { original.call(effect); return; }
        var current = self.getActivePotionEffect(effect.getPotionID());
        var before = current == null ? null : new PotionEffect(current);
        original.call(effect);
        var after = self.getActivePotionEffect(effect.getPotionID());
        if (after != null && !after.equals(before)) EVENT_BUS.post(new MobEffectEvent.Added(self,before,after));
    }

    @Inject(method="removePotionEffect",at=@At("HEAD"),cancellable=true)
    private void fish$remove(int id,CallbackInfo ci) {
        var self = (EntityLivingBase)(Object)this;
        var effect = self.getActivePotionEffect(id);
        if (!self.worldObj.isRemote && effect != null && EVENT_BUS.post(new MobEffectEvent.Remove(self,effect)).isCanceled())
            ci.cancel();
    }

    @WrapMethod(method="clearActivePotions")
    private void fish$clear(Operation<Void> original) {
        var self = (EntityLivingBase)(Object)this;
        if (self.worldObj.isRemote) { original.call(); return; }
        for (Object value : self.getActivePotionEffects().toArray())
            self.removePotionEffect(((PotionEffect)value).getPotionID());
    }

    @Redirect(method="updatePotionEffects",at=@At(value="INVOKE",target="Lnet/minecraft/PotionEffect;onUpdate(Lnet/minecraft/EntityLivingBase;)Z"))
    private boolean fish$expire(PotionEffect effect,EntityLivingBase self) {
        if (effect.onUpdate(self)) return true;
        if (self.worldObj.isRemote) return false;
        var event = EVENT_BUS.post(new MobEffectEvent.Expired(self,effect));
        if (!event.isCanceled()) return false;
        if (event.getExtension() > 0) effect.setDuration(event.getExtension());
        return true;
    }
}
