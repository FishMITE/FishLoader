package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.event.entity.living.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.*;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Damage.class)
abstract class BlockDamageEvents {
    @Shadow private float amount;
    @WrapOperation(method="applyTargetDefenseModifiers", at=@At(value="INVOKE", target="Lnet/minecraft/EntityPlayer;isBlocking()Z"))
    private boolean fish$block(EntityPlayer player, Operation<Boolean> original,
                               @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        if (!original.call(player)) return false;
        var stack = player.getHeldItemStack();
        var event = EVENT_BUS.post(new LivingShieldBlockEvent(player, ((Damage)(Object)this).getSource(), amount));
        shared.set(event);
        return event.getBlocked() && player.getHeldItemStack() == stack;
    }

    @Inject(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;getHeldItemStack()Lnet/minecraft/ItemStack;"))
    private void fish$blocked(CallbackInfoReturnable<Float> ci, @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        amount = shared.get().remaining();
    }

    @WrapOperation(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;tryDamageItem(Lnet/minecraft/DamageSource;ILnet/minecraft/EntityLivingBase;)Lnet/minecraft/ItemDamageResult;"))
    private ItemDamageResult fish$wear(ItemStack stack, DamageSource source, int wear, EntityLivingBase player,
                                      Operation<ItemDamageResult> original, @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        int cost = shared.get().shieldDamage(wear);
        return cost == 0 ? null : original.call(stack, source, cost, player);
    }

    @Inject(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;getTotalProtection(Lnet/minecraft/DamageSource;)F"), cancellable=true)
    private void fish$fullBlock(CallbackInfoReturnable<Float> ci) {
        if (amount == 0) ci.setReturnValue(0F);
    }
}
