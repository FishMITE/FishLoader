import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Standalone generator for the gallery reload test. Only auxiliary maps, no game assets. */
final class MaterialFixture {
    private static void put(ZipOutputStream out, String path, byte[] data) throws IOException {
        var entry = new ZipEntry(path);
        entry.setTime(0);
        out.putNextEntry(entry);
        out.write(data);
        out.closeEntry();
    }

    private static byte[] map(boolean normal, int roughness, int metal, int row) throws IOException {
        var image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int dx = (x + (y / row % 2) * 16) % 32, dy = y % row;
            int edge = Math.min(Math.min(dx, 31 - dx), Math.min(dy, row - 1 - dy));
            int bevel = row == 32 ? 22 : 34;
            int u = 128 + (dx == 0 ? -bevel : dx == 31 ? bevel : 0);
            int v = 128 + (dy == 0 ? bevel : dy == row - 1 ? -bevel : 0);
            int grain = (int) Math.round(6 * Math.sin(y * 1.4 + x * .14));
            int rough = edge == 0 ? 180 : roughness + grain;
            image.setRGB(x, y, normal ? u << 16 | v << 8 | 255 : 0xff0000 | rough << 8 | metal);
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    private static void sprite(ZipOutputStream out, String id, int roughness, int metal, int row) throws IOException {
        String prefix = "assets/minecraft/textures/blocks/" + id;
        put(out, prefix + "_n.png", map(true, roughness, metal, row));
        put(out, prefix + "_orm.png", map(false, roughness, metal, row));
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createDirectories(Path.of("build/reports/vulkan/h51"));
        try (var out = new ZipOutputStream(Files.newOutputStream(dir.resolve("Fish-PBR-Demo.zip")))) {
            put(out, "pack.png", map(false, 66, 174, 8));
            put(out, "pack.mcmeta", """
                    {"pack":{"pack_format":1,"description":"FishLoader material map demo"}}
                    """.getBytes(StandardCharsets.UTF_8));
            sprite(out, "copper_block", 105, 255, 32);
            sprite(out, "iron_block", 184, 255, 32);
            sprite(out, "gold_block", 65, 255, 32);
            sprite(out, "silver_block", 33, 255, 32);
            sprite(out, "planks_oak", 102, 0, 8);
            sprite(out, "brick", 180, 0, 8);
            sprite(out, "obsidian", 45, 0, 32);
        }
    }
}
