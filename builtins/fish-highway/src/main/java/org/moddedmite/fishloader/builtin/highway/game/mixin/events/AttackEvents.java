package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.KnockbackHooks;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityPlayer.class)
public abstract class AttackEvents {
    @Unique private Float fish$multiplier;

    @WrapOperation(method="attackTargetEntityWithCurrentItem", at=@At(value="INVOKE", target="Lnet/minecraft/Entity;addVelocity(DDD)V"))
    private void fish$bonus(Entity target, double x, double y, double z, Operation<Void> original) {
        KnockbackHooks.bonus(target, x, y, z, original);
    }


    @WrapOperation(method="attackTargetEntityWithCurrentItem", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;willDeliverCriticalStrike()Z"))
    private boolean fish$critical(EntityPlayer player, Operation<Boolean> original, Entity target,
                                  @Share("crit") LocalFloatRef multiplier) {
        var event = EVENT_BUS.post(new CriticalHitEvent(player, target, original.call(player)));
        multiplier.set(event.getDamageMultiplier());
        return event.isCriticalHit();
    }

    @WrapOperation(method="attackTargetEntityWithCurrentItem", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;calcRawMeleeDamageVs(Lnet/minecraft/Entity;ZZ)F"))
    private float fish$calculate(EntityPlayer player, Entity target, boolean critical, boolean liquid,
                                 Operation<Float> original, @Share("crit") LocalFloatRef multiplier) {
        var previous = fish$multiplier;
        fish$multiplier = multiplier.get();
        try { return original.call(player, target, critical, liquid); }
        finally { fish$multiplier = previous; }
    }

    @ModifyConstant(method="calcRawMeleeDamageVs(Lnet/minecraft/Entity;ZZ)F", constant=@Constant(floatValue=1.5F))
    private float fish$rate(float vanilla) { return fish$multiplier == null ? vanilla : fish$multiplier; }

    @Inject(method="attackTargetEntityWithCurrentItem", at=@At("HEAD"), cancellable=true)
    private void fish$attack(Entity target, CallbackInfo ci) {
        var player = (EntityPlayer)(Object)this;
        if (EVENT_BUS.post(new AttackEntityEvent(player, target)).isCanceled()) {
            ci.cancel();
            return;
        }
        var held = player.getHeldItemStack();
        if (held != null && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)held)
                .onLeftClickEntity(player, target)) ci.cancel();
    }
}
