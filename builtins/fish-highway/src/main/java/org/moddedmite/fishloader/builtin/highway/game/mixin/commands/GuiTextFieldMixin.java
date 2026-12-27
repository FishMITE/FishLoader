package org.moddedmite.fishloader.builtin.highway.game.mixin.commands;

import java.util.function.BiFunction;
import javax.annotation.Nullable;
import net.minecraft.FontRenderer;
import net.minecraft.GuiTextField;
import org.moddedmite.fishloader.builtin.highway.game.commands.client.TextFieldHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiTextField.class)
public abstract class GuiTextFieldMixin implements TextFieldHooks {
    @Shadow @Final private FontRenderer fontRenderer;
    @Shadow @Final private int xPos;
    @Shadow @Final private int yPos;
    @Shadow @Final private int height;
    @Shadow private String text;
    @Shadow private int lineScrollOffset;
    @Shadow private int cursorPosition;
    @Shadow private boolean enableBackgroundDrawing;

    @Shadow public abstract int getWidth();
    @Shadow public abstract boolean getVisible();

    @Unique @Nullable private BiFunction<String, Integer, String> fish$formatter;
    @Unique @Nullable private String fish$suggestion;

    @Override
    public void fish$setFormatter(@Nullable BiFunction<String, Integer, String> formatter) {
        this.fish$formatter = formatter;
    }

    @Override
    public void fish$setSuggestion(@Nullable String suggestion) {
        this.fish$suggestion = suggestion;
    }

    @Override
    public int fish$getScreenX(int charIndex) {
        int baseX = this.enableBackgroundDrawing ? this.xPos + 4 : this.xPos;
        if (this.text == null || charIndex <= this.lineScrollOffset) {
            return baseX;
        }
        int safeEnd = Math.min(charIndex, this.text.length());
        int safeStart = Math.min(this.lineScrollOffset, safeEnd);
        return baseX + this.fontRenderer.getStringWidth(this.text.substring(safeStart, safeEnd));
    }

    @Override
    public int fish$getInnerWidth() {
        return this.getWidth();
    }

    @Unique
    private String fish$applyFormat(String segment, int offset) {
        if (this.fish$formatter == null || segment == null || segment.isEmpty()) {
            return segment;
        }
        String formatted = this.fish$formatter.apply(segment, offset);
        return formatted != null ? formatted : segment;
    }

    @ModifyArg(
            method = "drawTextBox",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/FontRenderer;drawStringWithShadow(Ljava/lang/String;III)I", ordinal = 0),
            index = 0
    )
    private String fish$formatBeforeCursor(String segment) {
        return this.fish$applyFormat(segment, this.lineScrollOffset);
    }

    @ModifyArg(
            method = "drawTextBox",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/FontRenderer;drawStringWithShadow(Ljava/lang/String;III)I", ordinal = 1),
            index = 0
    )
    private String fish$formatAfterCursor(String segment) {
        return this.fish$applyFormat(segment, this.cursorPosition);
    }

    @Inject(method = "drawTextBox", at = @At("RETURN"))
    private void fish$drawInlineSuggestion(CallbackInfo ci) {
        if (!this.getVisible() || this.fish$suggestion == null || this.fish$suggestion.isEmpty()) {
            return;
        }
        if (this.text == null || this.cursorPosition != this.text.length()) {
            return;
        }
        String visible = this.fontRenderer.trimStringToWidth(this.text.substring(Math.min(this.lineScrollOffset, this.text.length())), this.getWidth());
        int textWidth = this.fontRenderer.getStringWidth(visible);
        int remainingWidth = this.getWidth() - textWidth;
        if (remainingWidth <= 0) {
            return;
        }
        String suffix = this.fontRenderer.trimStringToWidth(this.fish$suggestion, remainingWidth);
        if (suffix.isEmpty()) {
            return;
        }
        int drawX = (this.enableBackgroundDrawing ? this.xPos + 4 : this.xPos) + textWidth;
        int drawY = this.enableBackgroundDrawing ? this.yPos + (this.height - 8) / 2 : this.yPos;
        this.fontRenderer.drawStringWithShadow(suffix, drawX, drawY, 0xFF808080);
    }
}
