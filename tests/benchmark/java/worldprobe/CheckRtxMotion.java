package worldprobe;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Compare two five-shot cabin pans against matching high-sample frames. */
public final class CheckRtxMotion {
    private static List<Path> sequence(String dir) throws IOException {
        try (var files = Files.list(Path.of(dir))) {
            var shots = files.filter(p -> p.getFileName().toString().endsWith(".png")).sorted().toList();
            if (shots.size() != 5) throw new AssertionError("Expected five shots in " + dir);
            return shots;
        }
    }

    private static BufferedImage read(Path path) throws IOException {
        var image = ImageIO.read(path.toFile());
        if (image == null) throw new IOException("Unreadable screenshot " + path);
        return image;
    }

    private static double rmse(BufferedImage reference, BufferedImage test) {
        int width = reference.getWidth(), height = reference.getHeight();
        if (test.getWidth() != width || test.getHeight() != height)
            throw new AssertionError("Different framebuffer sizes");
        long error = 0;
        int[] ref = new int[width], row = new int[width];
        for (int y = 0; y < height; y++) {
            reference.getRGB(0, y, width, 1, ref, 0, width);
            test.getRGB(0, y, width, 1, row, 0, width);
            for (int x = 0; x < width; x++) {
                for (int shift = 0; shift <= 16; shift += 8) {
                    int d = ((row[x] >> shift) & 255) - ((ref[x] >> shift) & 255);
                    error += d * d;
                }
            }
        }
        return Math.sqrt(error / (3.0 * width * height));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) throw new IllegalArgumentException("Expected baseline, adaptive and reference screenshot directories");
        var baseline = sequence(args[0]);
        var adaptive = sequence(args[1]);
        var reference = sequence(args[2]);
        double before = 0, after = 0;
        for (int i = 0; i < reference.size(); i++) {
            var ref = read(reference.get(i));
            double old = rmse(ref, read(baseline.get(i)));
            double current = rmse(ref, read(adaptive.get(i)));
            System.out.printf(Locale.ROOT, "Shot %d  RGB RMSE %.5f -> %.5f%n", i + 1, old, current);
            before += old;
            after += current;
        }
        System.out.printf(Locale.ROOT, "Mean  %.5f -> %.5f%n", before / reference.size(), after / reference.size());
        if (after >= before) throw new AssertionError("Adaptive filter did not reduce mean error");
    }
}
