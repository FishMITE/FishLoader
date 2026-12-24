package org.moddedmite.fishloader.builtin.raytracing.scene;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

/** Slot zero stores flags. Each other slot contains tangent XY, roughness, metalness (low byte first). */
public final class MaterialMaps {
    public static final int SIZE = 32;
    private static final int PLANE = 32 * SIZE * SIZE;
    private final int[] words;
    private final int detail;

    public MaterialMaps() { this(false); }

    public MaterialMaps(boolean pbr) { this(pbr, SIZE); }

    public MaterialMaps(boolean pbr, int size) {
        detail = pbr && (size == 64 || size == 128) ? size : SIZE;
        // Both old layouts remain valid prefixes. Near-field planes are optional.
        int extra = detail > SIZE ? 3 * 32 * detail * detail : 0;
        words = new int[pbr ? 3 * PLANE + extra : PLANE];
    }

    public int resolution() { return detail; }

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

    /** RTX auxiliary planes are AO/F0 code/emission and straight RGBA emissive color.
     * ORM takes priority over the specular convention. An explicit emissive map
     * overrides the specular alpha channel, including black (non-emissive) texels. */
    public void addPbr(int id, BufferedImage color, BufferedImage normal, BufferedImage orm,
                       BufferedImage specular, BufferedImage emissive) {
        if (words.length < 3 * PLANE) throw new IllegalStateException("Missing RTX planes");
        add(id, color, normal, orm);
        boolean spec = orm == null && specular != null;
        words[id] |= 4 | (spec ? 8 : 0) | (emissive != null ? 16 : 0);
        boolean height = normal != null && normal.getColorModel().hasAlpha();
        writePbr(id,normal,orm,spec ? specular : null,emissive,height,0,SIZE);
        if (detail > SIZE)
            writePbr(id,normal,orm,spec ? specular : null,emissive,height,3 * PLANE,detail);
    }

    private void writePbr(int id, BufferedImage normal, BufferedImage orm, BufferedImage specular,
                          BufferedImage emissive, boolean height, int base, int size) {
        int plane = 32 * size * size;
        int minHeight = 255, maxHeight = 0;
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
            int index = base + (id * size + y) * size + x;
            int n = normal == null ? 0 : sample(normal,x,y,size);
            int o = orm == null ? 0 : sample(orm,x,y,size);
            int xy = normal == null ? words[(id * SIZE + y * SIZE / size) * SIZE + x * SIZE / size] & 65535
                    : ((n >>> 16) & 255) | (n & 0xff00);
            int ao = orm == null ? 255 : (o >>> 16) & 255;
            int surface = ((o & 0xff00) << 8) | (o << 24);
            int code = 0, glow = 0;
            if (specular != null) {
                int s = sample(specular,x,y,size);
                surface = (255 - ((s >>> 16) & 255)) << 16;
                code = (s >>> 8) & 255;
                if ((s >>> 24) != 255) glow = s >>> 24;
                if (normal != null) ao = n & 255;
            }
            int e = emissive == null ? 0 : sample(emissive,x,y,size);
            if (emissive != null) glow = 0;
            int h = height ? n >>> 24 : 0;
            minHeight = Math.min(minHeight,h);
            maxHeight = Math.max(maxHeight,h);
            words[index] = xy | surface;
            words[plane + index] = ao | (code << 8) | (glow << 16) | (h << 24);
            words[2 * plane + index] = (e & 0xff00ff00) | ((e >>> 16) & 255) | ((e & 255) << 16);
        }
        if (minHeight < maxHeight) words[id] |= 32;
    }

    private static int sample(BufferedImage image,int x,int y,int size) {
        return image.getRGB((2*x+1)*image.getWidth()/(2*size),(2*y+1)*image.getHeight()/(2*size));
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
