package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.*;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ServerConfigurationManager.class)
public abstract class PlayerEvents {
    @Inject(method="playerLoggedIn", at=@At("RETURN"))
    private void fish$login(ServerPlayer player, CallbackInfo ci) {
        EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
    }

    @Inject(method="playerLoggedOut", at=@At("HEAD"))
    private void fish$logout(ServerPlayer player, CallbackInfo ci) {
        EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
    }

    @Inject(method="respawnPlayer", at=@At("RETURN"))
    private void fish$respawn(ServerPlayer old, int id, boolean keep, CallbackInfoReturnable<ServerPlayer> ci) {
        ServerPlayer player = ci.getReturnValue();
        if (player == null || player == old) return;
        EVENT_BUS.post(new PlayerEvent.Clone(player, old, !keep));
        EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(player, keep));
    }

    @WrapMethod(method="transferPlayerToDimension")
    private void fish$travel(ServerPlayer player, int id, Operation<Void> original) {
        int from = player.dimension;
        if (EVENT_BUS.post(new EntityTravelToDimensionEvent(player, id)).isCanceled()) return;
        original.call(player, id);
        if (from != player.dimension)
            EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, from, player.dimension));
    }
}
