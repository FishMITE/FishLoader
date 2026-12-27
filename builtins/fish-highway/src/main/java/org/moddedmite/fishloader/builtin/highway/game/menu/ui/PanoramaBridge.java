package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import net.minecraft.GuiMainMenu;
import net.minecraft.Minecraft;
import org.lwjgl.opengl.GL11;

import java.lang.ref.WeakReference;

/**
 * Synchronizes the title screen panorama across Options and all its sub-screens
 * whenever no world is loaded, reusing the active GuiMainMenu instance so the
 * rotation stays continuous and LWJGL3/Vulkan skybox transforms remain intact.
 */
public interface PanoramaBridge {
    void fish$renderPanorama(int mouseX, int mouseY, float partialTick);

    void fish$tickPanorama();

    final class Holder {
        private static WeakReference<GuiMainMenu> active = new WeakReference<>(null);

        private Holder() {}

        public static void track(GuiMainMenu menu) {
            if (menu != null) {
                active = new WeakReference<>(menu);
            }
        }

        public static boolean render(Minecraft mc, int width, int height, int mouseX, int mouseY, float partialTick) {
            if (mc == null || mc.theWorld != null) return false;
            GuiMainMenu menu = active.get();
            if (!(menu instanceof PanoramaBridge bridge)) return false;
            int prevW = menu.width;
            int prevH = menu.height;
            menu.width = width;
            menu.height = height;
            try {
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                bridge.fish$renderPanorama(mouseX, mouseY, partialTick);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
            } finally {
                menu.width = prevW;
                menu.height = prevH;
            }
            return true;
        }

        public static void tick(Minecraft mc) {
            if (mc == null || mc.theWorld != null) return;
            GuiMainMenu menu = active.get();
            if (menu instanceof PanoramaBridge bridge) {
                bridge.fish$tickPanorama();
            }
        }
    }
}
