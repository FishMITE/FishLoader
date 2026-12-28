package smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import javax.imageio.ImageIO;

/** Separate JVM so the two native backends never share display state. */
public final class ClientFrameComparison {
    public static void main(String[] args) throws Exception {
        boolean failed = false;
        var report = new StringBuilder("frame,width,height,mean_channel_error,large_pixel_fraction\n");
        for (var frame : new String[]{"world-2-y-64","world-2-y-8","world-2-y304",
                                      "world-3-y0","world-3-y120","world-3-y240"}) {
            var gl = ImageIO.read(Path.of("opengl",frame+".png").toFile());
            var vk = ImageIO.read(Path.of("vulkan",frame+".png").toFile());
            int w=gl.getWidth(), h=gl.getHeight();
            if (vk.getWidth()!=w || vk.getHeight()!=h) throw new AssertionError("Framebuffer mismatch "+frame);
            long error=0, large=0;
            for (int y=0;y<h;y++) for (int x=0;x<w;x++) {
                int a=gl.getRGB(x,y), b=vk.getRGB(x,y), delta=0;
                for (int shift=0;shift<24;shift+=8)
                    delta += Math.abs((a>>shift&255)-(b>>shift&255));
                error+=delta;
                if (delta>48) large++;
            }
            double mean = error/(3.0*w*h), fraction = large/(1.0*w*h);
            report.append(String.format(Locale.ROOT,"%s,%d,%d,%.6f,%.6f%n",frame,w,h,mean,fraction));
            // Allow rasterization and fog interpolation differences, reject missing surfaces.
            failed |= mean>3 || fraction>.01;
        }
        System.out.print(report);
        Files.writeString(Path.of("comparison.csv"),report);
        if (failed) throw new AssertionError("OpenGL/Vulkan terrain mismatch");
    }
}
