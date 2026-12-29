package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.AxisAlignedBB;
import net.minecraft.Block;
import net.minecraft.EffectRenderer;
import net.minecraft.EnumFace;
import net.minecraft.World;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EffectRenderer.class)
public abstract class BlockEffectEvents {
    @Shadow protected World worldObj;

    @Inject(method = "addBlockHitEffects", at = @At("HEAD"), cancellable = true)
    private void highway$hit(int x, int y, int z, EnumFace face, CallbackInfo ci) {
        var extension = IClientBlockExtensions.of(worldObj.getBlock(x, y, z));
        if (extension.addHitEffects(worldObj, x, y, z, face, (EffectRenderer)(Object)this)) ci.cancel();
    }

    @Inject(method = "addBlockDestroyEffects(IIIIIILnet/minecraft/AxisAlignedBB;)V", at = @At("HEAD"), cancellable = true)
    private void highway$destroy(int x, int y, int z, int id, int metadata, int flags, AxisAlignedBB bounds, CallbackInfo ci) {
        if (id == 0) return;
        var extension = IClientBlockExtensions.of(Block.getBlock(id));
        if (extension.addDestroyEffects(worldObj, x, y, z, metadata, (EffectRenderer)(Object)this)) ci.cancel();
    }
}
