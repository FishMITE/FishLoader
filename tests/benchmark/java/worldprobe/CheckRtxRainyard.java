package worldprobe;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Five fixed-exposure PNGs per directory. Compare displayed values, not linear energy. */
public final class CheckRtxRainyard {
    private record Shot(double groundRed, double groundGreen, double groundBlue, double center) {}

    private static Shot[] read(String folder) throws IOException {
        var result = new Shot[5];
        try (var files = Files.list(Path.of(folder))) {
            var paths = files.filter(p -> p.toString().endsWith(".png")).sorted().toList();
            require(paths.size() == result.length, "Expected five PNGs in " + folder);
            for (int i = 0; i < result.length; ++i) {
                var image = ImageIO.read(paths.get(i).toFile());
                require(image != null && image.getWidth() == 2560 && image.getHeight() == 1440,
                        "Expected a 2560x1440 PNG at " + paths.get(i));
                long r = 0, g = 0, b = 0, center = 0;
                for (int y = 900; y < 1380; y++) {
                    for (int x = 128; x < 2432; x++) {
                        int rgb = image.getRGB(x,y);
                        r += (rgb >> 16) & 255;
                        g += (rgb >> 8) & 255;
                        b += rgb & 255;
                    }
                }
                for (int y = 550; y < 730; y++) {
                    for (int x = 1080; x < 1480; x++) {
                        int rgb = image.getRGB(x,y);
                        center += ((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255);
                    }
                }
                double area = 480.0 * 2304;
                result[i] = new Shot(r/area,g/area,b/area,center/(400.0*180*3));
                System.out.printf(Locale.ROOT,"%s %d %s%n",folder,i+1,result[i]);
            }
        }
        return result;
    }

    private static void require(boolean valid, String why) {
        if (!valid) throw new AssertionError(why);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 5) throw new IllegalArgumentException(
                "Expected directories: wetness transmission transmissionOff localFog localFogOff");
        var wet = read(args[0]);
        var through = read(args[1]);
        var old = read(args[2]);
        var fog = read(args[3]);
        var off = read(args[4]);
        for (int i : new int[]{0,4}) {
            require(wet[i].groundRed + wet[i].groundGreen + wet[i].groundBlue < 1, "Wet mask on dry ground");
            require(through[i].center > 100, "Open screen unexpectedly blocked");
        }
        for (int i : new int[]{1,2,3}) {
            require(wet[i].groundRed > 5 && wet[i].groundBlue > 5, "Missing exposed or sheltered ground");
        }
        require(wet[1].groundGreen > .1, "No puddles detected, inspect the world anchor");
        require(through[2].center > 5 && through[2].center + .5 < old[2].center,
                "Glass must transmit less light than the binary shadow control");
        require(through[3].center < 1 && old[3].center < 1, "Stone screen leaked");
        require(fog[1].center > fog[0].center + 1 && fog[2].center > 1, "Missing rain or glass scattering");
        require(fog[3].center < 1, "Local light leaked through stone");
        for (var shot : off) require(shot.center < 1, "Local fog switch ignored");
    }
}
