package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.NBTTagCompound;
import net.minecraft.TileEntity;
import org.moddedmite.fishloader.builtin.highway.game.entity.EntityBindings;
import org.moddedmite.fishloader.builtin.highway.game.serialization.EntityTypeSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TileEntity.class)
public abstract class TileEntityFactoryMixin {
    @Inject(method = "createAndLoadEntity", at = @At("HEAD"), cancellable = true)
    private static void highway$load(NBTTagCompound tag, CallbackInfoReturnable<TileEntity> ci) {
        ci.setReturnValue(EntityTypeSerialization.load(tag));
    }

    @Inject(method = "getUnlocalizedInvName", at = @At("HEAD"), cancellable = true)
    private void highway$defaultName(CallbackInfoReturnable<String> result) {
        var type = EntityBindings.tileFactory(getClass());
        if (type != null) result.setReturnValue(type.getDescriptionId());
    }

    // The second setString writes CustomName.
    @ModifyArg(method = "writeToNBT", index = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setString(Ljava/lang/String;Ljava/lang/String;)V"))
    private String highway$saveType(String original) {
        return EntityTypeSerialization.name((TileEntity) (Object) this);
    }
}
