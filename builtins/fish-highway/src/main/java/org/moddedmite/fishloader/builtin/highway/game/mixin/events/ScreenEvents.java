package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.GuiButton;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import org.moddedmite.fishloader.builtin.highway.game.events.ScreenHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiScreen.class)
public abstract class ScreenEvents implements ScreenHooks.Access {
    @Shadow protected Minecraft mc;
    @Shadow private GuiButton selectedButton;
    @Override public GuiButton highway$selectedButton() { return selectedButton; }
    @Shadow protected List<GuiButton> buttonList;
    @Shadow protected abstract void actionPerformed(GuiButton button);
    @Unique private ScreenHooks highway$hooks;

    @Override public ScreenHooks highway$screenHooks() {
        if (highway$hooks == null) highway$hooks = new ScreenHooks((GuiScreen)(Object)this, buttonList);
        return highway$hooks;
    }

    @Inject(method = "setWorldAndResolution", at = @At(value = "INVOKE", target = "Ljava/util/List;clear()V"), cancellable = true)
    private void highway$init(Minecraft client, int width, int height, CallbackInfo ci) {
        if (!highway$screenHooks().beforeInit()) {
            highway$screenHooks().afterInit();
            ci.cancel();
        }
    }

    @Inject(method = "setWorldAndResolution", at = @At("RETURN"))
    private void highway$initialized(Minecraft client, int width, int height, CallbackInfo ci) {
        highway$screenHooks().afterInit();
    }

    @Inject(method = {"drawBackground", "drawWorldBackground"}, at = @At("RETURN"))
    private void highway$background(int tint, CallbackInfo ci) {
        if (!((Object)this instanceof net.minecraft.GuiContainer)) highway$screenHooks().background();
    }

    // Screens with a panorama often go straight to drawing the native buttons.
    @Inject(method = "drawScreen", at = @At("HEAD"))
    private void highway$beforeButtons(int x, int y, float tick, CallbackInfo ci) {
        if (!((Object)this instanceof net.minecraft.GuiContainer)) highway$screenHooks().background();
    }

    // Wrap the virtual calls after vanilla's scaling, Mac control-click and touchscreen handling.
    @WrapOperation(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;mouseClicked(III)V"))
    private void highway$press(GuiScreen self, int x, int y, int button, Operation<Void> original) {
        boolean handled = highway$screenHooks().press(mc, x, y, button, this::actionPerformed, () -> original.call(self, x, y, button));
        ScreenHooks.passToBindings(self, button - 100, true, handled);
    }

    @WrapOperation(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;mouseMovedOrUp(III)V"))
    private void highway$release(GuiScreen self, int x, int y, int button, Operation<Void> original) {
        boolean handled = highway$screenHooks().release(x, y, button, () -> original.call(self, x, y, button));
        ScreenHooks.passToBindings(self, button - 100, false, handled);
    }

    @WrapOperation(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;mouseClickMove(IIIJ)V"))
    private void highway$drag(GuiScreen self, int x, int y, int button, long time, Operation<Void> original) {
        highway$screenHooks().drag(x, y, button, time, () -> original.call(self, x, y, button, time));
    }

    @WrapOperation(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleMouseInput()V"))
    private void highway$mouse(GuiScreen self, Operation<Void> original) {
        ScreenHooks.mouse(self, mc, () -> original.call(self));
    }

    @Inject(method = "handleInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z"))
    private void highway$preedit(CallbackInfo ci) {
        ScreenHooks.preedit((GuiScreen)(Object)this);
    }

    @WrapOperation(method = "handleInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/GuiScreen;handleKeyboardInput()V"))
    private void highway$keyboard(GuiScreen self, Operation<Void> original) {
        boolean handled = ScreenHooks.keyboard(self, () -> original.call(self));
        ScreenHooks.passToBindings(self, org.lwjgl.input.Keyboard.getEventKey(),
                org.lwjgl.input.Keyboard.getEventKeyState(), handled);
    }
}
