package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(RenderSnowball.class)
abstract class PotionFlight {
    @Redirect(method="doRender", at=@At(value="INVOKE", target="Lnet/minecraft/PotionHelper;func_77915_a(IZ)I"))
    private int highway$color(int subtype, boolean include, @Local(argsOnly=true) Entity entity) {
        var stack = entity.getDataWatcher().getWatchableObjectItemStack(8);
        return stack == null ? PotionHelper.func_77915_a(subtype, include) : Item.potion.getColorFromItemStack(stack, 0);
    }
}
