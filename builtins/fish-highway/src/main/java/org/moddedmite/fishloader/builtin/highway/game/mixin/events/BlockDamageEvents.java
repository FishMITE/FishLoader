package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import java.util.Optional;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.*;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.DamageDefense;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Damage.class)
abstract class BlockDamageEvents {
    @Shadow private float amount;

    @WrapOperation(method="applyTargetDefenseModifiers", at=@At(value="INVOKE", target="Lnet/minecraft/EntityPlayer;isBlocking()Z"))
    private boolean fish$block(EntityPlayer player, Operation<Boolean> original,
                               @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        if (!original.call(player)) return false;
        var stack = player.getHeldItemStack();
        float blocked = Math.max(0, amount - Math.max(1, amount / 2));
        var profile = stack.get(net.minecraft.core.component.DataComponents.BLOCKS_ATTACKS);
        if (profile != null) {
            blocked = profile.blocked(player, DamageDefense.CURRENT.get().container.getSource(), amount);
            if (blocked <= 0) return false;
        }
        var event = EVENT_BUS.post(new LivingShieldBlockEvent(player, DamageDefense.CURRENT.get().container,
                Optional.of(blocked), true));
        if (!event.getBlocked() || player.getHeldItemStack() != stack) return false;
        if (profile != null) {
            if (event.shieldDamage() < 0) event.setShieldDamage(profile.wear(event.getBlockedDamage()));
            if (!player.worldObj.isRemote && event.getBlockedDamage() > 0) {
                if (!profile.blockSound().isEmpty()) player.worldObj.playSoundAtEntity(player, profile.blockSound(), 1, 1);
                if (!(stack.getItem() instanceof ItemTool) && event.shieldDamage() > 0)
                    stack.tryDamageItem(DamageSource.generic, event.shieldDamage(), player);
                if (profile.disableTicks() > 0 && event.getDamageSource().getResponsibleEntity() instanceof EntityLivingBase attacker
                        && attacker.getHeldItem() instanceof ItemAxe) {
                    net.minecraft.world.item.ItemCooldowns.of(player).addCooldown(stack, profile.disableTicks());
                    player.clearItemInUse();
                }
            }
        }
        shared.set(event);
        return true;
    }

    @Inject(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityPlayer;getHeldItemStack()Lnet/minecraft/ItemStack;"))
    private void fish$blocked(CallbackInfoReturnable<Float> ci, @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        var event = shared.get();
        amount = event.getDamageContainer().getNewDamage() - event.getBlockedDamage();
    }

    @WrapOperation(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;tryDamageItem(Lnet/minecraft/DamageSource;ILnet/minecraft/EntityLivingBase;)Lnet/minecraft/ItemDamageResult;"))
    private ItemDamageResult fish$wear(ItemStack stack, DamageSource source, int wear, EntityLivingBase player,
                                      Operation<ItemDamageResult> original, @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        var event = shared.get();
        int cost = event.shieldDamage() < 0 ? wear : event.shieldDamage();
        int before = stack.getItemDamage();
        var result = cost == 0 ? null : original.call(stack, source, cost, player);
        event.setShieldDamage(result != null && result.itemWasDestroyed()
                ? Math.max(0, stack.getMaxDamage() - before) : Math.max(0, stack.getItemDamage() - before));
        return result;
    }

    @Inject(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;getTotalProtection(Lnet/minecraft/DamageSource;)F"), cancellable=true)
    private void fish$fullBlock(CallbackInfoReturnable<Float> ci, @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        var event = shared.get();
        if (event != null) event.getDamageContainer().setBlockedDamage(event);
        if (amount == 0) ci.setReturnValue(0F);
    }

    @ModifyExpressionValue(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;getProtectionFromArmor(Lnet/minecraft/DamageSource;Z)F"))
    private float fish$mundane(float armor) {
        DamageDefense.CURRENT.get().armor = armor;
        return armor;
    }

    @ModifyExpressionValue(method="applyTargetDefenseModifiers", at=@At(value="INVOKE", ordinal=0,
            target="Ljava/lang/Math;max(FF)F"))
    private float fish$protection(float effective, @Local(index=3) float total) {
        return DamageDefense.CURRENT.get().apply(total, effective);
    }
}
