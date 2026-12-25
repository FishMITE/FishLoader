package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.StatsSyncher;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StatsSyncher.class)
public abstract class StatsSyncherMixin {
    @Unique private volatile boolean highway$readFailed;

    // R196 swallows parse errors and later replaces the file with an empty counter map.
    @Redirect(method = "func_77413_a", at = @At(value = "INVOKE",
            target = "Ljava/lang/Exception;printStackTrace()V"))
    private void highway$readFailed(Exception failure) {
        highway$readFailed = true;
        failure.printStackTrace();
    }

    @Inject(method = "func_77421_a", at = @At("HEAD"))
    private void highway$protectStats(CallbackInfo ci) {
        if (highway$readFailed) throw new RegistrySerializationException("Cannot overwrite unreadable client statistics");
    }
}
