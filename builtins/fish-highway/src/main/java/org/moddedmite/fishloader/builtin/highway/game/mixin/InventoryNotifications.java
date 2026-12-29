package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({TileEntity.class,InventoryBasic.class})
abstract class InventoryNotifications {
    @Inject(method="onInventoryChanged",at=@At("HEAD"),cancellable=true)
    private void highway$batch(CallbackInfo ci) {
        if (VanillaContainerWrapper.writing(this)) ci.cancel();
    }
}
