package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.EnumOptions;
import net.minecraft.GameSettings;
import net.minecraft.GuiButton;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

/**
 * Native widgets.png-textured slider matching VideoScreen's FpsSlider style,
 * supporting any float EnumOptions with custom width and live GameSettings updates.
 */
public final class OptionSlider extends GuiButton {
    private final GameSettings settings;
    private final EnumOptions option;
    public float sliderValue;
    public boolean dragging;

    public OptionSlider(int id, int x, int y, int width, GameSettings settings, EnumOptions option) {
        super(id, x, y, width, 20, settings.getKeyBinding(option));
        this.settings = settings;
        this.option = option;
        this.sliderValue = clamp(settings.getOptionFloatValue(option));
    }

    public void refreshLabel() {
        this.sliderValue = clamp(settings.getOptionFloatValue(option));
        this.displayString = settings.getKeyBinding(option);
    }

    @Override
    protected int getHoverState(boolean hovered) {
        return 0;
    }

    @Override
    protected void mouseDragged(Minecraft mc, int mouseX, int mouseY) {
        if (!drawButton) return;
        if (dragging) {
            updateValue(mouseX);
        }
        int handleX = xPosition + (int) (sliderValue * (width - 8));
        boolean hover = dragging || (mouseX >= xPosition && mouseY >= yPosition
                && mouseX < xPosition + width && mouseY < yPosition + height);
        int v = hover ? 86 : 66;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawTexturedModalRect(handleX, yPosition, 0, v, 4, 20);
        drawTexturedModalRect(handleX + 4, yPosition, 196, v, 4, 20);
    }

    @Override
    public boolean mousePressed(Minecraft mc, int mouseX, int mouseY) {
        if (super.mousePressed(mc, mouseX, mouseY)) {
            dragging = true;
            updateValue(mouseX);
            return true;
        }
        return false;
    }

    @Override
    public void mouseReleased(int mouseX, int mouseY) {
        dragging = false;
    }

    private void updateValue(int mouseX) {
        sliderValue = clamp((float) (mouseX - (xPosition + 4)) / (float) Math.max(1, width - 8));
        settings.setOptionFloatValue(option, sliderValue);
        displayString = settings.getKeyBinding(option);
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
