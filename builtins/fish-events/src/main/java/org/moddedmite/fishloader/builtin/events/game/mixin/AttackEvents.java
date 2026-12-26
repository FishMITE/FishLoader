package org.moddedmite.fishloader.builtin.events.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityPlayer.class)
public abstract class AttackEvents {
    @Inject(method="attackTargetEntityWithCurrentItem", at=@At("HEAD"), cancellable=true)
    private void fish$attack(Entity target, CallbackInfo ci) {
        if (EVENT_BUS.post(new AttackEntityEvent((EntityPlayer)(Object)this, target)).isCanceled()) ci.cancel();
    }
}
