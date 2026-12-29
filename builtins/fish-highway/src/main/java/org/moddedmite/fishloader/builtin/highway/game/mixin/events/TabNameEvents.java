package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.NetClientHandler;
import net.minecraft.Packet201PlayerInfo;
import org.moddedmite.fishloader.builtin.highway.game.network.TabNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetClientHandler.class)
public abstract class TabNameEvents implements TabNames.Connection {
    @Unique private TabNames highway$names;
    @Override public TabNames highway$tabNames() {
        if (highway$names == null) highway$names = new TabNames();
        return highway$names;
    }

    @Inject(method = "handlePlayerInfo", at = @At("RETURN"))
    private void highway$remove(Packet201PlayerInfo packet, CallbackInfo ci) {
        if (!packet.isConnected && highway$names != null) highway$names.set(packet.playerName, null);
    }
}
