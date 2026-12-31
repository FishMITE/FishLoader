package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import java.util.Optional;
import net.minecraft.world.item.ItemCooldowns;
import net.neoforged.neoforge.event.entity.living.ArmorHurtEvent;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import static net.minecraft.core.component.DataComponents.*;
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

    // A component supplies its own bypass rules. Skip R196's half-damage and tool wear branch.
    @ModifyExpressionValue(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/Damage;bypassesMundaneArmor()Z"))
    private boolean highway$componentBlock(boolean bypass, @Local(argsOnly=true) EntityLivingBase target,
                                            @Local(argsOnly=true) EntityDamageResult result) {
        var player = (EntityPlayer)target;
        var stack = player.getItemInUse();
        if (stack == null) return bypass;
        var profile = stack.get(BLOCKS_ATTACKS);
        if (profile == null) return bypass;
        if (!player.isBlocking()) return true;
        var hit = DamageDefense.CURRENT.get().container;
        var source = hit.getSource();
        float blocked = profile.blocked(player, source, amount);
        if (blocked <= 0) return true;
        var event = EVENT_BUS.post(new LivingShieldBlockEvent(player, hit, Optional.of(blocked), true));
        if (!event.getBlocked() || event.getBlockedDamage() <= 0 || player.getItemInUse() != stack
                || !player.isBlocking() || !profile.equals(stack.get(BLOCKS_ATTACKS))) return true;

        var weapon = source.getItemAttackedWith();
        var attack = source.isMelee() && weapon != null ? weapon.get(net.minecraft.core.component.DataComponents.WEAPON) : null;
        int disableTicks = attack == null ? 0 : Math.round(attack.disableBlockingForSeconds() * profile.disableCooldownScale() * 20);
        boolean disable = disableTicks > 0;
        int cost = event.shieldDamage() < 0 ? profile.wear(event.getBlockedDamage()) : event.shieldDamage();
        int before = stack.getItemDamage();
        var wear = cost == 0 ? null : stack.tryDamageItem(DamageSource.generic, cost, player);
        if (wear != null) result.applyHeldItemDamageResult(wear);
        boolean broken = wear != null && wear.itemWasDestroyed();
        event.setShieldDamage(Math.max(0, (broken ? stack.getMaxDamage() : stack.getItemDamage()) - before));
        hit.setBlockedDamage(event);
        amount = hit.getNewDamage();
        if (!profile.blockSound().isEmpty()) player.worldObj.playSoundAtEntity(player, profile.blockSound().get().value().location().toString(), 1, 1);
        if (disable && !broken) {
            ItemCooldowns.of(player).addCooldown(stack, disableTicks);
            if (!profile.disableSound().isEmpty()) player.worldObj.playSoundAtEntity(player, profile.disableSound().get().value().location().toString(), .8f, 1);
        }
        if (disable || broken || stack != player.getHeldItemStack()) EquipmentRules.interrupt(player, stack);
        return true;
    }

    @WrapOperation(method="applyTargetDefenseModifiers", at=@At(value="INVOKE", target="Lnet/minecraft/EntityPlayer;isBlocking()Z"))
    private boolean fish$block(EntityPlayer player, Operation<Boolean> original,
                               @Share("block") LocalRef<LivingShieldBlockEvent> shared) {
        if (!original.call(player)) return false;
        var stack = player.getHeldItemStack();
        float blocked = Math.max(0, amount - Math.max(1, amount / 2));
        var event = EVENT_BUS.post(new LivingShieldBlockEvent(player, DamageDefense.CURRENT.get().container,
                Optional.of(blocked), true));
        if (!event.getBlocked() || player.getHeldItemStack() != stack) return false;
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

    @Inject(method="applyTargetDefenseModifiers", at=@At(value="INVOKE",
            target="Lnet/minecraft/EntityLivingBase;tryDamageArmor(Lnet/minecraft/DamageSource;FLnet/minecraft/EntityDamageResult;)V"))
    private void highway$equipmentWear(EntityLivingBase target, EntityDamageResult result, CallbackInfoReturnable<Float> ci) {
        var source = DamageDefense.CURRENT.get().container.getSource();
        if (amount <= 0 || source.isUnblockable() || target.worldObj.isRemote
                || (target instanceof EntityPlayer player ? player.inCreativeMode() : !(target instanceof EntityLiving))) return;
        int wear = Math.max(1, (int)(amount / 4));
        for (int index = 1; index <= 4; index++) {
            var stack = target.getCurrentItemOrArmor(index);
            // InventoryPlayer distributes its own wear among native armor pieces.
            if (stack == null || target instanceof EntityPlayer && stack.getItem() instanceof ItemArmor
                    || !stack.isItemStackDamageable()) continue;
            var equipment = stack.get(EQUIPPABLE);
            if (equipment == null || equipment.slot().index() != index || !equipment.damageOnHurt()) continue;
            var event = EVENT_BUS.post(new ArmorHurtEvent(target, source, stack, index - 1, wear));
            if (event.isCanceled() || event.getNewDamage() == 0 || target.getCurrentItemOrArmor(index) != stack
                    || !equipment.equals(stack.get(EQUIPPABLE))) continue;
            var damage = stack.tryDamageItem(source, event.getNewDamage(), target);
            if (damage != null) result.applyArmorDamageResult(damage);
        }
    }
}
