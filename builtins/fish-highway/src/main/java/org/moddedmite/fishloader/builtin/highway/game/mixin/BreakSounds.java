package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.client.extensions.common.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(RenderGlobal.class)
abstract class BreakSounds {
    @Shadow private WorldClient theWorld;

    @Redirect(method = "playAuxSFX", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/SoundManager;playSound(Ljava/lang/String;FFFFF)V"))
    private void highway$break(SoundManager sound, String name, float x, float y, float z, float volume, float pitch,
            EntityPlayer player, int effect, int bx, int by, int bz, int packed) {
        var block = Block.getBlock(packed & 4095);
        var state = net.minecraft.world.level.block.state.BlockState.of(block, (packed >>> 12) & 15);
        if (!IClientBlockExtensions.of(block).playBreakSound(state,theWorld,new net.minecraft.core.BlockPos(bx,by,bz)))
            sound.playSound(name,x,y,z,volume,pitch);
    }
}
