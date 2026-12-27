package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.MemoryLogin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IntegratedServerListenThread.class)
public abstract class IntegratedPayloadMixin {
    @Shadow @Final private MemoryConnection netMemoryConnection;
    @Shadow private MemoryConnection theMemoryConnection;
    @Unique private MemoryLogin highway$pending;

    @Inject(method = "networkTick", at = @At("HEAD"), cancellable = true)
    private void highway$configure(CallbackInfo ci) {
        if (theMemoryConnection == null) return;
        if (highway$pending == null) highway$pending = new MemoryLogin(netMemoryConnection, theMemoryConnection);
        if (!highway$pending.ready()) {
            if (highway$pending.failed()) {
                theMemoryConnection = null;
                highway$pending = null;
            }
            ci.cancel();
        } else highway$pending = null;
    }
}
