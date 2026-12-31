package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;
import static org.moddedmite.fishloader.builtin.highway.game.client.ClientEnvironment.*;

@Mixin(Minecraft.class)
abstract class EnvironmentCamera {
    @Inject(method="runTick", at=@At("RETURN"))
    private void highway$environment(CallbackInfo ci) {
        Minecraft mc = (Minecraft)(Object)this;
        tick(mc);
        if (mc.sndManager != null && !mc.isGamePaused)
            ((org.moddedmite.fishloader.builtin.highway.game.client.sound.EnvironmentAudio.Access)(Object)mc.sndManager)
                    .highway$audio(mc);
    }
}
