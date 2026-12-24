package worldprobe;

import org.lwjglx.graphics.FrameMetrics;
import org.lwjglx.opengl.Display;
import org.lwjglx.vulkan.LegacyGL;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Warm-up only. Measure two static / turn bursts and a small camera sweep. */
final class LightSequence {
    private static final int N = 12;
    private static final String ROUTE = System.getProperty("probe.route", "");
    private static final boolean MEASURE_STILL = switch (ROUTE) {
        case "alcove", "cornell", "cabin", "mine", "window" -> true;
        default -> false;
    };
    private static final int STILL_START = 264;
    private static int[] sum;
    private static byte[] last;
    private static IntBuffer pixels;
    private static long change;
    private static long outsideChange;

    // The first burst includes initial chunk uploads. The second starts with the final scene change.
    private static int start(int frame) { return frame < 550 ? 192 : 550; }

    // Between the lamp restoration and the wall, rock the camera by
    // roughly one pixel per frame, then check the original pose for trails.
    private static final int SWEEP = 360;

    static float yaw(int frame) {
        int t = frame - SWEEP;
        if (t >= 4 && t < 20) return (t <= 12 ? t - 4 : 20 - t) * .08f;
        return turned(frame) ? 65 : 0;
    }

    private static boolean turned(int frame) {
        int t = frame - start(frame);
        return t >= N && t < 2 * N;
    }

    private static byte[] origin, previous;
    private static long sweepChange, sweepPeak;

    private static void sweep(int frame) {
        int t = frame - SWEEP;
        // Lower center contains the gallery floor, excluding the lamps.
        int w = Math.min(960, Display.getFramebufferWidth());
        int h = Math.min(360, Display.getFramebufferHeight() / 2);
        if (t == 0) {
            pixels = IntBuffer.allocate(w * h);
            origin = new byte[w * h];
            previous = new byte[w * h];
            sweepChange = sweepPeak = 0;
        }
        LegacyGL.glReadPixels((Display.getFramebufferWidth() - w) / 2, Display.getFramebufferHeight() / 16,
                w, h, 0x80e1, 0x8367, pixels);
        long delta = 0, error = 0, bright = 0;
        for (int i = 0; i < w * h; i++) {
            int y = luma(pixels.get(i));
            if (t == 4) origin[i] = (byte) y;
            if (y >= 245) bright++;
            delta += Math.abs(y - (previous[i] & 255));
            error += Math.abs(y - (origin[i] & 255));
            previous[i] = (byte) y;
        }
        if (t > 4 && t <= 20) {
            sweepChange += delta;
            sweepPeak = Math.max(sweepPeak, delta);
        }
        double area = (double) w * h;
        if (t == 4) System.out.println(String.format(Locale.ROOT, "Floor bright >=245 %.4f%%", 100 * bright / area));
        if (t == 20) System.out.println(String.format(Locale.ROOT, "Floor motion MAE %.4f peak %.4f",
                sweepChange / (16 * area), sweepPeak / area));
        if (t >= 20) System.out.println(String.format(Locale.ROOT, "Floor return +%d MAE %.4f", t - 20, error / area));
        if (t == 27) {
            pixels = null;
            origin = previous = null;
        }
    }

    private static int luma(int rgb) {
        return (54 * (rgb >> 16 & 255) + 183 * (rgb >> 8 & 255) + 19 * (rgb & 255) + 128) >> 8;
    }

    // The first edit swaps the colored surfaces. Contrast its first 24
    // stationary frames with 12 later frames of the SAME pose and materials.
    private static final boolean RECOVERY = (ROUTE.equals("alcove") || ROUTE.equals("cornell"))
            && Boolean.getBoolean("probe.fixedExposure");
    private static final int EDIT = 240, EARLY = STILL_START - EDIT, REFERENCE = 316;
    private static byte[][] early;

    // Keep the exact RGB readbacks for the offline comparison. Defer PNG
    // encoding and disk writes until all measured terrain frames are complete.
    private static final int[] SHOTS = {1, 2, 8, 24, 88};
    private static final int[][] snapshots = new int[SHOTS.length][];
    private static int width, height;

    private static void snapshot(int frame, int w, int h) {
        for (int i = 0; i < SHOTS.length; i++) {
            if (frame != EDIT + SHOTS[i] - 1) continue;
            if (i == 0) {
                width = w;
                height = h;
            }
            if (w != width || h != height) throw new AssertionError("Recovery image size changed");
            snapshots[i] = new int[w * h];
            pixels.get(0, snapshots[i]);
        }
    }

    static void writeFrames() throws IOException {
        Path dir = Files.createDirectories(Path.of("screenshots"));
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < SHOTS.length; i++) {
            if (snapshots[i] == null) throw new AssertionError("Incomplete recovery sequence");
            image.setRGB(0, 0, width, height, snapshots[i], (height - 1) * width, -width);
            String name = String.format(Locale.ROOT, "recovery-%02d.png", SHOTS[i]);
            if (!ImageIO.write(image, "png", dir.resolve(name).toFile())) throw new IOException(name);
            snapshots[i] = null;
        }
    }

    private static void recovery(int frame, int area) {
        if (frame == EDIT) early = new byte[EARLY][area];
        if (frame < STILL_START) {
            byte[] samples = early[frame - EDIT];
            for (int i = 0; i < area; i++) samples[i] = (byte) luma(pixels.get(i));
            System.out.println("Recovery frame " + (frame - EDIT + 1) + " loop " + FrameMetrics.sceneLoop);
        } else if (frame >= REFERENCE) {
            if (frame == REFERENCE) sum = new int[area];
            for (int i = 0; i < area; i++) sum[i] += luma(pixels.get(i));
            if (frame != REFERENCE + N - 1) return;
            for (int t = 0; t < EARLY; t++) {
                long error = 0, dark = 0;
                int count = 0;
                for (int i = 0; i < area; i++) {
                    int delta = Math.abs(N * (early[t][i] & 255) - sum[i]);
                    error += delta;
                    if (sum[i] < N * 64) {
                        dark += delta;
                        count++;
                    }
                }
                System.out.println(String.format(Locale.ROOT, "Recovery edit %d MAE %.4f dark %.4f pixels %d",
                        t + 1, (double) error / N / area, (double) dark / N / Math.max(1, count), count));
            }
            early = null;
            sum = null;
        }
    }

    static void capture(int frame) {
        if (frame >= SWEEP && frame < SWEEP + 28) {
            sweep(frame);
            return;
        }
        int t = frame - start(frame);
        // Allow 24 frames after the first edit, finish before the next one.
        boolean stationary = MEASURE_STILL && frame >= STILL_START && frame < STILL_START + 64;
        boolean edited = RECOVERY && frame >= EDIT && frame < STILL_START;
        if (!stationary && !edited && (t < 0 || t >= 3 * N || turned(frame))) return;
        int w = Math.min(1000, Display.getFramebufferWidth());
        int h = Math.min(600, Display.getFramebufferHeight());
        if (edited && frame == EDIT) pixels = IntBuffer.allocate(w * h);
        if (t == 0 || (stationary && (frame == STILL_START || pixels == null))) {
            pixels = IntBuffer.allocate(w * h);
            sum = new int[w * h];
            last = new byte[w * h];
            change = 0;
            outsideChange = 0;
        }
        LegacyGL.glReadPixels((Display.getFramebufferWidth() - w) / 2, (Display.getFramebufferHeight() - h) / 2,
                w, h, 0x80e1, 0x8367, pixels); // BGRA, UNSIGNED_INT_8_8_8_8_REV
        if (edited || (RECOVERY && stationary && frame >= REFERENCE)) {
            if (Boolean.getBoolean("probe.recoveryFrames")) snapshot(frame, w, h);
            recovery(frame, w * h);
        }
        if (edited) return;
        // This fixed mine view looks down at an animated lava texture.
        // Exclude its bounding box from a second metric, keeping the full
        // center readback unchanged. glReadPixels starts at the bottom.
        int height = Display.getFramebufferHeight();
        int half = Math.min(w / 2, height / 4);
        int lo = Math.max(0, h / 2 - height / 10);
        int hi = Math.min(h, h / 2 + height / 50);
        boolean mine = ROUTE.equals("mine") && !stationary;
        long error = 0, outside = 0;
        for (int i = 0; i < w * h; i++) {
            int y = luma(pixels.get(i));
            if (stationary) {
                error += Math.abs(y - (last[i] & 255));
                last[i] = (byte) y;
                continue;
            }
            int delta;
            if (t < N) {
                sum[i] += y;
                delta = t == 0 ? 0 : Math.abs(y - (last[i] & 255));
                last[i] = (byte) y;
                change += delta;
            } else {
                delta = Math.abs(N * y - sum[i]);
                error += delta;
            }
            if (mine && (i < lo * w || i >= hi * w || i % w < w / 2 - half || i % w >= w / 2 + half))
                outside += delta;
        }
        if (stationary) {
            if (frame > STILL_START) System.out.println(String.format(Locale.ROOT,
                    "%s still %d MAE %.4f", ROUTE.equals("alcove") ? "Alcove" : ROUTE, frame, (double) error / w / h));
            return;
        }
        if (t == N - 1) System.out.println(String.format(Locale.ROOT,
                "Lighting %d stationary MAE %.4f", start(frame), (double) change / (N - 1) / w / h));
        if (t >= 2 * N) System.out.println(String.format(Locale.ROOT,
                "Lighting %d return %d MAE %.4f", start(frame), t - 2 * N + 1, (double) error / N / w / h));
        if (mine) {
            int area = w * h - 2 * half * (hi - lo);
            if (t < N) outsideChange += outside;
            if (area > 0 && t == N - 1) System.out.println(String.format(Locale.ROOT,
                    "Outside pool %d stationary MAE %.4f", start(frame), (double) outsideChange / (N - 1) / area));
            if (area > 0 && t >= 2 * N) System.out.println(String.format(Locale.ROOT,
                    "Outside pool %d return %d MAE %.4f", start(frame), t - 2 * N + 1, (double) outside / N / area));
        }
        if (t == 3 * N - 1) {
            pixels = null;
            sum = null;
            last = null;
        }
    }
}
