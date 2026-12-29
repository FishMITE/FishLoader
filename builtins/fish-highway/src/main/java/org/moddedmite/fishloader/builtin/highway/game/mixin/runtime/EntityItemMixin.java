package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.EntityItem;
import net.minecraft.NBTTagCompound;
import net.neoforged.neoforge.common.extensions.IItemEntityExtension;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.core.component.MutableDataComponentHolder;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(EntityItem.class)
public abstract class EntityItemMixin implements IItemEntityExtension {
    @Unique private String highway$thrower;
    @Override public String getThrowerName() { return highway$thrower; }
    @Override public void setThrowerName(String name) { highway$thrower = name; }

    @Inject(method="writeEntityToNBT", at=@At("RETURN"))
    private void highway$writeThrower(NBTTagCompound tag, CallbackInfo ci) {
        if (highway$thrower != null) tag.setString("fish:thrower", highway$thrower);
    }

    @Inject(method="readEntityFromNBT", at=@At("RETURN"))
    private void highway$readThrower(NBTTagCompound tag, CallbackInfo ci) {
        highway$thrower = tag.hasKey("fish:thrower") ? tag.getString("fish:thrower") : null;
    }


    // R196 compares dropped stacks directly instead of using ItemStack.areItemStacksEqual.
    @Inject(method = "combineItems", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/ItemStack;getItem()Lnet/minecraft/Item;"), cancellable = true, require = 1)
    private void highway$compareComponents(EntityItem other, CallbackInfoReturnable<Boolean> result) {
        if (!java.util.Objects.equals(highway$thrower, ((IItemEntityExtension)other).getThrowerName())) {
            result.setReturnValue(false);
            return;
        }
        var left = (MutableDataComponentHolder) (Object) ((EntityItem) (Object) this).getEntityItem();
        var right = (MutableDataComponentHolder) (Object) other.getEntityItem();
        var self = (EntityItem)(Object)this;
        if (!left.getComponentsPatch().equals(right.getComponentsPatch())
                || !((net.neoforged.neoforge.common.extensions.IItemStackExtension)left).canMergeEntities(self, other)
                || !((net.neoforged.neoforge.common.extensions.IItemStackExtension)right).canMergeEntities(other, self))
            result.setReturnValue(false);
    }

    @ModifyConstant(method = {"isImmuneToExplosion", "handleExplosion"},
            constant = @Constant(intValue = 256), require = 2, allow = 2)
    private int highway$blockLimit(int original) {
        return net.minecraft.Block.blocksList.length;
    }

    @ModifyExpressionValue(method = "isImmuneToExplosion", allow = 1,
            at = @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$checkBlock(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }

    @ModifyExpressionValue(method = "handleExplosion", require = 2, allow = 2,
            slice = @Slice(to = @At(value = "INVOKE", target = "Lnet/minecraft/Block;getBlock(I)Lnet/minecraft/Block;")),
            at = @At(value = "FIELD", target = "Lnet/minecraft/Item;itemID:I"))
    private int highway$explosionBlock(int itemSlot) {
        return BlockItemSlots.forComparison(itemSlot);
    }
}
