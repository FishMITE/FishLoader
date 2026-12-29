package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.util.List;
import org.moddedmite.fishloader.builtin.highway.game.events.JoinAdmission;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ServerPlayer.class)
public abstract class ServerChunkStreamMixin {
    @WrapMethod(method="travelToDimension")
    private void highway$travel(int id, Operation<Void> move) {
        var player = (ServerPlayer)(Object)this;
        // The End credits branch leaves the world without entering another one.
        if (player.dimension == 1 && id == 1) move.call(id);
        else JoinAdmission.travel(player, id, () -> move.call(id));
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
