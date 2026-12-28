package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.IOException;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ServerConfigurationManager.class)
public abstract class TravelMixin {
    // Only a negotiated move prepared by PlayerTravel may enter an extended world.
    @Inject(method="transferPlayerToDimension",at=@At("HEAD"),cancellable=true)
    private void dimensions$guard(ServerPlayer player, int id, CallbackInfo ci) {
        var layout = Dimensions.layout();
        if (layout != null && (layout.offline(id).isPresent() || layout.keys().containsKey(id) && !PlayerTravel.transferring(player,id))) ci.cancel();
    }

    @Inject(method="transferEntityToWorld",at=@At("HEAD"),cancellable=true)
    private void dimensions$place(Entity entity, int id, WorldServer from, WorldServer to, CallbackInfo ci) {
        if (PlayerTravel.place(entity,from,to)) ci.cancel();
    }

    @Inject(method="initializeConnectionToPlayer",at=@At(value="INVOKE_ASSIGN",
            target="Lnet/minecraft/ServerConfigurationManager;readPlayerDataFromFile(Lnet/minecraft/ServerPlayer;)Lnet/minecraft/NBTTagCompound;"),
            cancellable=true)
    private void dimensions$restore(INetworkManager connection, ServerPlayer player, CallbackInfo ci,
                                    @Local(index=3) NBTTagCompound savedPlayer) {
        var layout = Dimensions.layout();
        int id = player.dimension;
        if (layout==null || id>=-2 && id<=1) return;
        if (layout.keys().containsKey(id)) {
            if (PayloadSession.of(connection).canRestoreDimension(id)) return;
            connection.addToSendQueue(new Packet255KickDisconnect("Extended dimension streaming unavailable",false));
            connection.serverShutdown();
            ci.cancel();
            return;
        }
        String name = player.getCommandSenderName();
        try {
            if (PlayerTravel.recover(layout,player,savedPlayer)) return;
        } catch (IOException | RuntimeException failure) {
            System.getLogger(PlayerTravel.class.getName()).log(System.Logger.Level.ERROR,
                    "Cannot recover "+name+" from dimension "+id,failure);
        }
        connection.addToSendQueue(new Packet255KickDisconnect("Missing dimension "+id+
                ". Cannot safely return "+name+" to spawn. Restore the dimension or contact an admin.",false));
        connection.serverShutdown();
        ci.cancel();
    }

    @Redirect(method="respawnPlayer",at=@At(value="INVOKE",
            target="Lnet/minecraft/ServerPlayer;getBedLocation()Lnet/minecraft/ChunkCoordinates;"))
    private ChunkCoordinates dimensions$bed(ServerPlayer player) {
        return player.worldObj.provider instanceof Dimensions.Provider ? null : player.getBedLocation();
    }

    @ModifyVariable(method="respawnPlayer",at=@At("STORE"),ordinal=1)
    private ServerPlayer dimensions$spawn(ServerPlayer next, ServerPlayer old, int id, boolean keep) {
        if (old.worldObj.provider instanceof Dimensions.Provider) {
            var p = PlayerTravel.spawn((WorldServer)next.worldObj);
            if (p!=null) next.setPosition(p.x(),p.y(),p.z());
        }
        return next;
    }

    @ModifyVariable(method="respawnPlayer",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private int dimensions$home(int id, ServerPlayer player, int requested, boolean keep) {
        return player.worldObj.provider instanceof Dimensions.Provider ? 0 : id;
    }
}
