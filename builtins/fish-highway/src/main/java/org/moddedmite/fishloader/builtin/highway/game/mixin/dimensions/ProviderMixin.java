package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(WorldProvider.class)
public abstract class ProviderMixin {
    @Mutable @Shadow @Final public boolean hasNoSky;

    @Inject(method="isSurfaceWorld",at=@At("HEAD"),cancellable=true)
    private void dimensions$surface(CallbackInfoReturnable<Boolean> ci) {
        if ((Object)this instanceof Dimensions.Provider custom) ci.setReturnValue(custom.environment().sky());
    }

    @Inject(method="getProviderForDimension", at=@At("HEAD"), cancellable=true)
    private static void dimensions$provider(int id, CallbackInfoReturnable<WorldProvider> ci) {
        var provider = Dimensions.provider(id);
        if (provider != null) ci.setReturnValue(provider);
    }

    @Redirect(method="<init>", at=@At(value="INVOKE",target="Lnet/minecraft/Minecraft;setErrorMessage(Ljava/lang/String;)V"))
    private void dimensions$check(String message) {
        if (!((Object)this instanceof Dimensions.Provider)) Minecraft.setErrorMessage(message);
    }

    @Inject(method="<init>", at=@At("RETURN"))
    private void dimensions$sky(int id, String name, CallbackInfo ci) {
        if ((Object)this instanceof Dimensions.Provider) {
            var active = Dimensions.layout();
            var key = active == null ? null : active.keys().get(id);
            hasNoSky = key != null && !active.factories().get(key).layout().hasSkyLight();
        }
    }
}
