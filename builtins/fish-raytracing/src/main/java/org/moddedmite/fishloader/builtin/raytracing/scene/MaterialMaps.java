package org.moddedmite.fishloader.builtin.raytracing.scene;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/** Slot zero stores flags. Each other slot contains tangent XY, roughness, metalness (low byte first). */
public final class MaterialMaps {
    public static final int SIZE = 32;
    private final int[] words = new int[32 * SIZE * SIZE];

    // Decode only the first square frame. Bound the work before allocating a raster.
    public static BufferedImage read(InputStream input) throws IOException {
        var reader = ImageIO.getImageReadersByFormatName("png").next();
        try (var stream = new MemoryCacheImageInputStream(input)) {
            reader.setInput(stream, true, true);
            int size = reader.getWidth(0), height = reader.getHeight(0);
            if (size > 1024 || height > 16384 || height % size != 0)
                throw new IOException("Expected a square sprite or vertical strip, up to 1024 px wide");
            var params = reader.getDefaultReadParam();
            params.setSourceRegion(new java.awt.Rectangle(size, size));
            return reader.read(0, params);
        } finally {
            reader.dispose();
        }
    }

    public void add(int id, BufferedImage color, BufferedImage normal, BufferedImage orm) {
        if (id < 1 || id > 30 || id == 15) throw new IllegalArgumentException("Invalid material ID");
        words[id] = (normal != null || color != null ? 1 : 0) | (orm != null ? 2 : 0);
        int step = color == null ? 1 : Math.max(1, SIZE / color.getWidth());
        boolean glossy = id >= 16 && id <= 26 || id == 28;
        float scale = id == 23 ? .045f : glossy ? .08f : .42f;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int xy = 0x8080;
            if (normal != null) {
                int rgb = sample(normal, x, y);
                xy = (rgb >> 16 & 255) | (rgb & 0xff00);
            } else if (color != null) {
                // Dark mortar and grain give a small relief. Keep metal reflections legible.
                float dx = luma(color, x - step, y) - luma(color, x + step, y);
                float dy = luma(color, x, y + step) - luma(color, x, y - step);
                xy = (128 + Math.round(scale * dx)) | ((128 + Math.round(scale * dy)) << 8);
            }
            int surface = orm == null ? 0 : sample(orm, x, y);
            words[(id * SIZE + y) * SIZE + x] = xy | ((surface & 0xff00) << 8) | (surface << 24);
        }
    }

    private static int sample(BufferedImage image, int x, int y) {
        return image.getRGB(((x & (SIZE - 1)) * 2 + 1) * image.getWidth() / (2 * SIZE),
                ((y & (SIZE - 1)) * 2 + 1) * image.getHeight() / (2 * SIZE));
    }

    private static float luma(BufferedImage image, int x, int y) {
        int rgb = sample(image, x, y);
        return .21f * (rgb >> 16 & 255) + .72f * (rgb >> 8 & 255) + .07f * (rgb & 255);
    }

    /** Hand off once. The renderer retains the array across frame slots. */
    public int[] words() { return words; }
}
