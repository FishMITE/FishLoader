package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.EntityFireworkStarterFX;
import net.minecraft.ItemDye;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityFireworkStarterFX.class)
abstract class FireworkParticles {
    @ModifyExpressionValue(method="onUpdate", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/NBTTagCompound;getIntArray(Ljava/lang/String;)[I"))
    private int[] highway$colors(int[] colors) {
        return colors.length == 0 ? new int[]{ItemDye.dyeColors[0]} : colors;
    }
}
