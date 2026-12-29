package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.EnumGameType;
import net.minecraft.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ServerPlayer.class)
public abstract class GameModeEvents {
    @WrapMethod(method = "setGameType")
    private void highway$mode(EnumGameType requested, Operation<Void> original) {
        var player = (ServerPlayer)(Object)this;
        var current = player.theItemInWorldManager.getGameType();
        if (current == requested) return;
        var event = EVENT_BUS.post(new PlayerEvent.PlayerChangeGameModeEvent(player, current, requested));
        if (!event.isCanceled() && current != event.getNewGameMode()) original.call(event.getNewGameMode());
    }

    // The manager can enforce survival in non-development games. Synchronize its accepted mode.
    @ModifyArg(method = "setGameType", at = @At(value = "INVOKE", target = "Lnet/minecraft/Packet70GameEvent;<init>(II)V"), index = 1)
    private int highway$acceptedMode(int requested) {
        return ((ServerPlayer)(Object)this).theItemInWorldManager.getGameType().getID();
    }
}
