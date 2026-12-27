package org.moddedmite.fishloader.builtin.highway.game.menu.ui;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** Load visible icons from their own mod roots. Textures live only while the list is open. */
final class ModIcons {
    private final Map<ModListModel.Entry, Integer> textures = new HashMap<>();

    boolean draw(ModListModel.Entry entry, int x, int y, int size) {
        int texture = textures.computeIfAbsent(entry, ModIcons::load);
        if (texture == 0) return false;
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        ModernChrome.drawIconQuad(x, y, size, size);
        return true;
    }

    private static int load(ModListModel.Entry entry) {
        try {
            var icon = entry.metadata().getIconPath(64).orElse("");
            if (icon.isBlank() || icon.startsWith("/") || icon.contains("..") || icon.contains("\\")) return 0;
            var file = entry.mod().findPath(icon).orElse(null);
            if (file == null || !Files.isRegularFile(file) || Files.size(file) > 4_194_304) return 0;
            try (var stream = Files.newInputStream(file); var input = new MemoryCacheImageInputStream(stream)) {
                var readers = ImageIO.getImageReaders(input);
                if (!readers.hasNext()) return 0;
                var reader = readers.next();
                try {
                    reader.setInput(input);
                    if (reader.getWidth(0) > 1024 || reader.getHeight(0) > 1024) return 0;
                    return new DynamicTexture(reader.read(0)).getGlTextureId();
                } finally {
                    reader.dispose();
                }
            }
        } catch (IOException | RuntimeException ignored) {
            return 0;
        }
    }

    void clear() {
        for (int texture : textures.values()) if (texture != 0) GL11.glDeleteTextures(texture);
        textures.clear();
    }
}
