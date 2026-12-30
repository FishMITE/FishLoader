package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(RenderGlobal.class)
abstract class SplashParticles {
    @Redirect(method="playAuxSFX", at=@At(value="INVOKE", target="Lnet/minecraft/ItemPotion;getColorFromDamage(I)I"))
    private int highway$color(ItemPotion potion, int value) {
        return value < 0 ? value & 0xffffff : potion.getColorFromDamage(value);
    }

    @Redirect(method="playAuxSFX", at=@At(value="INVOKE", target="Lnet/minecraft/ItemPotion;isEffectInstant(I)Z"))
    private boolean highway$instant(ItemPotion potion, int value) {
        return value < 0 ? (value & 0x1000000) != 0 : potion.isEffectInstant(value);
    }

    @ModifyArg(method="playAuxSFX", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/RenderGlobal;spawnParticleEx(Lnet/minecraft/EnumParticle;IIDDDDDD)V"), index=2)
    private int highway$glass(int value) { return value < 0 ? 0x4000 : value; }
}
