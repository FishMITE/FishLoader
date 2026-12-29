package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.EntityRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderer.class)
public abstract class ScreenRenderEvents {
    @Shadow private Minecraft mc;

    @WrapOperation(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;drawScreen(IIF)V"))
    private void highway$render(GuiScreen screen, int x, int y, float tick, Operation<Void> original) {
        ((ScreenHooks.Access)screen).highway$screenHooks().render(mc, x, y, tick, () -> original.call(screen, x, y, tick));
    }
}
