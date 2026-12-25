package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.WeightedRandomMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(WeightedRandomMinecart.class)
public abstract class SpawnPotentialMixin {
    // setCompoundTag renames its argument. Copy before it can rename a live SpawnData object.
    @ModifyArg(method = "func_98220_a", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;setCompoundTag(Ljava/lang/String;Lnet/minecraft/NBTTagCompound;)V"))
    private NBTTagCompound highway$copyProperties(NBTTagCompound properties) {
        return (NBTTagCompound) properties.copy();
    }
}
