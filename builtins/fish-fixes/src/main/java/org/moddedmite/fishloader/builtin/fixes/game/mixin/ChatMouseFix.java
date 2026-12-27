package org.moddedmite.fishloader.builtin.fixes.game.mixin;

import net.minecraft.GuiChat;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class ChatMouseFix {
    @Shadow public GuiScreen currentScreen;
    @Shadow public GuiChat imposed_gui_chat;
    @Shadow public abstract void setIngameNotInFocus();
    @Shadow public abstract void setIngameFocus();

    // MITE opens chat as an overlay, bypassing displayGuiScreen's focus change.
    @Inject(method = "openChat", at = @At("TAIL"), require = 1)
    private void fish$releaseChatMouse(GuiChat chat, CallbackInfo ci) {
        if (currentScreen == null) setIngameNotInFocus();
    }

    // GuiScreen.handleInput only drains mouse events when isGuiOpen(true) succeeds.
    @Inject(method = "isGuiOpen(Z)Z", at = @At("HEAD"), cancellable = true, require = 1)
    private void fish$allowChatMouseInput(boolean mouseOnly, CallbackInfoReturnable<Boolean> cir) {
        if (mouseOnly && currentScreen == null && imposed_gui_chat != null) {
            cir.setReturnValue(true);
        }
    }

    // The final return follows clearing imposed_gui_chat and skips the no-chat early return.
    @Inject(method = "closeImposedChat", at = @At("TAIL"), require = 1)
    private void fish$restoreGameMouse(CallbackInfo ci) {
        if (currentScreen == null) setIngameFocus();
    }
}
