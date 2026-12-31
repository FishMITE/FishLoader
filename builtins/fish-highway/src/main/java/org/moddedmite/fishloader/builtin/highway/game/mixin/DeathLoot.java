package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.world.level.gameevent.GameEvent;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootingContext;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(EntityLivingBase.class)
public abstract class DeathLoot {
    @Inject(method="attackEntityFromHelper",at=@At("RETURN"))
    private void fish$hurt(Damage damage,EntityDamageResult result,CallbackInfoReturnable<EntityDamageResult> ci) {
        if (ci.getReturnValue() != null && ci.getReturnValue().getAmountOfHealthLost() > 0)
            GameEvent.ENTITY_DAMAGE.emit((EntityLivingBase)(Object)this);
    }

    @WrapOperation(method="onDeath",at=@At(value="INVOKE",target="Lnet/minecraft/EntityLivingBase;dropEquipment(ZI)V"))
    private void fish$equipment(EntityLivingBase self, boolean hit, int looting, Operation<Void> call, DamageSource source) {
        ScopedValue.where(EnchantmentHooks.KILLING_BLOW, source).run(() -> call.call(self, hit, looting));
    }

    @Inject(method="onDeath",at=@At("RETURN"))
    private void fish$died(DamageSource source,CallbackInfo ci) {
        GameEvent.ENTITY_DIE.emit((EntityLivingBase)(Object)this);
    }

    @WrapOperation(method="onDeath",at=@At(value="INVOKE",target="Lnet/minecraft/EntityLivingBase;dropFewItems(ZLnet/minecraft/DamageSource;)V"))
    private void fish$loot(EntityLivingBase self,boolean hit,DamageSource source,Operation<Void> call) {
        LootingContext.run(new LootingContext(self,source),() -> call.call(self,hit,source));
    }
}
