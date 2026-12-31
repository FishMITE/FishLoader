package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import static net.minecraft.world.item.enchantment.EnchantmentEffectComponents.ITEM_DAMAGE;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemStack.class)
public abstract class DestroyItem implements org.moddedmite.fishloader.builtin.highway.game.item.StackDamage {
    @Shadow private int damage;
    public int highway$damage() { return damage; }
    public void highway$damage(int value) { damage = value; }

    @Redirect(method="getMaxStackSize", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getItemStackLimit(II)I"))
    private int highway$limit(Item item, int subtype, int damage) {
        return ((IItemExtension)item).getMaxStackSize((ItemStack)(Object)this);
    }

    @Redirect(method="isItemStackDamageable", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isDamageable()Z"))
    private boolean highway$damageable(Item item) {
        return ((IItemExtension)item).isDamageable((ItemStack)(Object)this);
    }

    @Redirect(method={"getItemDamage","getItemDamageForDisplay","isItemDamaged","tryDamageItem",
            "copy","copyOver","splitStack","readFromNBT","writeToNBT"},
            at=@At(value="FIELD", target="Lnet/minecraft/ItemStack;damage:I", opcode=180))
    private int highway$read(ItemStack stack) {
        return stack.getItem() instanceof IItemExtension item ? item.getDamage(stack) : damage;
    }

    @Redirect(method="setItemDamage", at=@At(value="FIELD", target="Lnet/minecraft/ItemStack;damage:I", opcode=181))
    private void highway$write(ItemStack stack, int value) {
        if (stack.getItem() instanceof IItemExtension item) item.setDamage(stack, value);
        else damage = value;
    }

    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="isItemDamaged", at=@At("RETURN"))
    private boolean highway$damaged(boolean original) {
        var stack = (ItemStack)(Object)this;
        return stack.getItem() instanceof IItemExtension item ? item.isDamaged(stack) : original;
    }

    @Redirect(method="isHarmedBy", at=@At(value="INVOKE", target="Lnet/minecraft/Item;isHarmedBy(Lnet/minecraft/DamageSource;)Z"))
    private boolean highway$hurt(Item item, DamageSource source) {
        return ((net.neoforged.neoforge.common.extensions.IItemStackExtension)this).canBeHurtBy(source);
    }

    // Both direct wear and the owner-aware overload reach this R196 method exactly once.
    @ModifyVariable(method="tryDamageItem(Lnet/minecraft/World;IZ)Lnet/minecraft/ItemDamageResult;",
            at=@At("HEAD"), argsOnly=true, index=2)
    private int fish$wear(int amount, World world, int original, boolean preserve) {
        var stack = (ItemStack)(Object)this;
        if (amount <= 0 || !stack.isItemStackDamageable()
                || stack.has(net.minecraft.core.component.DataComponents.UNBREAKABLE)) return amount;
        int wear = EnchantmentHooks.itemCount(world, stack, stack, ITEM_DAMAGE, amount);
        return wear == amount ? amount : Math.min(stack.getMaxDamage(), wear);
    }

    @WrapMethod(method="tryDamageItem(Lnet/minecraft/DamageSource;ILnet/minecraft/EntityLivingBase;)Lnet/minecraft/ItemDamageResult;")
    private ItemDamageResult fish$broken(DamageSource cause, int amount, EntityLivingBase owner, Operation<ItemDamageResult> original) {
        var stack = (ItemStack)(Object)this;
        if (amount > 0 && stack.getItem() instanceof IItemExtension item) {
            amount = item.damageItem(stack, amount, owner, cause);
            if (amount <= 0) return null;
        }
        if (!(owner instanceof EntityPlayer player) || player.worldObj.isRemote) return original.call(cause,amount,owner);
        var before = ((ItemStack)(Object)this).copy();
        var result = original.call(cause,amount,owner);
        if (result != null && result.itemWasDestroyed())
            Placement.afterCommit(player.worldObj, () -> EVENT_BUS.post(new PlayerDestroyItemEvent(player,before)));
        return result;
    }

    @Unique private boolean highway$resists(DamageSource source) {
        var resistance = ((ItemStack)(Object)this).get(net.minecraft.core.component.DataComponents.DAMAGE_RESISTANT);
        return resistance != null && resistance.isResistantTo(source);
    }

    @Inject(method={"isHarmedByFire","canCatchFire"}, at=@At("HEAD"), cancellable=true)
    private void highway$resistinFire(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (highway$resists(DamageSource.inFire)) ci.setReturnValue(false);
    }
    @Inject(method="isHarmedByLava", at=@At("HEAD"), cancellable=true)
    private void highway$resistlava(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (highway$resists(DamageSource.lava)) ci.setReturnValue(false);
    }
    @Inject(method="isHarmedByAcid", at=@At("HEAD"), cancellable=true)
    private void highway$resistacid(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (highway$resists(DamageSource.acid)) ci.setReturnValue(false);
    }
    @Inject(method="isHarmedByPepsin", at=@At("HEAD"), cancellable=true)
    private void highway$resistpepsin(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> ci) {
        if (highway$resists(DamageSource.pepsin)) ci.setReturnValue(false);
    }
}
