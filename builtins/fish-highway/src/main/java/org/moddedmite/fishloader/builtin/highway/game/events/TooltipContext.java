package org.moddedmite.fishloader.builtin.highway.game.events;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.FontRenderer;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import net.minecraft.Tessellator;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.lwjgl.opengl.GL11;
import net.minecraft.Slot;

/** Creative search builds the lines itself and bypasses GuiContainer's item overload. */
public interface TooltipContext {
    // The recursive native wrapper can loop forever when even one glyph is wider
    // than the requested width. Always advance by at least one Unicode code point.
    static List<String> wrap(List<String> lines, FontRenderer font, int limit) {
        if (limit <= 0) return lines;
        var result = new ArrayList<String>();
        for (String line : lines) {
            String formats = "";
            int start = 0;
            while (start < line.length()) {
                int end = start, space = -1;
                boolean glyph = false;
                while (end < line.length()) {
                    int next = line.offsetByCodePoints(end, 1);
                    if (line.charAt(end) == '§' && next < line.length()) {
                        end = next + 1;
                        continue;
                    }
                    if (line.charAt(end) == ' ' && glyph) space = end;
                    if (glyph && font.getStringWidth(formats + line.substring(start, next)) > limit) break;
                    glyph = true;
                    end = next;
                }
                if (end < line.length() && space > start) end = space;
                var part = line.substring(start, end);
                result.add(formats + part);
                for (int i = 0; i + 1 < part.length(); i++) {
                    if (part.charAt(i) != '§') continue;
                    char code = Character.toLowerCase(part.charAt(++i));
                    if (code == 'r') formats = "";
                    else if (Character.digit(code, 16) >= 0) formats = "§" + code;
                    else if (formats.indexOf(code) < 0) formats += "§" + code;
                }
                start = end < line.length() && line.charAt(end) == ' ' ? end + 1 : end;
            }
            if (line.isEmpty()) result.add(line);
        }
        return result;
    }

    static void background(Minecraft mc, Identifier id, RenderTooltipEvent.Positioned bounds) {
        int x = bounds.getX() - 4, y = bounds.getY() - 4;
        int right = x + bounds.getWidth() + 8, bottom = y + bounds.getHeight() + 8;
        GL11.glPushAttrib(GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            mc.getTextureManager().bindTexture(new ResourceLocation(id.getNamespace(), id.getPath(), false));
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1, 1, 1, 1);
            var t = Tessellator.instance;
            t.startDrawingQuads();
            t.addVertexWithUV(x, bottom, 300, 0, 1);
            t.addVertexWithUV(right, bottom, 300, 1, 1);
            t.addVertexWithUV(right, y, 300, 1, 0);
            t.addVertexWithUV(x, y, 300, 0, 0);
            t.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    void highway$withItem(ItemStack stack, Slot slot, Runnable draw);
}
