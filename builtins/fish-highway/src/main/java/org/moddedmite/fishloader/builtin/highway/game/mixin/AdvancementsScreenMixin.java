package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.lwjgl.input.Mouse;
import org.moddedmite.fishloader.builtin.highway.game.client.advancements.AdvancementsScreen;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep every existing GuiAchievements entry point and MITE's view-mode rules. */
@Mixin(GuiAchievements.class)
public abstract class AdvancementsScreenMixin extends GuiScreen {
    @Shadow protected abstract boolean hasAchievementUnlocked(Achievement achievement);
    @Shadow protected abstract boolean canUnlockAchievement(Achievement achievement);
    @Shadow public abstract String getTakenByText(Achievement achievement);
    @Shadow public abstract void updateViewModeButtonState();
    @Unique private AdvancementsScreen highway$screen;

    @Inject(method = "initGui", at = @At("RETURN"))
    private void highway$init(CallbackInfo ci) {
        highway$screen = new AdvancementsScreen(mc, fontRenderer, width, height,
                this::hasAchievementUnlocked, this::canUnlockAchievement, this::getTakenByText);
        for (int i = 0; i < buttonList.size(); i++) {
            var button = (GuiButton)buttonList.get(i);
            if (button.id == 1) buttonList.set(i, new GuiButton(1, 0, 0, 200, 20, button.displayString));
        }
        highway$layoutFooter();
    }

    @Unique private void highway$layoutFooter() {
        GuiButton mode = null, done = null;
        for (Object value : buttonList) {
            var button = (GuiButton)value;
            if (button.id == 1) done = button;
            if (button.id == 2) mode = button;
        }
        int y = highway$screen.footerY();
        if (mode != null) {
            mode.drawButton &= highway$screen.nativePage();
            mode.xPosition = (width - 284) / 2;
            mode.yPosition = y;
        }
        if (done != null) {
            done.xPosition = (width - 200) / 2 + (mode != null && mode.drawButton ? 42 : 0);
            done.yPosition = y;
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void highway$draw(int x, int y, float partial, CallbackInfo ci) {
        ci.cancel();
        drawDefaultBackground();
        highway$screen.draw(x, y);
        super.drawScreen(x, y, partial);
        highway$screen.drawTooltip(x, y);
    }

    @Inject(method = "updateScreen", at = @At("HEAD"), cancellable = true)
    private void highway$update(CallbackInfo ci) {
        if (highway$screen.tick()) {
            updateViewModeButtonState();
            highway$layoutFooter();
        }
        ci.cancel();
    }

    @Override public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) highway$screen.scroll(Integer.signum(wheel), isShiftKeyDown());
    }

    @Override protected void mouseClicked(int x, int y, int button) {
        if (button == 0 && highway$screen.click(x, y)) {
            updateViewModeButtonState();
            highway$layoutFooter();
            return;
        }
        super.mouseClicked(x, y, button);
    }

    @Override protected void mouseClickMove(int x, int y, int button, long time) {
        if (button == 0) highway$screen.drag(x, y);
        super.mouseClickMove(x, y, button, time);
    }

    @Override protected void mouseMovedOrUp(int x, int y, int button) {
        if (button == 0) highway$screen.release();
        super.mouseMovedOrUp(x, y, button);
    }
}
