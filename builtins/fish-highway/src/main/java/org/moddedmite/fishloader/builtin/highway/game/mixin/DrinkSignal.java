package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityPlayer.class)
public abstract class DrinkSignal {
    @Inject(method="onItemUseFinish",at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;clearItemInUse()V"))
    private void fish$drink(CallbackInfo ci) {
        var player = (EntityPlayer)(Object)this;
        var item = player.getItemInUse();
        if (!player.worldObj.isRemote && item != null && item.getItemInUseAction(player) == EnumItemInUseAction.DRINK)
            net.minecraft.world.level.gameevent.GameEvent.DRINK.emit(player);
        else if (!player.worldObj.isRemote && item != null && item.getItemInUseAction(player) == EnumItemInUseAction.EAT)
            net.minecraft.world.level.gameevent.GameEvent.EAT.emit(player);
    }
}
