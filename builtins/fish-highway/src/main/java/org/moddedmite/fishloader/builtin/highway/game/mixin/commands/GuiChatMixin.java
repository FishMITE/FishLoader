package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import net.minecraft.ChatClickData;
import net.minecraft.GuiChat;
import net.minecraft.GuiScreen;
import net.minecraft.GuiTextField;
import net.minecraft.client.gui.components.CommandSuggestions;
import org.lwjgl.input.Mouse;
import org.moddedmite.fishloader.builtin.highway.game.commands.TestNoticeChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiChat.class)
public abstract class GuiChatMixin extends GuiScreen {
    @Shadow
    protected GuiTextField inputField;

    @Unique
    private CommandSuggestions fish$commandSuggestions;

    @Unique
    private int fish$lastMouseX;

    @Unique
    private int fish$lastMouseY;

    @ModifyConstant(method = "initGui", constant = @Constant(intValue = 100))
    private int fish$expandChatLimit(int original) {
        return 256;
    }

    @Inject(method = "initGui", at = @At("RETURN"))
    private void fish$initCommandSuggestions(CallbackInfo ci) {
        this.fish$commandSuggestions = new CommandSuggestions(
                this.mc,
                this,
                this.inputField,
                this.fontRenderer,
                false,
                false,
                1,
                10,
                true,
                0xD0000000
        );
        this.fish$commandSuggestions.setAllowHiding(false);
        this.fish$commandSuggestions.setAllowSuggestions(false);
        this.fish$commandSuggestions.updateCommandInfo();
    }

    @Inject(method = "keyTyped", at = @At("HEAD"), cancellable = true)
    private void fish$onKeyTypedHead(char typedChar, int keyCode, CallbackInfo ci) {
        if (this.fish$commandSuggestions != null && this.fish$commandSuggestions.keyPressed(keyCode)) {
            ci.cancel();
        }
    }

    @Inject(method = "keyTyped", at = @At("RETURN"))
    private void fish$onKeyTypedReturn(char typedChar, int keyCode, CallbackInfo ci) {
        if (this.fish$commandSuggestions != null) {
            this.fish$commandSuggestions.checkInputChanged();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void fish$onMouseClicked(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (this.fish$commandSuggestions != null && this.fish$commandSuggestions.mouseClicked(mouseX, mouseY, button)) {
            ci.cancel();
            return;
        }
        if (button == 0 && this.mc != null && this.mc.ingameGUI != null) {
            ChatClickData click = this.mc.ingameGUI.getChatGUI().func_73766_a(Mouse.getEventX(), Mouse.getEventY());
            if (TestNoticeChat.handleClick(this.mc, click, Mouse.getEventX(), Mouse.getEventY())) {
                ci.cancel();
            }
        }
    }

    @Redirect(
            method = "handleMouseInput",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I")
    )
    private int fish$onMouseWheel() {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && this.fish$commandSuggestions != null
                && this.fish$commandSuggestions.mouseScrolled(this.fish$lastMouseX, this.fish$lastMouseY, wheel)) {
            return 0;
        }
        return wheel;
    }

    @Inject(method = "drawScreen", at = @At("RETURN"))
    private void fish$renderCommandSuggestions(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        this.fish$lastMouseX = mouseX;
        this.fish$lastMouseY = mouseY;
        if (this.fish$commandSuggestions != null) {
            this.fish$commandSuggestions.render(mouseX, mouseY);
        }
    }
}
