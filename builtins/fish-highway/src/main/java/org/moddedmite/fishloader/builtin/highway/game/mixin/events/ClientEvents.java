package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.client.event.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(Minecraft.class)
public abstract class ClientEvents {
    @Inject(method="runTick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        org.moddedmite.fishloader.config.ConfigAccess.tick(false);
        EVENT_BUS.post(new ClientTickEvent.Pre());
    }

    @Inject(method="runTick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) { EVENT_BUS.post(new ClientTickEvent.Post()); }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleMouseInput()V"))
    private void highway$mouse(GuiScreen screen, Operation<Void> original) {
        ScreenHooks.mouse(screen, (Minecraft)(Object)this, () -> original.call(screen));
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleKeyboardInput()V"))
    private void highway$keyboard(GuiScreen screen, Operation<Void> original) {
        ScreenHooks.keyboard(screen, () -> original.call(screen));
    }

    @WrapMethod(method="displayGuiScreen")
    private void fish$screen(GuiScreen next, Operation<Void> original) {
        var current = ((Minecraft)(Object)this).currentScreen;
        var opening = EVENT_BUS.post(new ScreenEvent.Opening(current, next));
        if (opening.isCanceled()) return;
        if (current != null) EVENT_BUS.post(new ScreenEvent.Closing(current));
        original.call(opening.getNewScreen());
    }
}
