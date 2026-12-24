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

    private static byte[] rtxMap(boolean emission) throws IOException {
        var image = new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        for (int y=0; y<32; y++) for (int x=0; x<32; x++) {
            // Alternating gold and dielectric strips, plus a small cyan cross.
            int spec = x < 16 ? 0xffe6e700 : 0xff400a00;
            boolean cross = (Math.abs(x-16) < 2 && Math.abs(y-16) < 9)
                    || (Math.abs(y-16) < 2 && Math.abs(x-16) < 9);
            image.setRGB(x,y,emission ? (cross ? 0xff25ddff : 0) : spec);
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image,"png",bytes);
        return bytes.toByteArray();
    }

    private static byte[] relief() throws IOException {
        var image = new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        for (int y=0;y<128;y++) for (int x=0;x<128;x++) {
            int u = x%16, v = y%16;
            int h = u<2 || v<2 ? 40 : 255;
            int nx = u==2 ? 72 : u==15 ? 184 : 128;
            int ny = v==2 ? 184 : v==15 ? 72 : 128;
            image.setRGB(x,y,(h<<24)|(nx<<16)|(ny<<8)|255);
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image,"png",bytes);
        return bytes.toByteArray();
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && args[0].equals("relief")) {
            Path dir = Files.createDirectories(Path.of("build/reports/vulkan/h13-d"));
            try (var out = new ZipOutputStream(Files.newOutputStream(dir.resolve("Fish-Relief.zip")))) {
                put(out,"pack.mcmeta", """
                        {"pack":{"pack_format":1,"description":"FishLoader 128px height probe"}}
                        """.getBytes(StandardCharsets.UTF_8));
                for (String id : new String[]{"gold_block","iron_block","obsidian","planks_oak"})
                    put(out,"assets/minecraft/textures/blocks/"+id+"_n.png",relief());
            }
            return;
        }
        if (args.length == 1 && args[0].equals("rtx")) {
            Path dir = Files.createDirectories(Path.of("build/reports/vulkan/h13-b"));
            try (var out = new ZipOutputStream(Files.newOutputStream(dir.resolve("Fish-RTX-PBR.zip")))) {
                put(out,"pack.mcmeta", """
                        {"pack":{"pack_format":1,"description":"FishLoader RTX material probe"}}
                        """.getBytes(StandardCharsets.UTF_8));
                String blocks = "assets/minecraft/textures/blocks/";
                put(out,blocks+"gold_block_s.png",rtxMap(false));
                put(out,blocks+"gold_block_n.png",map(true,60,255,32));
                put(out,blocks+"obsidian_e.png",rtxMap(true));
                sprite(out,"iron_block",184,255,32);
                put(out,blocks+"iron_block_s.png",rtxMap(false));
            }
            return;
        }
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
