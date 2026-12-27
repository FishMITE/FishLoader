package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityXPOrb.class)
public abstract class OrbPickup {
    @Inject(method="onCollideWithPlayer",at=@At(value="FIELD",target="Lnet/minecraft/EntityPlayer;xpCooldown:I",ordinal=1),cancellable=true)
    private void fish$pickup(EntityPlayer player, CallbackInfo ci) {
        var orb = (EntityXPOrb)(Object)this;
        var event = EVENT_BUS.post(new PlayerXpEvent.PickupXp(player,orb,orb.getXpValue()));
        if (event.isCanceled()) ci.cancel();
        else xpValue = Math.max(0,event.getAmount());
    }
    @Shadow private int xpValue;
}
