package worldprobe;

import org.lwjglx.opengl.Display;
import org.lwjglx.vulkan.LegacyGL;

import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Fixed lighting and camera motion, then a separate advancing clock. All readbacks finish before timed frames begin. */
final class GroveSequence {
    private static final Region LEAVES = new Region("canopy", .51, .03, .33, .23);
    private static final Region GRASS = new Region("grass", .54, .61, .32, .25);
    private static final int START = 350;

    private static final int TICK_START = 560;
    private static final int MOTION_START = WorldProfile.WARMUP - 20;
    private static final boolean MOTION = Boolean.getBoolean("probe.groveMotion");

    static int clockOffset(int frame) {
        if (MOTION && frame >= MOTION_START) {
            if (frame == MOTION_START) WorldProfile.line("Grove motion: yaw +/-6.25 degrees, one tick per four frames");
            return (frame - MOTION_START) / 4;
        }
        return frame >= TICK_START && frame < TICK_START + 16 ? frame - TICK_START : 0;
    }

    static float yaw(int frame) {
        if (MOTION && frame >= MOTION_START) {
            int phase = (frame - MOTION_START + 25) % 100;
            return .25f * (25 - Math.abs(phase - 50));
        }
        int t = frame - START;
        if (t >= 16 && t < 32) return .08f * Math.min(t - 15, 31 - t);
        return t >= 40 && t < 48 ? 65 : 0;
    }

    static void capture(int frame) {
        boolean ticking = frame >= TICK_START && frame < TICK_START + 16;
        int t = ticking ? frame - TICK_START : frame - START;
        if (t < 0 || t >= 56 || t >= 40 && t < 48) return;
        int w = Display.getFramebufferWidth(), h = Display.getFramebufferHeight();
        if (t == 0) pixels = IntBuffer.allocate(w * h);
        LegacyGL.glReadPixels(0, 0, w, h, 0x80e1, 0x8367, pixels);
        LEAVES.sample(t, w, h, ticking);
        GRASS.sample(t, w, h, ticking);
        if (t == 55 || (ticking && t == 15)) pixels = null;
    }

    private static IntBuffer pixels;

    // Compare identical poses across resolutions without extra GPU readbacks
    // or disk writes during the timed portion. One unsigned luma byte per pixel.
    static void writeFrames() throws java.io.IOException {
        for (Region r : new Region[]{LEAVES, GRASS}) {
            if (r.frames == null || r.recorded != 64) throw new AssertionError("Incomplete grove recording");
            WorldProfile.line("Grove frames %s %dx%d count 64", r.name, r.cols, r.rows);
            Files.write(Path.of("grove-" + r.name + ".bin"), r.frames);
            r.frames = null;
            r.recorded = 0;
        }
    }

    private static final class Region {
        final String name;
        final double x, y, width, height;
        int[] origin;
        byte[] previous, frames;
        int cols, rows, recorded;
        long change, jumps, motion;
        double peak;

        Region(String name, double x, double y, double width, double height) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        void sample(int t, int w, int h, boolean ticking) {
            cols = (int) (w * width);
            rows = (int) (h * height);
            int area = cols * rows;
            if (t == 0 && !ticking && Boolean.getBoolean("probe.groveFrames"))
                frames = new byte[64 * area];
            if (t == 0) {
                origin = new int[area];
                previous = new byte[area];
                change = jumps = motion = 0;
            }
            long delta = 0, error = 0, signed = 0;
            for (int row = 0; row < rows; row++) {
                // GL readback starts at the bottom. Region coordinates start at the top.
                int start = (h - 1 - (int) (h * y) - row) * w + (int) (w * x);
                for (int col = 0; col < cols; col++) {
                    int rgb = pixels.get(start + col);
                    int luma = (54 * (rgb >> 16 & 255) + 183 * (rgb >> 8 & 255) + 19 * (rgb & 255) + 128) >> 8;
                    int p = row * cols + col;
                    int d = Math.abs(luma - (previous[p] & 255));
                    previous[p] = (byte) luma;
                    delta += d;
                    if (t < 16) {
                        origin[p] += luma;
                        if (t != 0 && d >= 20) jumps++;
                    } else {
                        int residual = 16 * luma - origin[p];
                        signed += residual;
                        error += Math.abs(residual);
                    }
                }
            }
            if (frames != null) {
                int index = ticking ? 48 + t : t < 40 ? t : t - 8;
                if (index != recorded || frames.length != 64 * area)
                    throw new AssertionError("Grove frame order or size changed");
                System.arraycopy(previous, 0, frames, index * area, area);
                recorded++;
            }
            if (t > 0 && t < 16) change += delta;
            if (t >= 16 && t < 32) motion += delta;
            if (ticking && t == 15) WorldProfile.line("Grove %s ticking MAE %.4f jumps %.4f%%",
                    name, change / (15.0 * area), 100 * jumps / (15.0 * area));
            if (t == 31) WorldProfile.line("Grove %s stationary MAE %.4f jumps %.4f%% sweep MAE %.4f",
                    name, change / (15.0 * area), 100 * jumps / (15.0 * area), motion / (16.0 * area));
            if (t >= 31 && t < 40 || t >= 48) {
                // Keep the raw error as well. Subtracting the regional mean
                // isolates local differences from a uniform brightness shift.
                double mean = signed / (16.0 * area), centered = 0;
                for (int p = 0; p < area; p++)
                    centered += Math.abs((previous[p] & 255) - origin[p] / 16.0 - mean);
                if (t == 31 || t == 48) peak = 0;
                peak = Math.max(peak, centered / area);
                if (t == 39 || t == 55)
                    WorldProfile.line("Grove %s %s peak %.4f", name, t == 39 ? "stop" : "return", peak);
                if (t != 31 && t != 39 && t != 48 && t != 55) return;
                WorldProfile.line("Grove %s %s +%d MAE %.4f shift %.4f centered %.4f", name,
                        t < 40 ? "stop" : "return", t < 40 ? t - 31 : t - 48,
                        error / (16.0 * area), mean, centered / area);
            }
            if (t == 55 || (ticking && t == 15)) {
                origin = null;
                previous = null;
            }
        }
    }
}
