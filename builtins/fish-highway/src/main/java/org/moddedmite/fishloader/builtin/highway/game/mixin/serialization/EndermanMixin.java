package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityEnderman;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityEnderman.class)
public abstract class EndermanMixin {
    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = 256))
    private static int highway$carriableBlockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    // Slot 16 must be a Short from initialization, including on the receiving side.
    @ModifyArg(method = "entityInit", index = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/DataWatcher;addObject(ILjava/lang/Object;)I"))
    private Object highway$carriedType(Object original) {
        return (short) 0;
    }

    @Inject(method = "setCarried", at = @At("HEAD"), cancellable = true)
    private void highway$setCarried(int slot, CallbackInfo ci) {
        if ((slot & ~4095) != 0) throw new IllegalArgumentException("Invalid carried block " + slot);
        ((EntityEnderman) (Object) this).getDataWatcher().updateObject(16, (short) slot);
        ci.cancel();
    }

    @Inject(method = "getCarried", at = @At("HEAD"), cancellable = true)
    private void highway$getCarried(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue((int) ((EntityEnderman) (Object) this).getDataWatcher().getWatchableObjectShort(16));
    }

    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"))
    private void highway$writeCarried(NBTTagCompound tag, String key, short slot) {
        tag.setString(key, BlockSerialization.name(slot));
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"))
    private short highway$readCarried(NBTTagCompound tag, String key) {
        return (short) BlockSerialization.readId(tag, key);
    }
}
