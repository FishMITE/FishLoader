package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;

@Mixin(EntityItem.class)
public abstract class ItemLifetime {
    @Inject(method="onUpdate", at=@At("HEAD"), cancellable=true)
    private void highway$update(CallbackInfo ci) {
        var entity = (EntityItem)(Object)this;
        if (((IItemStackExtension)(Object)entity.getEntityItem()).onEntityItemUpdate(entity)) ci.cancel();
    }

    @Unique private int highway$life() {
        var entity = (EntityItem)(Object)this;
        return Math.max(1, ((IItemStackExtension)(Object)entity.getEntityItem()).getEntityLifespan(entity.worldObj));
    }

    @ModifyConstant(method="onUpdate", constant=@Constant(intValue=6000))
    private int highway$expiry(int original) { return highway$life(); }

    @Inject(method="writeEntityToNBT", at=@At("RETURN"))
    private void highway$saveAge(NBTTagCompound tag, CallbackInfo ci) {
        tag.setInteger("NeoForgeItemAge", ((EntityItem)(Object)this).age);
    }

    @Inject(method="readEntityFromNBT", at=@At("RETURN"))
    private void highway$readAge(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("NeoForgeItemAge")) ((EntityItem)(Object)this).age = tag.getInteger("NeoForgeItemAge");
    }

    // Lava conversions and explosions can terminate before R196 consults Item.isHarmedBy.
    @Inject(method="attackEntityFrom", at=@At("HEAD"), cancellable=true)
    private void highway$resist(Damage damage, CallbackInfoReturnable<EntityDamageResult> ci) {
        var entity = (EntityItem)(Object)this;
        var stack = entity.getEntityItem();
        if (stack == null) return;
        var resistance = stack.get(net.minecraft.core.component.DataComponents.DAMAGE_RESISTANT);
        if (resistance != null && resistance.isResistantTo(damage.getSource()))
            ci.setReturnValue(new EntityDamageResult(entity));
    }

    @Redirect(method="attackEntityFrom", at=@At(value="INVOKE",
            target="Lnet/minecraft/Item;isHarmedBy(Lnet/minecraft/DamageSource;)Z"))
    private boolean highway$hurt(Item item, DamageSource source) {
        var stack = ((EntityItem)(Object)this).getEntityItem();
        return ((IItemStackExtension)(Object)stack).canBeHurtBy(source);
    }

    @Inject(method="attackEntityFrom", at=@At(value="INVOKE", target="Lnet/minecraft/EntityItem;setDead()V"))
    private void highway$destroyed(Damage damage, CallbackInfoReturnable<EntityDamageResult> ci) {
        var entity = (EntityItem)(Object)this;
        ((IItemStackExtension)(Object)entity.getEntityItem()).onDestroyed(entity, damage.getSource());
    }

    @Redirect(method="onUpdate",at=@At(value="INVOKE",target="Lnet/minecraft/EntityItem;isArtifact()Z",ordinal=0))
    private boolean fish$extend(EntityItem item) {
        if (item.isArtifact()) return true;
        if (item.worldObj.isRemote) return false;
        int extra = EVENT_BUS.post(new ItemExpireEvent(item,0)).getExtraLife();
        if (extra <= 0) return false;
        item.age = highway$life() - extra;
        return true;
    }

    @Redirect(method="onUpdate", at=@At(value="FIELD", ordinal=0, target="Lnet/minecraft/Block;slipperiness:F"))
    private float highway$friction0(Block block, @com.llamalad7.mixinextras.sugar.Local(index=3) BlockInfo support) {
        return org.moddedmite.fishloader.builtin.highway.game.block.BlockHooks.friction((Entity)(Object)this, block, support);
    }
}
