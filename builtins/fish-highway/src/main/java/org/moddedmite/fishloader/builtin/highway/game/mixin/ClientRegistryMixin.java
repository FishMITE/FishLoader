package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Minecraft;
import org.moddedmite.fishloader.builtin.highway.game.client.creativetab.ClientCreativeTabs;
import org.moddedmite.fishloader.builtin.highway.game.registry.RegistryBootstrap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ClientRegistryMixin {
    @Inject(method = {"refreshResources", "loadWorld(Lnet/minecraft/WorldClient;Ljava/lang/String;)V"},
            at = @At("HEAD"), require = 2)
    private void highway$clearTabs(CallbackInfo ci) {
        ClientCreativeTabs.invalidate();
    }

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/StatList;nopInit()V",
            shift = At.Shift.AFTER), require = 1)
    private void highway$finishRegistries(CallbackInfo ci) {
        RegistryBootstrap.finish();
    }
}
