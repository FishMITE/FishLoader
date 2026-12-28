package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.util.List;
import net.minecraft.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ServerPlayer.class)
public abstract class ServerChunkStreamMixin {
    @Inject(method="travelToDimension",at=@At("HEAD"),cancellable=true)
    private void highway$offlineDestination(int id, CallbackInfo ci) {
        var layout = Dimensions.layout();
        if (layout!=null && layout.offline(id).isPresent()) ci.cancel();
    }

    // Only replace the emptiness check guarding the Packet56 loop. The actual pending list stays intact.
    @Redirect(method="onUpdate",at=@At(value="FIELD",ordinal=0,
            target="Lnet/minecraft/ServerPlayer;loadedChunks:Ljava/util/List;"))
    private List<?> highway$stream(ServerPlayer player) {
        if (!(player.worldObj.provider instanceof Dimensions.Provider)) return player.loadedChunks;
        var handler = player.playerNetServerHandler;
        if (handler!=null) PayloadSession.of(handler.netManager).streamChunks(player);
        return List.of();
    }
}
