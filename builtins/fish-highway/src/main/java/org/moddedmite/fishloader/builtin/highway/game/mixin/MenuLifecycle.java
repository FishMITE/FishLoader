package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class MenuLifecycle {
    @Inject(method="onDeath", at=@At("HEAD"))
    private void highway$close(DamageSource cause, CallbackInfo ci) {
        var viewer = (ServerPlayer)(Object)this;
        if (viewer.openContainer != null && viewer.openContainer != viewer.inventoryContainer) viewer.closeContainer();
    }

    // Chest and horse screens already close the previous menu. Other R196 screens
    // overwrite openContainer directly. Only close on a committed native open.
    @Inject(method={"displayGUIWorkbench", "displayGUIEnchantment", "displayGUIAnvil",
            "displayGUIHopper", "displayGUIHopperMinecart", "displayGUIFurnace", "displayGUIDispenser",
            "displayGUIBrewingStand", "displayGUIBeacon", "displayGUIMerchant"},
            at=@At(value="INVOKE", target="Lnet/minecraft/ServerPlayer;incrementWindowID()V"), require=10)
    private void highway$replace(CallbackInfo ci) {
        var viewer = (ServerPlayer)(Object)this;
        if (viewer.openContainer != null && viewer.openContainer != viewer.inventoryContainer) viewer.closeScreen();
    }
}
