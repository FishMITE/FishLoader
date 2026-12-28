package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import net.minecraft.*;
import org.lwjgl.opengl.GL11;
import org.moddedmite.fishloader.builtin.highway.api.AdvancementDefinition;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementPacks;
import org.moddedmite.fishloader.builtin.highway.game.advancements.AdvancementSync;

/** A separate queue keeps native achievement notifications intact. */
public final class AdvancementToast extends Gui {
    private static final ResourceLocation PANEL = new ResourceLocation("textures/gui/achievement/achievement_background.png", false);
    private static final int LIFETIME = 5000;
    private AdvancementSync connection;
    private AdvancementDefinition.Display display;
    private ItemStack icon;
    private long start;
    private Object definitions;

    public boolean update(AdvancementSync sync, long now) {
        var current = AdvancementPacks.definitions();
        if (sync != connection || definitions != current || now - start >= LIFETIME) {
            definitions = current;
            connection = sync;
            display = null;
            icon = null;
        }
        if (sync == null) return false;
        if (display == null) {
            var id = sync.pollToast();
            if (id == null || !current.containsKey(id)) return false;
            display = current.get(id).display();
            icon = AdvancementTab.icon(id);
            start = now;
        }
        return true;
    }

    public void draw(Minecraft mc, RenderItem renderer, int width, int y, long now) {
        long age = now - start;
        double slide = Math.clamp(Math.min(age, LIFETIME - age) / 300.0, 0.0, 1.0);
        int x = width - (int)(160 * slide * slide);
        var font = mc.fontRenderer;
        String heading = I18n.getString("advancements.toast." + display.frame().key());
        int color = display.frame() == AdvancementDefinition.Frame.CHALLENGE ? 0xffff55ff : 0xffffff00;
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glColor4f(1, 1, 1, 1);
        try {
            mc.getTextureManager().bindTexture(PANEL);
            drawTexturedModalRect(x, y, 96, 202, 160, 32);
            font.drawString(font.trimStringToWidth(heading, 125), x + 30, y + 7, color);
            font.drawString(font.trimStringToWidth(display.title(), 125), x + 30, y + 18, 0xffffffff);
            RenderHelper.enableGUIStandardItemLighting();
            renderer.renderItemAndEffectIntoGUI(font, mc.getTextureManager(), icon, x + 8, y + 8);
        } finally {
            RenderHelper.disableStandardItemLighting();
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
        }
    }
}
