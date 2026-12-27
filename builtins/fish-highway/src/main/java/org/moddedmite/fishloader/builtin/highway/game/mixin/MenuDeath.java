package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class MenuDeath {
    @Inject(method="onDeath", at=@At("HEAD"))
    private void highway$close(DamageSource cause, CallbackInfo ci) {
        var viewer = (ServerPlayer)(Object)this;
        if (viewer.openContainer instanceof AbstractContainerMenu) viewer.closeContainer();
    }
}
