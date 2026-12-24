package worldprobe;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Check a single five-shot Cornell photo run after the client has finished writing PNGs. */
public final class CheckRtxRoom {
    public static void main(String[] args) throws IOException {
        if (args.length != 1) throw new IllegalArgumentException("Expected a Cornell screenshots directory");
        try (var files = Files.list(Path.of(args[0]))) {
            var shots = files.filter(p -> p.getFileName().toString().endsWith(".png")).sorted().toList();
            if (shots.size() != 5) throw new AssertionError("Expected five Cornell screenshots, got " + shots.size());
            int width = 0, height = 0;
            for (int i = 0; i < shots.size(); i++) {
                Path path = shots.get(i);
                var image = ImageIO.read(path.toFile());
                if (image == null) throw new IOException("Unreadable screenshot " + path);
                if (i == 0) {
                    width = image.getWidth();
                    height = image.getHeight();
                }
                if (width != image.getWidth() || height != image.getHeight())
                    throw new AssertionError("Framebuffer size changed at " + path);
                int lit = 0, first = -1;
                int[] row = new int[width];
                for (int y = 0; y < height; y++) {
                    image.getRGB(0, y, width, 1, row, 0, width);
                    for (int x = 0; x < width; x++) {
                        if ((row[x] & 0xffffff) == 0) continue;
                        if (first < 0) first = y * width + x;
                        lit++;
                    }
                }
                System.out.printf(Locale.ROOT, "%s lit %d/%d%n", path.getFileName(), lit, width * height);
                if (i == 2 && lit != 0)
                    throw new AssertionError("Light in sealed room at (" + first % width + ", " + first / width + ")");
                if (i != 2 && lit < width * height / 4)
                    throw new AssertionError("Open skylight too dark in " + path);
            }
        }
    }
}
