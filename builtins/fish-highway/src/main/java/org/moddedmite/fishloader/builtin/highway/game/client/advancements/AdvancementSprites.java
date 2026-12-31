package org.moddedmite.fishloader.builtin.highway.game.client.advancements;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import net.minecraft.advancements.AdvancementType;
import org.lwjgl.opengl.GL11;

/** Resolve individual GUI sprites on R196, which has no GUI sprite atlas. */
final class AdvancementSprites extends Gui {
    private static final ResourceLocation ACHIEVEMENTS = new ResourceLocation("textures/gui/achievement/achievement_background.png", false);
    private static final ResourceLocation TABS = new ResourceLocation("textures/gui/container/creative_inventory/tabs.png", false);
    private final Minecraft mc;
    private ResourceManager resources;
    private final Map<String, Optional<ResourceLocation>> textures = new HashMap<>();

    AdvancementSprites(Minecraft mc) {
        this.mc = mc;
    }

    private ResourceLocation lookup(String key) {
        String folder = key.equals("window") ? "advancements/" : "sprites/advancements/";
        return texture("minecraft", "gui/" + folder + key);
    }

    private ResourceLocation texture(String namespace, String name) {
        var current = ClientResources.of(mc.getResourceManager());
        if (current != resources) {
            textures.clear();
            resources = current;
        }
        return textures.computeIfAbsent(namespace + ":" + name, ignored -> {
            var id = Identifier.fromNamespaceAndPath(namespace, "textures/" + name + ".png");
            try (var input = current.open(id)) {
                return input.read() == 137 ? Optional.of(new ResourceLocation(namespace, id.getPath(), false)) : Optional.empty();
            } catch (IOException missing) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private void bind(ResourceLocation texture) {
        mc.getTextureManager().bindTexture(texture);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private static void finish() {
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private static void quad(int x, int y, int w, int h, double u, double v, double u1, double v1) {
        var t = Tessellator.instance;
        t.addVertexWithUV(x, y + h, 0, u, v1);
        t.addVertexWithUV(x + w, y + h, 0, u1, v1);
        t.addVertexWithUV(x + w, y, 0, u1, v);
        t.addVertexWithUV(x, y, 0, u, v);
    }

    private boolean sprite(String key, int x, int y, int w, int h) {
        var texture = lookup(key);
        if (texture == null) return false;
        bind(texture);
        Tessellator.instance.startDrawingQuads();
        quad(x, y, w, h, 0, 0, 1, 1);
        Tessellator.instance.draw();
        finish();
        return true;
    }

    void background(AdvancementTab tab, int x, int y) {
        var texture = texture(tab.background().getNamespace(), tab.background().getPath());
        bind(texture == null ? TextureMap.locationBlocksTexture : texture);
        double u = 0, v = 0, u1 = 1, v1 = 1;
        if (texture == null) {
            var tile = tab.tile().getIcon(1, 0);
            u = tile.getMinU();
            v = tile.getMinV();
            u1 = tile.getMaxU();
            v1 = tile.getMaxV();
            GL11.glColor4f(0.62f, 0.62f, 0.62f, 1);
        }
        Tessellator.instance.startDrawingQuads();
        for (int i = -1; i <= 15; i++)
            for (int j = -1; j <= 8; j++) quad(x + i * 16, y + j * 16, 16, 16, u, v, u1, v1);
        Tessellator.instance.draw();
        finish();
    }

    void window(int x, int y) {
        var window = lookup("window");
        bind(window == null ? ACHIEVEMENTS : window);
        if (window != null) {
            drawTexturedModalRect(x, y, 0, 0, 252, 140);
        } else {
            // Use only the outer rail of the native 256 x 202 panel. Leave the canvas transparent.
            for (int offset : new int[]{0, 126}) {
                int u = offset == 0 ? 0 : 130;
                drawTexturedModalRect(x + offset, y, u, 0, 126, 16);
                drawTexturedModalRect(x + offset, y + 16, u, 14, 126, 2);
                drawTexturedModalRect(x + offset, y + 131, u, 193, 126, 9);
            }
            drawTexturedModalRect(x, y + 18, 0, 24, 9, 113);
            drawTexturedModalRect(x + 243, y + 18, 247, 24, 9, 113);
            drawRect(x + 8, y + 17, x + 244, y + 18, 0xff373737);
            drawRect(x + 8, y + 18, x + 9, y + 131, 0xff373737);
            drawRect(x + 243, y + 18, x + 244, y + 132, 0xffffffff);
            drawRect(x + 9, y + 131, x + 243, y + 132, 0xffffffff);
            drawGradientRect(x + 9, y + 18, x + 243, y + 23, 0x55000000, 0);
        }
        finish();
    }

    void tab(int index, boolean selected, int x, int y) {
        String side = index < 8 ? "above" : index < 16 ? "below" : index < 21 ? "left" : "right";
        boolean horizontal = index < 16;
        int slot = horizontal ? index % 8 : (index - 16) % 5;
        String part = horizontal ? (slot == 0 ? "left" : slot == 7 ? "right" : "middle")
                : (slot == 0 ? "top" : slot == 4 ? "bottom" : "middle");
        if (sprite("tab_" + side + "_" + part + (selected ? "_selected" : ""),
                x, y, horizontal ? 28 : 32, horizontal ? 32 : 28)) return;

        // Creative tabs have the same four-pixel overlap. Only the active tab bridges the rail.
        bind(TABS);
        int u = slot == 0 ? 0 : slot == 7 ? 140 : 28;
        int v = selected ? 32 : 0;
        if (horizontal) {
            int clip = selected ? 0 : 4;
            if (index < 8) drawTexturedModalRect(x, y, u, v, 28, 32 - clip);
            else drawTexturedModalRect(x, y + clip, u, v + 64 + clip, 28, 32 - clip);
        } else {
            GL11.glPushMatrix();
            try {
                boolean left = index < 21;
                GL11.glTranslatef(x + (left ? 0 : 32), y + (left ? 28 : 0), 0);
                GL11.glRotatef(left ? -90 : 90, 0, 0, 1);
                drawTexturedModalRect(0, 0, 28, v, 28, selected ? 32 : 28);
            } finally {
                GL11.glPopMatrix();
            }
        }
        finish();
    }

    void frame(int x, int y, boolean obtained, AdvancementType frame) {
        if (sprite(frame.getSerializedName() + "_frame_" + (obtained ? "obtained" : "unobtained"), x, y, 26, 26)) return;
        bind(ACHIEVEMENTS);
        if (obtained) GL11.glColor4f(1, 0.78f, 0.22f, 1);
        if (frame == AdvancementType.GOAL) {
            // Round off the task rim with a stepped outer ring.
            int rim = obtained ? 0xffffce52 : 0xffc6c6c6;
            drawRect(x + 6, y, x + 20, y + 26, 0xff000000);
            drawRect(x + 3, y + 2, x + 23, y + 24, 0xff000000);
            drawRect(x + 2, y + 3, x + 24, y + 23, 0xff000000);
            drawRect(x, y + 6, x + 26, y + 20, 0xff000000);
            drawRect(x + 6, y + 1, x + 20, y + 25, rim);
            drawRect(x + 3, y + 3, x + 23, y + 23, rim);
            drawRect(x + 1, y + 6, x + 25, y + 20, rim);
        } else drawTexturedModalRect(x, y, frame == AdvancementType.CHALLENGE ? 26 : 0, 202, 26, 26);
        // Recess the icon into the native rim so pale items keep a contrasting silhouette.
        int light = obtained ? 0xffffe383 : 0xffe2e2e2;
        int shade = obtained ? 0xff75440c : 0xff525252;
        drawRect(x + 4, y + 4, x + 22, y + 22, light);
        drawRect(x + 4, y + 4, x + 21, y + 21, shade);
        drawGradientRect(x + 5, y + 5, x + 21, y + 21,
                obtained ? 0xffac6d13 : 0xff777777, obtained ? 0xffd89b27 : 0xff999999);
        finish();
    }

    // 26.4 title_box and box_* use a 200 x 26 nine-slice with a ten-pixel border.
    // Clip the two progress colors at the same coordinate without inserting a second border.
    void box(String key, int x, int y, int w, int h, int from, int to) {
        if (from >= to) return;
        var texture = lookup(key);
        if (texture == null) {
            bevel(key, x, y, w, h, from, to);
            return;
        }
        bind(texture);
        var t = Tessellator.instance;
        t.startDrawingQuads();
        int[] dx = {0, 10, w - 10, w}, dy = {0, 10, h - 10, h};
        int[] us = {0, 10, 190, 200}, vs = {0, 10, 16, 26};
        for (int i = 0; i < 3; i++) {
            int a = Math.max(from, dx[i]), b = Math.min(to, dx[i + 1]);
            if (b <= a) continue;
            for (int j = 0; j < 3; j++) {
                for (int yy = dy[j]; yy < dy[j + 1]; yy += vs[j + 1] - vs[j]) {
                    int height = Math.min(vs[j + 1] - vs[j], dy[j + 1] - yy);
                    int u = us[i] + a - dx[i];
                    quad(x + a, y + yy, b - a, height, u / 200.0, vs[j] / 26.0,
                            (u + b - a) / 200.0, (vs[j] + height) / 26.0);
                }
            }
        }
        t.draw();
        finish();
    }

    private static void bevel(String key, int x, int y, int w, int h, int from, int to) {
        boolean gold = key.equals("box_obtained"), body = key.equals("title_box");
        int light = body ? 0xff555555 : gold ? 0xffffd763 : 0xffb8b8b8;
        int dark = body ? 0xff303030 : gold ? 0xff6f3c08 : 0xff393939;
        int fill = body ? 0xff202020 : gold ? 0xffa76b09 : 0xff666666;
        int a = x + from, b = x + to;
        int l = Math.max(a, x + 1), r = Math.min(b, x + w - 1);
        drawRect(a, y + 2, b, y + h - 2, 0xff000000);
        drawRect(l, y + 1, r, y + h - 1, 0xff000000);
        drawRect(Math.max(a, x + 2), y, Math.min(b, x + w - 2), y + h, 0xff000000);
        drawRect(l, y + 2, r, y + h - 2, dark);
        drawRect(Math.max(a, x + 2), y + 1, Math.min(b, x + w - 2), y + h - 1, light);
        drawRect(l, y + 2, Math.min(b, x + w - 2), y + h - 2, light);
        drawRect(Math.max(a, x + 2), y + 2, Math.min(b, x + w - 2), y + h - 2, fill);
        drawRect(Math.max(a, x + 2), y + h - 2, Math.min(b, x + w - 2), y + h - 1, dark);
    }
}
