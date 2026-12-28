package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityEnderman;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.Block;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots;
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
        return Block.blocksList.length;
    }

    @Shadow private static boolean[] carriableBlocks;

    @ModifyExpressionValue(method = "onLivingUpdate", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/World;getBlockId(III)I"))
    private int highway$skipExtended(int id) {
        return RuntimeStates.extended(Block.blocksList[id]) ? 0 : id;
    }

    @Redirect(method = "onLivingUpdate", at = @At(value = "FIELD",
            target = "Lnet/minecraft/EntityEnderman;carriableBlocks:[Z"))
    private boolean[] highway$carriable() {
        if (carriableBlocks.length < Block.blocksList.length) {
            carriableBlocks = java.util.Arrays.copyOf(carriableBlocks, Block.blocksList.length);
        }
        return carriableBlocks;
    }

    // Slot 16 must be an Integer from initialization, including on the receiving side.
    @ModifyArg(method = "entityInit", index = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/DataWatcher;addObject(ILjava/lang/Object;)I"))
    private Object highway$carriedType(Object original) {
        return 0;
    }

    @Inject(method = "setCarried", at = @At("HEAD"), cancellable = true)
    private void highway$setCarried(int slot, CallbackInfo ci) {
        if (slot < 0 || slot >= RuntimeSlots.BLOCK_LIMIT) throw new IllegalArgumentException("Invalid carried block " + slot);
        ((EntityEnderman) (Object) this).getDataWatcher().updateObject(16, slot);
        ci.cancel();
    }

    @Inject(method = "getCarried", at = @At("HEAD"), cancellable = true)
    private void highway$getCarried(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(((EntityEnderman) (Object) this).getDataWatcher().getWatchableObjectInt(16));
    }

    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setShort(Ljava/lang/String;S)V"))
    private void highway$writeCarried(NBTTagCompound tag, String key, short slot) {
        tag.setString(key, BlockSerialization.name(((EntityEnderman) (Object) this).getCarried()));
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityEnderman;setCarried(I)V"))
    private void highway$restoreCarried(EntityEnderman entity, int ignored, NBTTagCompound tag) {
        entity.setCarried(BlockSerialization.readId(tag, "carried"));
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getShort(Ljava/lang/String;)S"))
    private short highway$skipNarrowRead(NBTTagCompound tag, String key) {
        return 0;
    }
}
