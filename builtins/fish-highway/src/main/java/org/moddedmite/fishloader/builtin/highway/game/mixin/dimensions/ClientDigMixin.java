package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerControllerMP.class)
public abstract class ClientDigMixin {
    @Shadow @Final private Minecraft mc;
    @Shadow @Final protected NetClientHandler netClientHandler;

    @Inject(method="sendDiggingPacket",at=@At("HEAD"),cancellable=true)
    private void highway$dig(EnumSignal signal,int x,int y,int z,EnumFace face,CallbackInfo ci) {
        if (!(mc.theWorld.provider instanceof Dimensions.Provider)) return;
        ci.cancel();
        PayloadSession.of(netClientHandler.getNetManager()).dig(mc.thePlayer,signal,x,y,z,face);
    }
}
