package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(PlayerControllerMP.class)
abstract class HitSounds {
    @Redirect(method = "onPlayerDamageBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/SoundManager;playSound(Ljava/lang/String;FFFFF)V"))
    private void highway$hit(SoundManager sound, String name, float x, float y, float z, float volume, float pitch,
            int bx, int by, int bz, EnumFace face) {
        var world = Minecraft.getMinecraft().theWorld;
        var state = org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockState(world,bx,by,bz);
        if (!state.isAir() && IClientBlockExtensions.of(state).playHitSound(state,world,
                new net.minecraft.core.BlockPos(bx,by,bz),face,sound)) return;
        sound.playSound(name,x,y,z,volume,pitch);
    }
}
