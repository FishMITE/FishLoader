package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerConfigurationManager.class)
public abstract class MenuLogout {
    @Inject(method="playerLoggedOut", at=@At("HEAD"))
    private void highway$close(ServerPlayer viewer, CallbackInfo ci) {
        if (viewer.openContainer instanceof AbstractContainerMenu) viewer.closeContainer();
    }
}
