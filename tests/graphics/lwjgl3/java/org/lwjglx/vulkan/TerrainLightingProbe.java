package org.lwjglx.vulkan;

import org.lwjglx.graphics.FrameMetrics;
import org.lwjglx.graphics.TerrainLightingScope;
import org.lwjglx.opengl.Display;
import org.lwjglx.opengl.DisplayMode;
import org.moddedmite.fishloader.builtin.raytracing.scene.LightGrid;
import org.moddedmite.fishloader.builtin.raytracing.scene.VoxelWindow;
import org.moddedmite.fishloader.builtin.raytracing.scene.SectionKey;
import org.moddedmite.fishloader.builtin.raytracing.scene.SectionSurface;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_BGRA;
import static org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL13.GL_TEXTURE1;

/** Opt-in pixel test using the game display path, without a save or a Minecraft process. */
public final class TerrainLightingProbe {
    private static final String MODE = System.getProperty("fish.rt.mode", "off");
    private static final boolean QUALITY = "quality".equals(MODE);
    private static final boolean GI = QUALITY || "gi".equals(MODE) || "native-gi".equals(MODE);
    private static final boolean WATER = GI || "water".equals(MODE) || "native-water".equals(MODE);
    private static final boolean NATIVE = "native".equals(MODE) || MODE.startsWith("native-");
    private static final boolean COMPUTE = NATIVE || WATER || "compute".equals(System.getProperty("fish.rt.mode"));
    public static void main(String[] args) throws Exception {
        Display.setTitle("FishLoader terrain lighting probe");
        Display.setDisplayMode(new DisplayMode(320, 160));
        try {
            Display.create();
            if (!Display.isVulkan()) {
                if (Display.beginTerrainLighting() != null) throw new AssertionError("OpenGL received a terrain scope");
                System.out.println("OpenGL skipped terrain lighting");
                return;
            }
            if (TerrainTargets.scale(".5") != .5f || TerrainTargets.scale(".75") != .75f
                    || TerrainTargets.scale("1") != 1 || (!VulkanContext.CINEMATIC && TerrainTargets.SCALE != 1))
                throw new AssertionError("Unexpected lighting scale");
            LegacyGL.glEnable(GL_DEPTH_TEST);
            LegacyGL.glActiveTexture(GL_TEXTURE1);
            LegacyGL.glEnable(GL_TEXTURE_2D);
            LegacyGL.glBindTexture(GL_TEXTURE_2D, LegacyGL.glGenTextures());
            LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 1, 1, 0, GL_BGRA,
                    GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1}));
            LegacyGL.glActiveTexture(GL_TEXTURE0);
            int chunk = compile(true);
            int other = compile(false);
            var renderer = LegacyGL.scene().renderer;
            for (int frame = 0; frame < 3; frame++) {
                draw(chunk, 0);
                try (var scope = Display.beginTerrainLighting()) {
                    draw(chunk, 1);
                    draw(chunk, 2);
                    try (var nested = Display.beginTerrainLighting()) {
                        draw(chunk, 3);
                    }
                    LegacyGL.glEnable(GL_BLEND);
                    LegacyGL.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
                    draw(chunk, 4);
                    LegacyGL.glDisable(GL_BLEND);
                    draw(other, 5);
                    LegacyGL.glDepthMask(false);
                    draw(chunk, 6);
                    LegacyGL.glDepthMask(true);
                    LegacyGL.glActiveTexture(GL_TEXTURE1);
                    LegacyGL.glDisable(GL_TEXTURE_2D);
                    draw(chunk, 7);
                    LegacyGL.glEnable(GL_TEXTURE_2D);
                    LegacyGL.glActiveTexture(GL_TEXTURE0);
                }
                draw(chunk, 8);
                check(renderer.captureFrame());
            }
            if (LegacyGL.scene().grid != null) throw new AssertionError("Debug pass allocated a grid");
            checkGrid(renderer, chunk);
            checkShadows(renderer, chunk);
            checkSunPath(renderer, chunk);
            if ("cinematic".equals(MODE)) checkCinematic(renderer, chunk, other);
            if (COMPUTE) checkHistory(renderer, chunk);
            if (QUALITY) checkQuality(renderer, chunk);
            checkDetails(renderer, chunk);
            if (COMPUTE) checkSplitPass(renderer, chunk, other);
            if (WATER || "cinematic".equals(MODE)) checkWater(renderer, chunk);
            if (VulkanContext.CINEMATIC && LegacyGL.scene().vk.supportsHdrWater) checkPool(renderer, chunk);
            if (GI) checkBounce(renderer, chunk);
            if (renderer.staticUploads() != 2) throw new AssertionError("Re-uploaded a display list");
            System.out.println("Terrain lighting pixels passed on " + renderer.adapter()
                    + ", batching=" + renderer.terrainBatching());
        } finally {
            Display.destroy();
        }
    }

    private static void checkGrid(VulkanRenderer renderer, int chunk) {
        // At this distance a float cannot retain the sub-block offset. Straddle an exact section seam.
        int sx = -1_000_000;
        int[] words = new int[128];
        for (int frame = 0; frame < 12; frame++) {
            LegacyGL.glLoadIdentity();
            LegacyGL.glTranslatef(0, 0, -.125f);
            TerrainLightingScope.Voxels grid;
            try (var scope = Display.beginTerrainLighting()) {
                grid = scope.voxels(sx * 16.0, 66.5, 3.5);
                if (grid == null) throw new AssertionError("Missing voxel grid");
                // Only update on the first of each pair. Both frame slots must show the same result.
                int word = (2 * 256 + 2 * 16) >> 5;
                if (frame == 0) {
                    words[word] = 1;
                    grid.put(sx, 4, 0, words);
                }
                words[word] = 1 << 15;
                switch (frame) {
                    case 0, 4, 10 -> grid.put(sx - 1, 4, 0, words);
                    case 2 -> grid.put(sx - 1, 4, 0, new int[128]);
                    case 6 -> grid.put(sx - 1, 4, 0, null);
                    case 8 -> grid.put(sx + 7, 4, 0, words);
                }
                words[word] = 0;
                LegacyGL.glTranslatef(-2f / 9, 0, -.5f);
                LegacyGL.glCallList(chunk);
                LegacyGL.glTranslatef(4f / 9, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            try {
                grid.put(sx, 4, 0, null);
                throw new AssertionError("Closed scope allowed a late edit");
            } catch (IllegalStateException expected) {
                // Page contents are frozen through submission.
            }
            try (var second = Display.beginTerrainLighting()) {
                if (second.voxels(0, 0, 0) != null) throw new AssertionError("Second view changed a frozen grid");
                draw(chunk, 4);
            }
            var capture = renderer.captureFrame();
            int left = switch (frame / 2) {
                case 1 -> 0xff6b29;    // known air
                case 3, 4 -> 0xffffff; // invalid or wrong ring label
                default -> 0x40ff52;   // occupied
            };
            checkColor(capture, frame, 3, left);
            checkColor(capture, frame, 4, 0xffffff);
            checkColor(capture, frame, 5, 0x4780ff);
        }
    }

    private static int[] page(int x, int y, int z) {
        int[] words = new int[128];
        int bit = x + 16 * (z + 16 * y);
        words[bit >> 5] = 1 << (bit & 31);
        return words;
    }

    private static void checkShadows(VulkanRenderer renderer, int chunk) {
        int[] light = new int[256];
        java.util.Arrays.fill(light, 0xffffffff);
        light[8] = 0xff804020; // torch contribution at sky level zero
        for (int frame = 0; frame < 12; frame++) {
            LegacyGL.glActiveTexture(GL_TEXTURE1);
            // Frame zero still has the synthetic 1x1 lightmap. It must bypass the shadow variant.
            if (frame == 1) LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_BGRA,
                    GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(light));
            LegacyGL.glMatrixMode(GL_TEXTURE);
            LegacyGL.glLoadIdentity();
            LegacyGL.glTranslatef(8.5f / 16, (frame == 5 ? .5f : 15.5f) / 16, 0);
            LegacyGL.glMatrixMode(GL_MODELVIEW);
            LegacyGL.glActiveTexture(GL_TEXTURE0);
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.5, 15.5);
                if (grid == null) throw new AssertionError("Missing shadow grid");
                grid.sun(0, 3, frame == 6 ? -4 : 4, frame == 7 ? 0 : .6f);
                // Only the receiver is drawn. The occluder crosses a page boundary behind the camera.
                grid.put(0, 0, 0, frame == 8 ? new int[128] : page(8, 8, 14));
                switch (frame) {
                    case 0, 5, 11 -> grid.put(0, 0, 1, page(8, 10, 1));
                    case 3 -> grid.put(0, 0, 1, new int[128]);
                    case 10 -> grid.put(0, 0, 1, null);
                }
                LegacyGL.glTranslatef(0, 0, frame == 9 ? -.55f : -.5f);
                LegacyGL.glCallList(chunk);
            }
            int rgb = switch (frame) {
                case 1, 2, 11 -> 0xb38c79; // white - 60% of (white - torch)
                case 5 -> 0x804020; // zero sky, unchanged
                default -> 0xffffff;
            };
            checkColor(renderer.captureFrame(), frame, 4, rgb);
        }
    }

    /** R196 sun vectors. Exercise the section height bounds, both X signs and a vertical ray. */
    private static void checkSunPath(VulkanRenderer renderer, int chunk) {
        for (int frame = 0; frame < 9; frame++) {
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5);
                if (grid == null) throw new AssertionError("Missing sun grid");
                grid.sun(frame < 2 ? 0 : frame == 3 ? -4 : 4, 3, 0, .6f);
                grid.put(0, 0, 0, page(8, 14, 8));
                grid.put(0, 1, 0, switch (frame) {
                    case 0 -> page(8, 2, 8); // noon
                    case 4 -> null;           // unknown before a known blocker
                    case 5 -> page(9, 4, 7); // different Z band
                    default -> new int[128];
                });
                grid.put(1, 1, 0, switch (frame) {
                    case 5 -> new int[128];
                    case 6 -> page(13, 14, 8); // beyond 24
                    case 7 -> page(10, 12, 8); // within the fade
                    default -> page(1, 5, 8);
                });
                grid.put(-1, 1, 0, page(15, 5, 8));
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var capture = renderer.captureFrame();
            int expected = switch (frame) {
                case 0, 2, 3, 8 -> 0xb38c79;
                case 7 -> 0xd5c0b6; // t = (26 - 8.5) / 0.8 = 21.875
                default -> 0xffffff;
            };
            checkColor(capture, frame, 4, expected);
        }
    }

    private static void geometry(TerrainLightingScope.Voxels grid, int[] blocker) {
        if (!NATIVE || !grid.wantsGeometry()) return;
        var surface = new SectionSurface();
        surface.detailed(0, 0, 0, detail(8, 8, 14, 0));
        surface.detailed(0, 0, 1, blocker);
        publish(grid, surface);
    }

    private static void publish(TerrainLightingScope.Voxels grid, SectionSurface surface) {
        var mesh = surface.snapshot(new SectionKey(0, 0, 0));
        float[][] positions = new float[mesh.instances().size()][];
        int[] translations = new int[3 * positions.length];
        for (int i = 0; i < positions.length; i++) {
            var part = mesh.instances().get(i);
            positions[i] = part.xyz();
            translations[3*i] = part.x();
            translations[3*i+1] = part.y();
            translations[3*i+2] = part.z();
        }
        grid.geometry(positions, translations, mesh.solidInstances());
    }

    // A small change of sun elevation moves the ray into an upper slab. The full
    // light, one-half blend and immediate history rejection have distinct colors.
    private static void checkHistory(VulkanRenderer renderer, int chunk) {
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glScalef(1, 100, 1);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        for (int i = 0; i < 12; i++) {
            if (i == 6) {
                draw(chunk, 4);
                checkColor(renderer.captureFrame(), 306, 4, 0xffffff);
                if (renderer.traced()) throw new AssertionError("Unmarked frame dispatched");
                continue;
            }
            if (i == 9) Display.setDisplayMode(new DisplayMode(351, 181));
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.47, 15.5, true);
                grid.compute(i == 0 || i == 2);
                grid.sun(0, i == 0 ? .009f : .011f, 1, .6f);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, detail(8, 8, 14, 0));
                var blocker = i == 4 ? null : detail(8, 8, 1, 48);
                grid.put(0, 0, 1, blocker);
                geometry(grid, blocker);
                LegacyGL.glTranslatef(0, 0, -.5f);
                LegacyGL.glCallList(chunk);
            }
            // A later draw behind the receiver must fail depth. Clearing depth must restore visibility.
            if (i == 11) LegacyGL.glClear(GL_DEPTH_BUFFER_BIT);
            draw(chunk, 4);
            draw(chunk, 6);
            var capture = renderer.captureFrame();
            if (i == 9 && (capture.width() != Display.getFramebufferWidth()
                    || capture.height() != Display.getFramebufferHeight())) throw new AssertionError("Stale target size");
            if (NATIVE && !renderer.tracedNative()) throw new AssertionError("Missing native sun trace " + i);
            boolean history = i == 1 || i == 3 || i == 8 || i == 10 || i == 11;
            if (!renderer.traced() || renderer.reusedHistory() != history)
                throw new AssertionError("Unexpected history for frame " + i);
            checkColor(capture, 300 + i, 4, switch (i) {
                case 0, 4, 11 -> 0xffffff;
                case 1 -> 0xd9c6bc;
                default -> 0xb38c79;
            });
            checkColor(capture, 300 + i, 6, 0xffffff);
        }
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
    }

    private static int channel(VulkanRenderer.Capture capture, int rgb) {
        int offset = (capture.height() / 2 * capture.width() + capture.width() / 2) * 4;
        return capture.pixels()[offset + (capture.bgra() ? 2 - rgb : rgb)] & 255;
    }

    private static void checkEmitters(VulkanRenderer renderer, int chunk) {
        var window = new VoxelWindow(true, true);
        var origin = new SectionKey(0, 0, 0);
        int[] red = new int[15], green = new int[15];
        // Isolate direct emitter selection from the stochastic hit on the
        // lamp's underside. The receiver samples white at u=0, voxel hits
        // sample black even when a probe warms up mid-comparison.
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        LegacyGL.glEnable(GL_TEXTURE_2D);
        int atlas = LegacyGL.glGenTextures();
        LegacyGL.glBindTexture(GL_TEXTURE_2D, atlas);
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 2, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, 0xff000000}));
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        float[] palette = new float[64];
        palette[4] = .6f;
        palette[6] = .9f;
        palette[7] = 1;
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        // No block or sky light. Every visible contribution must come from the emitter grid.
        LegacyGL.glTranslatef(.5f / 16, .5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        for (int i = 0; i < red.length; i++) {
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                // Move one section, then teleport to a distant ring alias. Both new receivers are dark.
                int sx = i == 13 ? -1 : i == 14 ? -1500000 : 0;
                var grid = scope.voxels(sx * 16.0 + 8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                int frame = i;
                if (i < 11) window.changed(0, 0, 2, true);
                if (i == 11) window.changed(3, 3, 1, true);
                window.update(new SectionKey(sx, 0, 0), (key, page) -> {
                    if (frame == 11 && key.equals(new SectionKey(3, 0, 3))) {
                        page.occupy(1, 1, 1);
                        return true;
                    }
                    if (key.equals(origin)) page.occupy(8, 14, 8);
                    if (key.equals(new SectionKey(0, 1, 0))) {
                        if (frame == 2) page.occupy(8, 0, 8);
                        if (frame >= 4 && frame <= 6) page.occupy(8, 2, 8);
                        if (frame != 0 && frame != 7) {
                            // Six weaker sources outside their three-block range must not displace the overhead lamp.
                            if (frame == 6) for (int x = 5; x <= 10; x++) page.emit(x, 0, 2, 5, 3, LightGrid.TORCH);
                            if (frame == 9) page.emit(9, 2, 8, 0, 14, LightGrid.GLOW);
                            int kind = frame == 3 ? LightGrid.REDSTONE : frame >= 4 && frame <= 6 ? LightGrid.GLOW : LightGrid.TORCH;
                            page.emit(8, 2, 8, kind == LightGrid.TORCH ? 5 : 0, 14, kind);
                        }
                    }
                    return key.x() == 0 && key.z() == 0 && key.y() >= 0 && key.y() <= 1;
                }, grid::put, 512, Long.MAX_VALUE);
                grid.emitters(window.lightGrid());
                if (i == 13) grid.put(-1, 0, 0, detail(8, 14, 8, 0));
                if (i == 14) grid.put(sx, 0, 0, detail(8, 14, 8, 0));
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            if (!renderer.traced() || renderer.reusedHistory() != (i > 0 && i < 13))
                throw new AssertionError("Missing local light trace or wrong history state " + i);
            if (i == 11 && ((LegacyGL.scene().grid.reject[0] & 1) != 0 || LegacyGL.scene().grid.reject[27] != 1))
                throw new AssertionError("Distant edit must reject only nearby history");
            if (i == 11 && LegacyGL.scene().grid.reject[26] != (TerrainTargets.TEMPORAL_UPSCALE ? 5 : 1))
                throw new AssertionError("Adjacent section must reject ray history and distinguish the edited section");
            red[i] = channel(image, 0);
            green[i] = channel(image, 1);
        }
        LegacyGL.glDisable(GL_TEXTURE_2D);
        LegacyGL.glDeleteTextures(atlas);
        System.out.println("Local emitter red " + java.util.Arrays.toString(red)
                + " green " + java.util.Arrays.toString(green));
        if (red[0] > 35 || red[1] < 130 || red[2] > 35 || red[3] <= green[3] + 50
                || green[4] < green[3] + 60 || Math.abs(green[5] - green[6]) > 4
                || red[7] > 35 || Math.abs(red[8] - red[1]) > 4 || green[9] < green[8] + 15
                || Math.abs(green[10] - green[8]) > 4 || Math.abs(red[12] - red[1]) > 4
                || red[13] > 35 || red[14] > 35)
            throw new AssertionError("Emitter selection, occlusion, color or removal regression");
    }

    private static void checkChannels(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.SKY_TRANSPORT || !Boolean.getBoolean("fish.rt.splitDenoise")
                || "false".equalsIgnoreCase(System.getProperty("fish.rt.spatialLights"))) return;
        var window = new VoxelWindow(true, true);
        var origin = new SectionKey(0, 0, 0);
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, .5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        // One and two lights are exact. Three torches use a stochastic residual. Then
        // refresh unchanged data, seal, reopen, remove all lights and reset.
        // A third lamp of another kind is exact with two residual groups.
        // A fourth makes one group stochastic again.
        int[] lamps = {1, 1, 2, 2, 3, 3, 3, 3, 3, 3, 3, 0, 3, 3, 3, 3, 3, 4, 4};
        int[] masks = new int[lamps.length];
        int[] expected = {1, 1, 1, 1, 3, 7, 7, 2, 6, 3, 7, 0, 3, 3, 7, 1, 1, 3, 7};
        if (Boolean.getBoolean("fish.rt.reservoirs")) {
            expected[15] = 3;
            expected[16] = 7;
        }
        // Finally measure the actual green contribution of a weaker glowstone
        // next to two red lamps. This catches a dropped or double-counted group.
        int[] green = new int[Boolean.getBoolean("fish.rt.reservoirs") ? 0 : 5];
        // Exercise real same-kind history, including a tint switch while the
        // primary remains visible and all three candidates stay in range.
        int[] types = {LightGrid.TORCH, LightGrid.TORCH, LightGrid.REDSTONE, LightGrid.REDSTONE,
                LightGrid.GLOW, LightGrid.GLOW, 0, LightGrid.TORCH};
        int[] tintRed = new int[types.length], tintGreen = new int[types.length];
        for (int i = 0; i < lamps.length + green.length + types.length; i++) {
            int colorFrame = i - lamps.length;
            int tintFrame = colorFrame - green.length;
            int count = colorFrame < 0 ? lamps[i] : 2;
            boolean mixed = i >= 15;
            boolean wall = i == 7 || i == 8;
            window.changed(0, 0, 2, true);
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0 || i == 13 || colorFrame == 0);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                window.update(origin, (key, page) -> {
                    if (key.equals(origin)) page.occupy(8, 14, 8);
                    else if (key.x() == 0 && key.z() == 0 && key.y() == 1) {
                        if (tintFrame >= 0) {
                            int kind = types[tintFrame];
                            if (kind != 0) for (int x = 7; x <= 9; x++)
                                page.emit(x, 2, 8, kind == LightGrid.GLOW ? 0 : 5, 14, kind);
                        } else if (colorFrame >= 0) {
                            page.emit(8, 2, 8, 5, 14, LightGrid.REDSTONE);
                            if (colorFrame != 3) page.emit(9, 2, 8, 5, 14, LightGrid.REDSTONE);
                            if (colorFrame > 0 && colorFrame < 4) page.emit(10, 2, 8, 0, 10, LightGrid.GLOW);
                        } else for (int x = 0; x < count; x++)
                            page.emit(8 + x, 2, 8, 5, 14, mixed && x == 2 ? LightGrid.REDSTONE : LightGrid.TORCH);
                        if (wall) page.occupy(8, 0, 8);
                    } else return false;
                    return true;
                }, grid::put, 512, Long.MAX_VALUE);
                grid.emitters(window.lightGrid());
                LegacyGL.scene().grid.inspectChannels = colorFrame < 0;
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            if (tintFrame >= 0) {
                tintRed[tintFrame] = channel(image, 0);
                tintGreen[tintFrame] = channel(image, 1);
                continue;
            }
            if (colorFrame >= 0) {
                green[colorFrame] = channel(image, 1);
                continue;
            }
            for (int c = 0; c < 3; c++)
                if (channel(image, c) > 100) masks[i] |= 4 >> c;
        }
        System.out.println("Channels history, sampled, visible " + java.util.Arrays.toString(masks));
        if (!java.util.Arrays.equals(masks, expected))
            throw new AssertionError("Local and indirect history separation regression");
        if (green.length != 0) {
            System.out.println("Mixed residual green " + java.util.Arrays.toString(green));
            if (green[1] < green[0] + 30 || Math.abs(green[2] - green[1]) > 4
                    || Math.abs(green[3] - green[2]) > 12 || Math.abs(green[4] - green[0]) > 4)
                throw new AssertionError("Mixed residual color or light removal regression");
        }
        System.out.println("Same-kind red " + java.util.Arrays.toString(tintRed)
                + " green " + java.util.Arrays.toString(tintGreen));
        for (int i = 0; i < 6; i += 2) {
            if (tintRed[i] < 130 || Math.abs(tintRed[i] - tintRed[i + 1]) > 4
                    || Math.abs(tintGreen[i] - tintGreen[i + 1]) > 4)
                throw new AssertionError("Unstable same-kind history at " + i);
        }
        if (tintGreen[0] < tintGreen[2] + 50 || tintGreen[4] < tintGreen[0] + 8
                || tintRed[6] > 35 || tintGreen[6] > 35 || Math.abs(tintGreen[7] - tintGreen[0]) > 4)
            throw new AssertionError("Same-kind tint, removal or restoration regression");
    }

    private static void checkReuse(VulkanRenderer renderer, int chunk) {
        boolean reservoirs = Boolean.getBoolean("fish.rt.reservoirs");
        boolean probes = !"false".equalsIgnoreCase(System.getProperty("fish.rt.probes"));
        boolean near = TerrainLightingData.SKY_TRANSPORT && Boolean.getBoolean("fish.rt.nearProbes") && probes;
        int warmup = TerrainLightingData.SKY_TRANSPORT && Boolean.getBoolean("fish.rt.fastProbes") ? 2 : 8;
        var window = new VoxelWindow(true, true);
        int peak = 0;
        for (int i = 0; i < 27; i++) {
            // Start with a clean history, add a solid ceiling, then remove every light.
            boolean wall = i >= 11 && i < 23;
            boolean debug = i < 10 || (i >= 12 && i < 22);
            // Refresh the same floor after the near probe has warmed up.
            if (i == 9) window.changed(0, 0, 1, true);
            if (i == 11 || i == 23 || i == 24) window.changed(0, 0, 2, true);
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                // Keep instrumentation out of the radiance history used for color assertions.
                grid.compute(i == 0 || i == 10 || i == 22);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                boolean lit = i < 24;
                window.update(new SectionKey(0, 0, 0), (key, page) -> {
                    if (key.x() != 0 || key.z() != 0) return false;
                    if (key.y() == 0) page.occupy(8, 14, 8);
                    else if (key.y() == 1) {
                        if (lit) for (int x = 7; x <= 10; x++) page.emit(x, 2, 8, 5, 14, LightGrid.TORCH);
                        if (wall) for (int x = 0; x < 16; x++)
                            for (int z = 0; z < 16; z++) page.occupy(x, 0, z);
                    } else return false;
                    return true;
                }, grid::put, 512, Long.MAX_VALUE);
                grid.emitters(window.lightGrid());
                LegacyGL.scene().grid.inspectReuse = debug;
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            int r = channel(image, 0), g = channel(image, 1), b = channel(image, 2);
            if (debug) {
                boolean expect = reservoirs && i != 0;
                boolean cold = !probes || (wall ? !near || i - 11 + 1 < warmup : i + 1 < warmup);
                if ((r > 100) != expect || (g > 100) != expect || (b > 65 && cold))
                    throw new AssertionError("Reuse taps at frame " + i + " RGB " + r + "/" + g + "/" + b);
                if (i == 9 && near && Boolean.getBoolean("fish.rt.nearAO") && b < 65)
                    throw new AssertionError("Identical floor refresh discarded a warm probe");
                peak = Math.max(peak, b);
            } else if (((i == 10 || i == 23) && r < 140) || ((i == 11 || i == 22 || i >= 24) && r > 35)) {
                throw new AssertionError("Unexpected multi-light energy " + r + " at " + i);
            }
        }
        if (probes && peak < 65) throw new AssertionError("No valid probe samples");
        System.out.println("Lighting reuse taps passed, peak probe channel " + peak);
    }

    // Fully overcast or nighttime, no lamps. Hold the lightmap at maximum to isolate
    // actual sky visibility from the legacy ambient approximation.
    private static void checkSkyTransport(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.SKY_TRANSPORT) return;
        int[] empty = new int[1152], roof = new int[1152], cells = new int[LightGrid.WORDS];
        java.util.Arrays.fill(roof, 0, 8, -1);
        int[] floor = detail(8, 14, 8, 0);
        int[] blue = new int[7];
        float[] palette = new float[64];
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, 15.5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        for (int i = 0; i < 37; i++) {
            // Open, seal, reopen, unload the upper sections, then change weather.
            int stage = i < 16 ? 0 : i == 16 ? 1 : i < 33 ? 2 : i - 30;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(stage == 5 ? 3.14f : 0, stage == 5 ? 0 : 1, 1, false);
                grid.emitters(cells);
                grid.details(new float[16], new float[16]);
                for (int y = 0; y <= 2; y++)
                    for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
                        int[] page = y == 0 && x == 0 && z == 0 ? floor : empty;
                        if (y > 0 && (stage == 1 || stage == 3)) page = stage == 1 ? roof : null;
                        grid.put(x, y, z, page);
                    }
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            if (stage >= 5 && renderer.reusedHistory()) throw new AssertionError("Stale sky after weather change");
            blue[stage] = channel(image, 2);
        }
        System.out.println("Transport sky blue " + java.util.Arrays.toString(blue));
        if (blue[0] < 120 || blue[1] > 35 || blue[2] < 120 || blue[3] > 35 || blue[4] < 120
                || blue[5] >= blue[4] - 30 || blue[6] <= blue[5] + 20)
            throw new AssertionError("Sky transport failed on roof, unloaded section or weather");
    }

    // Keep the camera, exposure and backing cube fixed. Compare three points
    // on the same face under a uniform sky, with and without adjacent walls.
    private static void checkNearContact(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.SKY_TRANSPORT || !Boolean.getBoolean("fish.rt.nearProbes")
                || "false".equalsIgnoreCase(System.getProperty("fish.rt.probes"))) return;
        int[] empty = new int[1152], cells = new int[LightGrid.WORDS];
        int[] open = detail(8, 14, 8, 0), walls = open.clone();
        putDetail(walls, 7, 15, 8, 65);
        putDetail(walls, 8, 15, 7, 65);
        putDetail(walls, 8, 15, 9, 65);
        // The short ray rises by at most .39 block, passing beneath an upper slab.
        int[] lower = open.clone(), upper = open.clone();
        putDetail(lower, 7, 15, 8, 32);
        putDetail(upper, 7, 15, 8, 48);
        int[][] scenes = {open, walls, open, lower, upper};
        int[] blue = new int[3 * scenes.length];
        int[] contact = new int[scenes.length];
        float[] palette = new float[64], leaves = new float[16], lights = new float[16];
        boolean subcell = Boolean.getBoolean("fish.rt.subcellProbes");
        boolean adaptive = subcell && Boolean.getBoolean("fish.rt.nearAO") && Boolean.getBoolean("fish.rt.adaptiveProbes");
        int[] updates = new int[scenes.length];
        boolean odd = false;
        int duration = adaptive ? 49 : 32;
        for (int i = 0; i < duration * scenes.length; i++) {
            int stage = i / duration, tick = i % duration;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, 1, 1, false);
                grid.details(leaves, lights);
                grid.emitters(cells);
                for (int y = 0; y <= 2; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++)
                    grid.put(x, y, z, x == 0 && y == 0 && z == 0 ? scenes[stage] : empty);
                // Inspect the short rays, then count phase changes on a single warm site.
                LegacyGL.scene().grid.inspectProbes = tick == 31;
                LegacyGL.scene().grid.inspectProbePhase = tick >= 32;
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glScalef(5, 1, 1);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            if (tick < 30) continue;
            int w = frame.width(), h = frame.height();
            int b = frame.bgra() ? 0 : 2;
            int edge = frame.pixels()[4 * (h / 2 * w + w * 29 / 100) + b] & 255;
            if (tick >= 32) {
                // Away from the quadrant boundary, each new four-ray batch flips bit zero.
                int pixel = 4 * (h * 35 / 100 * w + w * 35 / 100);
                if ((frame.pixels()[pixel + 2 - b] & 255) < 80)
                    throw new AssertionError("Lost warm probe at " + i);
                boolean next = (frame.pixels()[pixel + 1] & 255) > 80;
                if (tick > 32 && odd != next) updates[stage]++;
                odd = next;
                continue;
            }
            if (tick == 31) {
                contact[stage] = edge;
                continue;
            }
            blue[stage * 3] = channel(frame, 2);
            blue[stage * 3 + 1] = edge;
            blue[stage * 3 + 2] = frame.pixels()[4 * (h * 29 / 100 * w + w * 29 / 100) + b] & 255;
        }
        System.out.println("Near contact blue " + java.util.Arrays.toString(blue)
                + " short rays " + java.util.Arrays.toString(contact));
        if (adaptive) {
            System.out.println("Adaptive updates over 16 frames " + java.util.Arrays.toString(updates));
            if (updates[0] != 4 || updates[2] != 4 || updates[1] <= updates[0])
                throw new AssertionError("Expected quarter-rate sky and faster updates near walls");
        }
        if (Boolean.getBoolean("fish.rt.nearAO") && (blue[3] - blue[4] < 5 || blue[4] - blue[5] < 5
                || Math.abs(blue[0] - blue[2]) > 3 || Math.abs(blue[6] - blue[8]) > 3 || blue[6] < 120
                || blue[9] - blue[10] < 5 || (!subcell && Math.abs(blue[12] - blue[13]) > 3)
                || contact[3] < contact[4] + 20 || Math.abs(contact[0] - contact[4]) > 3))
            throw new AssertionError("Near contact gradient, slab shape or wall removal regression");
        if (Boolean.getBoolean("fish.rt.nearAO")) checkSubcell(renderer, chunk, subcell);
    }

    // A single backing cube precludes borrowing a gradient from neighboring
    // floor faces. Mirror the low overhang, then close the central air cell
    // on all sides while leaving a diagonally adjacent floor in daylight.
    private static void checkSubcell(VulkanRenderer renderer, int chunk, boolean subcell) {
        int[] empty = new int[1152], cells = new int[LightGrid.WORDS];
        int[] floor = detail(8, 14, 8, 0), corner = floor.clone();
        putDetail(corner, 7, 14, 7, 0);
        for (int d : new int[]{-1, 1}) {
            putDetail(corner, 8 + d, 15, 8, 65);
            putDetail(corner, 8, 15, 8 + d, 65);
        }
        int[] left = new int[1152], right = new int[1152], closed = detail(8, 0, 8, 65);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            if (x <= 8) putDetail(left, x, 0, z, 65);
            if (x >= 8) putDetail(right, x, 0, z, 65);
        }
        int[][] roofs = {left, right, closed, left};
        int[] blue = new int[roofs.length * 2];
        float[] palette = new float[64], lights = new float[16];
        // Negative world keys exercise signed half-cell addressing.
        for (int i = 0; i < 64 * roofs.length; i++) {
            int stage = i / 64;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(-7.5, 15.5, -7.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, 1, 1, false);
                grid.details(lights, lights);
                grid.emitters(cells);
                for (int y = 0; y <= 2; y++) for (int z = -2; z <= 0; z++) for (int x = -2; x <= 0; x++) {
                    int[] page = empty;
                    if (x == -1 && z == -1) {
                        if (y == 0) page = stage == 2 ? corner : floor;
                        if (y == 1) page = roofs[stage];
                    }
                    grid.put(x, y, z, page);
                }
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glScalef(5, 1, 1);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            int w = frame.width(), h = frame.height(), b = frame.bgra() ? 0 : 2;
            if (stage == 2 && (frame.pixels()[4 * (h * 29 / 100 * w + w * 29 / 100) + b] & 255) > 35)
                throw new AssertionError("Diagonal sky leak in sealed corner at " + i);
            if (i % 64 == 63) for (int j = 0; j < 2; j++)
                blue[stage * 2 + j] = frame.pixels()[4 * (h / 2 * w + w * (j == 0 ? 35 : 65) / 100) + b] & 255;
        }
        System.out.println("Subcell overhang blue " + java.util.Arrays.toString(blue));
        for (int stage : new int[]{0, 1, 3}) {
            int a = blue[stage * 2], b = blue[stage * 2 + 1];
            int gradient = stage == 1 ? a - b : b - a;
            if (subcell ? gradient < 10 : Math.abs(gradient) > 3)
                throw new AssertionError("Overhang gradient at " + stage);
        }
    }

    private static void checkFoliage(VulkanRenderer renderer, int chunk) {
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, 15.5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        // The white atlas makes every leaf texel opaque. Compare clear sky, one
        // layer, solid, backed, double, unknown, root, gap and the underside.
        float[] leaves = new float[16];
        leaves[2] = leaves[3] = 1;
        int[] green = new int[11];
        for (int i = 0; i < green.length; i++) {
            boolean underside = i >= 8;
            boolean edge = i == 6 || i == 7;
            int[] ground = underside ? new int[1152] : detail(8, 14, 8, 68);
            if (i == 6) putDetail(ground, 7, 15, 8, 71);
            int[] canopy = new int[1152];
            if (i >= 1 && i <= 5) putDetail(canopy, 8, 1, 8, i == 2 ? 65 : 1);
            if (i == 3 || i == 4) putDetail(canopy, 8, 2, 8, i == 4 ? 1 : 65);
            if (underside) putDetail(canopy, 8, 0, 8, 1);
            if (i == 9) putDetail(canopy, 8, 1, 8, 65);
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(underside ? -90 : 90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(edge ? 8.06 : 8.5, 15.5, 8.5, true);
                grid.compute(true);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, .6f);
                grid.atmosphere(0, 0, 1, false);
                grid.details(leaves, new float[16]);
                grid.put(0, 0, 0, ground);
                grid.put(0, 1, 0, canopy);
                grid.put(0, 2, 0, i == 5 || i == 10 ? null : new int[1152]);
                LegacyGL.glTranslatef(0, underside ? .5f : -.5f, 0);
                LegacyGL.glRotatef(underside ? 90 : -90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            green[i] = channel(renderer.captureFrame(), 1);
        }
        System.out.println("Foliage green " + java.util.Arrays.toString(green));
        if (green[0] < green[1] + 15 || Math.abs(green[3] - green[2]) > 5
                || Math.abs(green[4] - green[2]) > 5 || Math.abs(green[5] - green[2]) > 5
                || Math.abs(green[9] - green[10]) > 5)
            throw new AssertionError("Canopy leaked through a blocker or missing section");
        if (TerrainLightingData.FOLIAGE ? green[1] < green[2] + 20 || green[8] < green[9] + 25
                : Math.abs(green[1] - green[2]) > 5 || Math.abs(green[8] - green[9]) > 5)
            throw new AssertionError("Leaf transmission or backlighting regression");
        if (TerrainLightingData.CONTACTS ? green[6] > green[7] - 10 : Math.abs(green[6] - green[7]) > 5)
            throw new AssertionError("Grass contact shadow regression");
    }

    private static void checkWind(VulkanRenderer renderer, int chunk) {
        // The existing quad has constant UVs. Sample the same quad at its tip
        // and root, then replace the extended palette with the old layout.
        byte[][] pixels = new byte[8][];
        int[] green = new int[2];
        for (int i = 0; i < pixels.length + green.length; i++) {
            LegacyGL.glMatrixMode(GL_TEXTURE);
            LegacyGL.glLoadIdentity();
            if (i == 3 || i == 4 || i >= 8) LegacyGL.glTranslatef(0, 1, 0);
            LegacyGL.glMatrixMode(GL_MODELVIEW);
            LegacyGL.glLoadIdentity();
            float[] palette = new float[i >= 5 && i <= 6 ? 128 : 144];
            if (palette.length == 144) palette[130] = palette[131] = 1;
            palette[63] = switch (i) {
                case 1, 4, 6 -> .025f;
                case 2 -> 1;
                default -> 0;
            };
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(i == 7 ? -247.5 : 8.5, 8.5, 8.5, true);
                grid.compute(true);
                grid.reflections(palette);
                grid.sun(0, 1, 0, .6f);
                grid.atmosphere(0, 0, 1, false);
                grid.details(new float[16], new float[16]);
                int[] ground = new int[1152];
                if (i == 9) {
                    putDetail(ground, 8, 10, 7, 65);
                    putDetail(ground, 8, 10, 8, 65);
                }
                grid.put(i == 7 ? -16 : 0, 0, 0, ground);
                for (int y = 1; y <= 2; y++) grid.put(i == 7 ? -16 : 0, y, 0, new int[1152]);
                LegacyGL.glTranslatef(0, 0, -.5f);
                LegacyGL.glRotatef(45, 0, 1, 0);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            if (i >= 8) green[i - 8] = channel(frame, 1);
            else pixels[i] = frame.pixels();
        }
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] changed = new int[5];
        int[] reference = {0, 0, 3, 5, 0};
        int[] sample = {1, 2, 4, 6, 7};
        for (int pair = 0; pair < changed.length; pair++)
            for (int p = 0; p < pixels[0].length; p += 4)
                if (Math.abs((pixels[reference[pair]][p + 1] & 255) - (pixels[sample[pair]][p + 1] & 255)) > 10)
                    changed[pair]++;
        System.out.println("Foliage wind pixels " + java.util.Arrays.toString(changed)
                + ", blade sun and shade " + java.util.Arrays.toString(green));
        if (TerrainLightingData.WIND ? changed[0] < 100 : changed[0] > 4)
            throw new AssertionError("Grass wind or bypass regression");
        for (int i = 1; i < changed.length; i++)
            if (changed[i] > 4) throw new AssertionError("Wind period, root, atlas or negative coordinate " + i);
        if (TerrainLightingData.FOLIAGE && green[0] < green[1] + 20)
            throw new AssertionError("Grass blade missed the canopy");
    }

    private static void checkBladeHistory(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.FOLIAGE) return;
        // Use the tip UV and cross the clock wrap. Translate the quad along Z
        // to replace the visible surface without changing the view or the atlas.
        float[] palette = new float[144];
        palette[130] = palette[131] = 1;
        int[] air = new int[1152], roof = new int[1152], cells = new int[LightGrid.WORDS];
        for (int x = 7; x <= 9; x++)
            for (int z = 7; z <= 9; z++) putDetail(roof, x, 10, z, 65);
        int[] red = new int[16], green = new int[3];
        for (int i = 0; i < red.length + green.length; i++) {
            LegacyGL.glLoadIdentity();
            // Pin the quad to its root for the camera-only cases. At x=0
            // the moving tip can otherwise leave the center probe pixel.
            if (i == 12 || i == 16) {
                LegacyGL.glMatrixMode(GL_TEXTURE);
                LegacyGL.glLoadIdentity();
                if (i == 12) LegacyGL.glTranslatef(0, 1, 0);
                LegacyGL.glMatrixMode(GL_MODELVIEW);
            }
            palette[63] = i <= 1 ? .9999f : i < 10 ? .0001f : .033f;
            try (var scope = Display.beginTerrainLighting()) {
                // Cross section zero, then move farther than the eight-pixel limit.
                double x = switch (i) {
                    case 12 -> -.0001;
                    case 13 -> .0001;
                    case 14, 15 -> .08;
                    default -> 8.5;
                };
                var grid = scope.voxels(x, 8.5, 8.5, true);
                grid.compute(i == 0 || i == 8);
                grid.reflections(palette);
                grid.sun(0, 1, 0, .6f);
                grid.atmosphere(0, 0, 1, false);
                grid.details(new float[16], new float[16]);
                if (i == 12) for (int y = 0; y <= 2; y++) grid.put(-1, y, 0, air);
                grid.put(0, 0, 0, i == 5 || i == 6 || i == red.length + 1 ? roof : air);
                grid.put(0, 1, 0, air);
                grid.put(0, 2, 0, air);
                grid.emitters(cells);
                LegacyGL.scene().grid.inspectBlades = i < red.length;
                LegacyGL.glTranslatef(0, 0, i == 3 || i == 4 ? -.75f : -.5f);
                LegacyGL.glRotatef(45, 0, 1, 0);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            if (i < red.length) red[i] = channel(frame, 0);
            else green[i - red.length] = channel(frame, 1);
        }
        System.out.println("Blade history red " + java.util.Arrays.toString(red)
                + ", roof green " + java.util.Arrays.toString(green));
        for (int i = 0; i < red.length; i++) {
            boolean stable = i == 1 || i == 2 || i == 4 || i == 6 || i == 9 || i == 11
                    || i == 13 || i == 15 || (i == 10 && !TerrainLightingData.WIND);
            if ((red[i] > 100) != (stable && TerrainLightingData.FOLIAGE_AA))
                throw new AssertionError("Blade history acceptance " + i);
        }
        if (green[0] < green[1] + 30 || Math.abs(green[2] - green[0]) > 8)
            throw new AssertionError("Stale blade shadow after roof edit");
    }

    private static void checkMaterials(VulkanRenderer renderer, int chunk) {
        // Keep a blue sky in the reflection palette even when a roof or missing page blocks it.
        float[] palette = new float[128];
        palette[62] = 1;
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, 15.5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        // The probe quad has constant UV (0,0). Change only the first texel,
        // then drop the map and check that neither frame slot retains its value.
        palette[66] = palette[67] = 1;
        int[][] maps = new int[11][];
        for (int i = 6; i <= 9; i++) {
            maps[i] = new int[TerrainLightingData.MAP_WORDS];
            maps[i][16] = 3;
            maps[i][16 * 1024] = switch (i) {
                case 6 -> 0xffee8080; // rough metal
                case 7 -> 0xff408080; // polished metal
                case 8 -> 0x00408080; // polished dielectric
                default -> 0xff4080fe; // normal tilted below the reflection horizon
            };
        }
        int[] blue = new int[maps.length];
        for (int i = 0; i < blue.length; i++) {
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette, maps[i]);
                grid.sun(1, .01f, 0, .6f);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, detail(8, 14, 8, i == 0 ? 65 : 80));
                grid.put(0, 1, 0, i == 2 ? detail(8, 0, 8, 0) : new int[1152]);
                grid.put(0, 2, 0, i == 3 ? null : new int[1152]);
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            blue[i] = channel(renderer.captureFrame(), 2);
            if (i == 4) palette[62] = 0;
            if (i == 5) palette[62] = 1;
        }
        System.out.println("Material sky blue " + java.util.Arrays.toString(blue));
        if (TerrainLightingData.MATERIALS && (blue[1] < blue[0] + 25 || blue[2] > blue[1] - 45
                || blue[3] > blue[1] - 45 || blue[4] < blue[3] + 45 || blue[5] > blue[4] - 45))
            throw new AssertionError("Specular visibility or stale reflection");
        if (TerrainLightingData.MATERIAL_MAPS) {
            if (blue[7] < blue[6] + 45 || blue[7] < blue[8] + 25 || blue[7] < blue[9] + 45
                    || Math.abs(blue[10] - blue[1]) > 4)
                throw new AssertionError("Material roughness, metalness, normal or removal regression");
        } else for (int i = 6; i < maps.length; i++) {
            if (Math.abs(blue[i] - blue[1]) > 4) throw new AssertionError("Material map bypass changed shading");
        }
        if (!TerrainLightingData.MATERIALS && Math.abs(blue[1] - blue[0]) > 4)
            throw new AssertionError("Material bypass changed shading");
    }

    private static void checkReflectionHistory(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.MATERIALS) return;
        boolean history = TerrainLightingData.REFLECTION_HISTORY;
        float[] palette = new float[128];
        palette[62] = 1;
        int[] cells = new int[LightGrid.WORDS];
        int[] air = new int[1152], roof = detail(8, 0, 8, 0), iron = detail(8, 14, 8, 80);
        int[] red = new int[14];
        for (int i = 0; i < red.length; i++) {
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0 || i == 7);
                grid.reflections(palette);
                grid.sun(1, .01f, 0, .6f);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, iron);
                grid.put(0, 1, 0, i == 3 ? roof : air);
                grid.put(0, 2, 0, i == 9 ? null : air);
                if (i == 12) grid.put(3, 0, 0, detail(0, 0, 0, 0));
                grid.emitters(cells);
                LegacyGL.scene().grid.inspectReflection = true;
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            red[i] = channel(renderer.captureFrame(), 0);
        }
        System.out.println("Reflection history red " + java.util.Arrays.toString(red));
        for (int i = 0; i < red.length; i++) {
            boolean steady = i == 1 || i == 2 || i == 5 || i == 6 || i == 8 || i == 11 || i == 13;
            if ((red[i] > 80) != (history && steady))
                throw new AssertionError("Reflection history invalidation at " + i);
        }
    }

    private static void checkSecondBounce(VulkanRenderer renderer, int chunk) {
        // A roof covers the receiver. Upward rays only see a dark underside.
        // A second segment can see a colored floor lit through the adjacent opening.
        LegacyGL.glEnable(GL_TEXTURE_2D);
        LegacyGL.glBindTexture(GL_TEXTURE_2D, LegacyGL.glGenTextures());
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, 0xffff0000, 0xff0000ff, -1}));
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        float[] palette = new float[128];
        palette[4] = .05f;
        palette[6] = .15f;
        // Exercise the extended clay sprite, or the legacy cobblestone sprite when disabled.
        int floorId = TerrainLightingData.MATERIALS ? 29 : 2;
        int uv = floorId * 4;
        palette[7] = palette[uv + 3] = 1;
        int[] floor = new int[1152], roof = new int[1152], closed = new int[1152];
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            putDetail(floor, x, 14, z, 64 + floorId);
            putDetail(closed, x, 1, z, 65);
            if (x == 8) putDetail(roof, x, 1, z, 65);
        }
        int[] cells = new int[LightGrid.WORDS];
        int[] r = new int[3], b = new int[3];
        for (int i = 0; i < 97; i++) {
            int stage = i / 48;
            palette[uv] = stage == 0 ? .31f : .56f;
            palette[uv + 2] = stage == 0 ? .42f : .67f;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 1);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, floor);
                grid.put(0, 1, 0, stage == 2 ? closed : roof);
                grid.put(0, 2, 0, new int[1152]);
                grid.emitters(cells);
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var capture = renderer.captureFrame();
            r[stage] = channel(capture, 0);
            b[stage] = channel(capture, 2);
        }
        checkProbeLayers(renderer, chunk);
        LegacyGL.glDisable(GL_TEXTURE_2D);
        System.out.println("Second bounce red " + java.util.Arrays.toString(r) + " blue " + java.util.Arrays.toString(b));
        if (TerrainLightingData.SECOND_BOUNCE && (r[0] < b[0] + 12 || b[1] < r[1] + 12)
                || !TerrainLightingData.SECOND_BOUNCE && (r[0] > 35 || b[1] > 35)
                || r[2] > 35 || b[2] > 35)
            throw new AssertionError("Second bounce color or roof invalidation");
    }

    // The upward coarse probe is at y=16.5, inside the low ceiling.
    // A near site fits in the single air cell above the floor at y=15.
    private static void checkProbeLayers(VulkanRenderer renderer, int chunk) {
        if (!TerrainLightingData.SKY_TRANSPORT) return;
        boolean probes = !"false".equalsIgnoreCase(System.getProperty("fish.rt.probes"));
        boolean near = probes && Boolean.getBoolean("fish.rt.nearProbes");
        int[] floor = new int[1152], stripe = new int[1152], sealed = new int[1152];
        int[] empty = new int[1152], cells = new int[LightGrid.WORDS];
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            putDetail(floor, x, 14, z, 66);
            putDetail(sealed, x, 0, z, 65);
            if (x == 8) putDetail(stripe, x, 0, z, 65);
        }
        // The lightmap is black. Red floor texels can only contribute via
        // the white underside of the strip over the receiver.
        float[] palette = new float[64];
        palette[4] = .05f;
        palette[6] = .15f;
        palette[8] = .31f;
        palette[10] = .42f;
        palette[7] = palette[11] = 1;
        // Warm, seal, open the ceiling (cold then warm), cross a section seam,
        // move through the blend zone and teleport to a ring alias (cold then warm).
        // The transition picks one level stochastically. Observe both over a
        // sequence of frames instead of requiring both in one center pixel.
        int warmup = Boolean.getBoolean("fish.rt.fastProbes") ? 2 : 8;
        int[] endFrame = {48, 60, 60 + warmup - 1, 76, 77, 78, 86, 87, 88, 105};
        int[] red = new int[endFrame.length], green = new int[endFrame.length];
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glScalef(1, 1, .1f);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        for (int i = 0, stage = 0; i < endFrame[endFrame.length - 1]; i++) {
            if (i == endFrame[stage]) stage++;
            float distance = switch (stage) {
                case 4 -> 2.5f;
                case 5 -> 4.5f;
                case 6 -> 6;
                case 7, 8 -> 7.5f;
                default -> .5f;
            };
            int sx = stage < 8 ? 0 : -16;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(sx * 16 + 8.5, 15 + distance, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, 1);
                grid.atmosphere(3.14f, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(sx, 0, 0, floor);
                grid.put(sx, 1, 0, stage == 0 ? stripe : stage == 1 ? sealed : empty);
                grid.put(sx, 2, 0, empty);
                grid.emitters(cells);
                LegacyGL.scene().grid.inspectProbes = stage >= 2;
                LegacyGL.glTranslatef(0, -distance, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            red[stage] = stage == 6 ? Math.max(red[stage], channel(image, 0)) : channel(image, 0);
            green[stage] = stage == 6 ? Math.max(green[stage], channel(image, 1)) : channel(image, 1);
            if (stage == 2 && Math.max(red[stage], green[stage]) > 35)
                throw new AssertionError("Probe accepted before eight batches at " + i);
            if (i == 60 + warmup - 1 && near && Boolean.getBoolean("fish.rt.nearAO") && red[stage] < 80)
                throw new AssertionError("Expected valid near probe on frame " + warmup);
            if (stage == 1 && red[stage] > 35)
                throw new AssertionError("Indirect light through a solid ceiling at " + i);
        }
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        System.out.println("Probe layers red " + java.util.Arrays.toString(red)
                + " green " + java.util.Arrays.toString(green));
        if ((red[0] > green[0] + 15) != (near && TerrainLightingData.SECOND_BOUNCE))
            throw new AssertionError("Missing or spurious bounce in the one-block gap");
        if (red[8] > 35 || green[8] > 35)
            throw new AssertionError("Probe survived teleport");
        for (int stage : new int[]{3, 4, 5, 7, 9}) {
            boolean fine = near && stage != 7;
            if ((red[stage] > 80) != fine || (green[stage] > 80) != (probes && !fine))
                throw new AssertionError("Wrong probe layer at stage " + stage);
        }
        if (near && (red[6] < 65 || green[6] < 65))
            throw new AssertionError("Missing probe level in the transition zone");
        checkThirdBounce(renderer, chunk, floor, stripe, sealed, palette);
        if (near && Boolean.getBoolean("fish.rt.nearAO") && Boolean.getBoolean("fish.rt.subcellProbes"))
            checkDeepBounce(renderer, chunk);
    }

    // Same gap with a black lightmap, but no sun or lamps. The white underside
    // faces down, so the colored floor must itself see sky on a third segment.
    private static void checkThirdBounce(VulkanRenderer renderer, int chunk, int[] floor,
                                         int[] stripe, int[] sealed, float[] palette) {
        int[] cells = new int[LightGrid.WORDS], empty = new int[1152];
        int[] red = new int[5], blue = new int[5];
        int[] duration = {64, 64, 1, 64, 1};
        for (int stage = 0; stage < duration.length; stage++) {
            palette[8] = stage == 0 ? .31f : .56f;
            palette[10] = stage == 0 ? .42f : .67f;
            for (int frame = 0; frame < duration[stage]; frame++) {
                LegacyGL.glLoadIdentity();
                LegacyGL.glRotatef(90, 1, 0, 0);
                try (var scope = Display.beginTerrainLighting()) {
                    var grid = scope.voxels(8.5, 15.5, 8.5, true);
                    grid.compute(stage == 0 && frame == 0);
                    grid.reflections(palette);
                    grid.sun(0, 1, 0, 0);
                    grid.atmosphere(0, 1, 1, false);
                    grid.details(new float[16], new float[16]);
                    grid.put(0, 0, 0, floor);
                    grid.put(0, 1, 0, stage == 2 ? sealed : stripe);
                    grid.put(0, 2, 0, stage == 4 ? null : empty);
                    grid.emitters(cells);
                    LegacyGL.glTranslatef(0, -.5f, 0);
                    LegacyGL.glRotatef(-90, 1, 0, 0);
                    LegacyGL.glCallList(chunk);
                }
                var image = renderer.captureFrame();
                red[stage] = channel(image, 0);
                blue[stage] = channel(image, 2);
            }
        }
        System.out.println("Third bounce red " + java.util.Arrays.toString(red)
                + " blue " + java.util.Arrays.toString(blue));
        boolean enabled = TerrainLightingData.THIRD_BOUNCE && Boolean.getBoolean("fish.rt.nearProbes");
        if (Math.max(red[2], blue[2]) > 18)
            throw new AssertionError("Light through sealed ceiling");
        for (int stage = 0; stage < duration.length; stage++) {
            int dr = red[stage] - red[2], db = blue[stage] - blue[2];
            boolean lit = enabled && (stage == 0 || stage == 1 || stage == 3);
            if ((lit && stage == 0 ? dr < 8 : Math.abs(dr) > 3)
                    || (lit && stage != 0 ? db < 8 : Math.abs(db) > 3))
                throw new AssertionError("Third bounce color or invalidation at " + stage);
        }
    }

    // The only reflector is a wall at x=15, at least 6.25 blocks from
    // the four sites above the white floor. The receiver lightmap is black.
    private static void checkDeepBounce(VulkanRenderer renderer, int chunk) {
        int[] empty = new int[1152], cells = new int[LightGrid.WORDS];
        int[] floor = detail(8, 14, 8, 65), wall = new int[1152], roof = new int[1152];
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < 16; y++) putDetail(wall, 15, y, z, 66);
            for (int x = 0; x < 16; x++) putDetail(roof, x, 0, z, 65);
        }
        float[] palette = new float[64], lights = new float[16];
        palette[4] = .05f;
        palette[6] = .15f;
        palette[7] = palette[11] = 1;
        int[] red = new int[5], blue = new int[5];
        for (int stage = 0; stage < 5; stage++) {
            palette[8] = stage == 0 ? .31f : .56f;
            palette[10] = stage == 0 ? .42f : .67f;
            int frames = stage == 2 || stage == 4 ? 1 : 64;
            for (int i = 0; i < frames; i++) {
                LegacyGL.glLoadIdentity();
                LegacyGL.glRotatef(90, 1, 0, 0);
                try (var scope = Display.beginTerrainLighting()) {
                    var grid = scope.voxels(8.5, 15.5, 8.5, true);
                    grid.compute(stage == 0 && i == 0);
                    grid.reflections(palette);
                    grid.sun(-.8f, .6f, 0, 1);
                    grid.atmosphere(.9273f, 0, 1, false);
                    grid.details(lights, lights);
                    grid.emitters(cells);
                    for (int y = 0; y <= 2; y++) for (int x = -1; x <= 0; x++) {
                        int[] page = empty;
                        if (x == 0 && y == 0) page = floor;
                        if (x == 0 && y == 1) page = stage == 2 ? roof : stage == 4 ? null : wall;
                        grid.put(x, y, 0, page);
                    }
                    LegacyGL.glTranslatef(0, -.5f, 0);
                    LegacyGL.glRotatef(-90, 1, 0, 0);
                    LegacyGL.glCallList(chunk);
                }
                var image = renderer.captureFrame();
                red[stage] = channel(image, 0);
                blue[stage] = channel(image, 2);
            }
        }
        System.out.println("Deep wall red " + java.util.Arrays.toString(red)
                + " blue " + java.util.Arrays.toString(blue));
        for (int i = 0; i < red.length; i++) {
            boolean visible = TerrainLightingData.DEEP_BOUNCE && (i == 0 || i == 1 || i == 3);
            if ((red[i] > 35) != (visible && i == 0) || (blue[i] > 35) != (visible && i != 0))
                throw new AssertionError("Distant reflector or stale wall color at " + i);
        }
    }

    private static void checkAtmosphere(VulkanRenderer renderer, int chunk) {
        // An unlit board in front of the camera isolates in-scattering from surface shadows.
        int[] air = new int[1152], roof = new int[1152], partial = new int[1152];
        int[] canopy = new int[1152], backed = new int[1152];
        float[] leaves = new float[16];
        leaves[2] = leaves[3] = 1;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            putDetail(roof, x, 9, z, 0);
            putDetail(canopy, x, 9, z, 1);
            putDetail(backed, x, 9, z, 1);
            putDetail(backed, x, 10, z, 65);
            if (z >= 10) putDetail(partial, x, 9, z, 0);
        }
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, .5f / 16, 0);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.gluPerspective(60, 2, .1f, 64);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] water = new int[1152];
        // Water has shape code 5 but no occupancy bit. It must still end the air column.
        for (int z = 8; z < 16; z++) water[128 + (8 + 16 * (z + 16 * 6)) / 4] = 5;
        int[] red = new int[12];
        for (int i = 0; i < red.length; i++) {
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 6.5, 14.5, true);
                grid.compute(true);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, i == 5 || i == 6 ? 0 : .6f);
                grid.atmosphere(i == 6 ? 3.14f : 0, i == 5 ? 1 : 0, 1, false);
                grid.details(leaves, new float[16]);
                grid.put(0, 0, 0, i == 1 ? roof : i == 2 || i == 3 ? partial : i == 8 ? water
                        : i == 10 ? canopy : i == 11 ? backed : air);
                grid.put(0, 1, 0, i == 4 ? null : air);
                // A near board precedes the opening. A distant board belongs to the far fog pass.
                LegacyGL.glTranslatef(0, 0, i == 3 ? -3 : i == 9 ? -26 : -10);
                LegacyGL.glScalef(320, 24, 1);
                LegacyGL.glCallList(chunk);
            }
            red[i] = channel(renderer.captureFrame(), 0);
        }
        System.out.println("Sun shafts red " + java.util.Arrays.toString(red));
        if (TerrainTargets.SUN_SHAFTS && (red[0] < red[2] + 8 || red[2] < red[1] + 12 || Math.abs(red[0] - red[7]) > 2))
            throw new AssertionError("Missing or stale sun shafts");
        for (int i = 0; i < red.length; i++) {
            if (TerrainTargets.SUN_SHAFTS && (i == 0 || i == 2 || i == 7)) continue;
            if (i == 10 && TerrainTargets.SUN_SHAFTS && TerrainLightingData.FOLIAGE) {
                if (red[i] <= red[1] + 4 || red[i] >= red[0] - 4) throw new AssertionError("Leaf shaft visibility");
                continue;
            }
            if (Math.abs(red[i] - red[1]) > 2) throw new AssertionError("Sun shaft leak at frame " + i);
        }
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
    }

    private static void checkTemporal(VulkanRenderer renderer, int chunk) {
        // Use the unlit board from the atmosphere test against clear sky.
        // The probe flag changes display color only, leaving HDR history intact.
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.gluPerspective(60, 2, .1f, 64);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] red = new int[12], air = new int[1152], cells = new int[LightGrid.WORDS];
        int[] edges = new int[2], changes = new int[7];
        for (int i = 0; i <= 40; i++) {
            // Switch light levels without changing the depth, camera or grid.
            if (i == 33 || i == 34) {
                LegacyGL.glActiveTexture(GL_TEXTURE1);
                LegacyGL.glMatrixMode(GL_TEXTURE);
                LegacyGL.glLoadIdentity();
                LegacyGL.glTranslatef(.5f / 16, (i == 33 ? 15.5f : .5f) / 16, 0);
                LegacyGL.glMatrixMode(GL_MODELVIEW);
                LegacyGL.glActiveTexture(GL_TEXTURE0);
            }
            LegacyGL.glLoadIdentity();
            // A wide stationary plane keeps the same depth layer in view.
            // Turn by 6 px and then 32 px to straddle the 24 px rejection
            // threshold, even if the window has a high-DPI framebuffer.
            if (i == 37 || i == 39) {
                double focal = Display.getFramebufferWidth() * .25 * Math.sqrt(3);
                float angle = (float) Math.toDegrees(Math.atan((i == 37 ? 6 : 32) / focal));
                LegacyGL.glRotatef(angle, 0, 1, 0);
            }
            double x = i < 2 ? -.001 : i < 6 ? .001 : i < 8 ? .06 : 8.5;
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(x, 8.5, 8.5, true);
                grid.compute(i == 0 || i == 4 || i == 12);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(-1, 0, 0, air);
                grid.put(0, 0, 0, i >= 10 ? detail(1, 1, 1, 65) : air);
                grid.emitters(cells);
                LegacyGL.scene().grid.inspectTemporal = i < red.length || i >= 37;
                LegacyGL.glTranslatef(i == 35 ? 2 : 0, 0, i >= 3 && i <= 6 ? -4 : -2);
                if (i < 36) LegacyGL.glRotatef(23, 0, 0, 1);
                LegacyGL.glScalef(i < 36 ? 3 : 24, 2, 1);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            if (i < red.length) red[i] = channel(frame, 0);
            if (i >= 33 && i < 36) changes[i - 33] = channel(frame, 1);
            if (i >= 37) changes[i - 34] = channel(frame, 0);
            if (i == 12 || i == 32) {
                // The central strip contains exactly two diagonal silhouettes.
                for (int row = frame.height() * 2 / 5; row < frame.height() * 3 / 5; row++)
                    for (int col = frame.width() / 3; col < frame.width() * 2 / 3; col++) {
                        int g = frame.pixels()[(row * frame.width() + col) * 4 + 1] & 255;
                        if (g > 35 && g < 165) edges[i == 12 ? 0 : 1]++;
                    }
                if (channel(frame, 1) >= 40) throw new AssertionError("TAA damaged the board interior");
            }
        }
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        System.out.println("Temporal history red " + java.util.Arrays.toString(red)
                + ", diagonal intermediate pixels " + java.util.Arrays.toString(edges)
                + ", light, removal and turn " + java.util.Arrays.toString(changes));
        if (changes[0] < 100 || changes[1] >= 40) throw new AssertionError("TAA retained stale lighting");
        if (changes[2] < 165) throw new AssertionError("TAA retained the removed board");
        if (changes[3] < 100 || changes[4] < 100) throw new AssertionError("TAA rejected a small turn");
        if (changes[5] > 10 || changes[6] > 10) throw new AssertionError("TAA reused a rapid turn");
        for (int i = 0; i < red.length; i++) {
            boolean reuse = i == 1 || i == 2 || i == 5 || i == 6 || i == 9 || i == 11;
            if ((red[i] > 100) != reuse) throw new AssertionError("Temporal history at frame " + i);
        }
        if (edges[1] <= edges[0] + 12) throw new AssertionError("Temporal subpixel coverage missing");
    }

    // Draw one native pixel missed by the fixed HDR lattice. The unlit quad
    // is white in the legacy pass and dark after relighting. A spatial filter
    // has only sky taps here, so a dark result requires a real receiver visit.
    private static void checkReconstruction(VulkanRenderer renderer, int chunk) {
        int width = Display.getFramebufferWidth(), height = Display.getFramebufferHeight();
        int low = Math.round(width * TerrainTargets.SCALE);
        if (low == width) return;
        int x = -1;
        for (int col = 0; col < width; col++) {
            int q = (2 * col + 1) * low / (2 * width);
            if ((2 * q + 1) * width / (2 * low) != col
                    && (x < 0 || Math.abs(col - width / 2) < Math.abs(x - width / 2))) x = col;
        }
        int y = height / 2;
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.gluPerspective(60, 2, .1f, 64);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] green = new int[16], air = new int[1152];
        float pixelX = (float) (8 / (width * Math.sqrt(3)));
        float pixelY = (float) (4 / (height * Math.sqrt(3)));
        for (int i = 0; i < green.length; i++) {
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.5, 8.5, true);
                grid.compute(i == 0 || i == 15);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, air);
                if (i != 14) {
                    LegacyGL.glTranslatef((x + .5f - width * .5f) * pixelX, (height * .5f - y - .5f) * pixelY, -2);
                    LegacyGL.glScalef(5 * pixelX, .625f * pixelY, 1);
                    LegacyGL.glCallList(chunk);
                }
            }
            var frame = renderer.captureFrame();
            int index = (y * width + x) * 4 + 1;
            green[i] = frame.pixels()[index] & 255;
            if (i >= 10 && (frame.pixels()[index + (x == width - 1 ? -4 : 4)] & 255) < 100)
                throw new AssertionError("Reconstruction spread to neighboring sky");
        }
        checkMotion(renderer, chunk, x, y, low, pixelX, pixelY);
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        System.out.println("Reconstruction single pixel green " + java.util.Arrays.toString(green));
        for (int i = 10; i <= 13; i++)
            if ((green[i] < 40) != TerrainTargets.TEMPORAL_UPSCALE)
                throw new AssertionError("Missing single pixel at frame " + i);
        if (green[0] < 160 || green[14] < 150 || green[15] < 160)
            throw new AssertionError("Reconstruction leaked across removal or reset");
    }

    // Move a one-pixel-wide strip from a covered column into a hole in
    // the fixed lighting lattice. The camera moves before grid.compute(),
    // so its displacement must be recovered from the previous view.
    private static void checkMotion(VulkanRenderer renderer, int chunk, int x, int y, int low, float pixelX, float pixelY) {
        int w = Display.getFramebufferWidth(), h = Display.getFramebufferHeight();
        int step = x == 0 ? -1 : 1;
        int src = x - step;
        // At scale >= 0.5 a skipped column always has a covered neighbor.
        int q = (2 * src + 1) * low / (2 * w);
        if ((2 * q + 1) * w / (2 * low) != src) throw new AssertionError("Expected a sampled column");
        int[] values = new int[15], air = new int[1152], cells = new int[LightGrid.WORDS];
        for (int i = 0; i < values.length; i++) {
            // Also exercise a change of weather, a local edit, a 13 px
            // displacement inside TAA's 24 px limit and two consecutive holes.
            int column = (i & 1) == 0 && i != 14 ? src : x;
            int shift = column == src ? 0 : (i == 11 ? 13 : 1) * step;
            float z = i == 3 ? 4 : 2;
            LegacyGL.glLoadIdentity();
            LegacyGL.glTranslatef(shift * pixelX, i == 14 ? pixelY : 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.5, 8.5, true);
                grid.compute(i == 0 || i == 5);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, i == 9 ? 1 : 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.emitters(cells);
                grid.put(0, 0, 0, i == 7 ? detail(1, 1, 1, 65) : air);
                LegacyGL.glTranslatef(((column + .5f - w * .5f) * z * .5f - shift) * pixelX,
                        (h * .5f - y - .5f) * pixelY * z * .5f, -z);
                LegacyGL.glScalef(2.5f * z * pixelX, 3 * z * pixelY, 1);
                LegacyGL.glCallList(chunk);
            }
            var frame = renderer.captureFrame();
            int index = (y * w + column) * 4 + 1;
            values[i] = frame.pixels()[index] & 255;
            if (i == 1 && (frame.pixels()[index - step * 4] & 255) < 100)
                throw new AssertionError("Motion left a trail over the sky");
        }
        LegacyGL.glLoadIdentity();
        System.out.println("Motion probe coverage, depth, reset, edit, weather, speed, repeat " + java.util.Arrays.toString(values));
        for (int i = 0; i < values.length; i++) {
            boolean covered = ((i & 1) == 0 && i != 14) || ((i == 1 || i == 13) && TerrainTargets.TEMPORAL_UPSCALE);
            if (covered ? values[i] >= 40 : values[i] < 160)
                throw new AssertionError("Unexpected motion history at frame " + i);
        }
    }

    private static void checkExposure(VulkanRenderer renderer, int chunk) {
        // Leave the center patch unchanged while replacing the dark surround with bright sky.
        int[] red = new int[7];
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(5.5f / 16, .5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        for (int i = 0; i < red.length; i++) {
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 6.5, 14.5, true);
                grid.compute(i % 3 == 0);
                grid.reflections(new float[64]);
                grid.sun(0, 1, 0, 0);
                grid.atmosphere(0, 1, 1, false);
                grid.details(new float[16], new float[16]);
                LegacyGL.glTranslatef(0, 0, -.5f);
                if (i == 0 || i >= 4) LegacyGL.glScalef(12, 2, 1);
                LegacyGL.glCallList(chunk);
            }
            red[i] = channel(renderer.captureFrame(), 0);
        }
        System.out.println("Exposure ramp red " + java.util.Arrays.toString(red));
        if (red[0] < red[3] + 15 || Math.abs(red[0] - red[6]) > 2
                || red[0] < red[1] || red[1] < red[2] || red[2] < red[3]
                || red[3] > red[4] || red[4] > red[5] || red[5] > red[6])
            throw new AssertionError("Exposure transition or reset");
        if (ComputePipeline.EXPOSURE_RAMP && (red[1] <= red[3] || red[4] >= red[6]))
            throw new AssertionError("Instant exposure jump");
    }

    private static void checkLightingExtent(VulkanRenderer.Capture image) {
        int w = Display.getFramebufferWidth(), h = Display.getFramebufferHeight();
        if (image.width() != w || image.height() != h) throw new AssertionError("Scaled output framebuffer");
        if (FrameMetrics.ENABLED && (FrameMetrics.lightingWidth != Math.round(w * TerrainTargets.SCALE)
                || FrameMetrics.lightingHeight != Math.round(h * TerrainTargets.SCALE)))
            throw new AssertionError("Wrong lighting extent after resize");
        // An empty terrain pass must cover the entire output, including the
        // last partial group and all four native corners after resizing.
        int first = image.pixels()[1] & 255;
        for (int p : new int[]{0, w - 1, w * (h - 1), w * h - 1}) {
            int g = image.pixels()[4 * p + 1] & 255;
            if (g < 60 || Math.abs(g - first) > 5) throw new AssertionError("Sky coverage at pixel " + p + " green " + g);
        }
    }

    private static void checkCinematic(VulkanRenderer renderer, int chunk, int other) {
        int[] red = new int[11], blue = new int[11];
        for (int i = 0; i < red.length; i++) {
            if (i == 7) Display.setDisplayMode(new DisplayMode(351, 181));
            LegacyGL.glActiveTexture(GL_TEXTURE1);
            LegacyGL.glMatrixMode(GL_TEXTURE);
            LegacyGL.glLoadIdentity();
            LegacyGL.glTranslatef((i == 6 ? 14.5f : .5f) / 16, (i == 5 || i == 6 ? .5f : 15.5f) / 16, 0);
            LegacyGL.glMatrixMode(GL_MODELVIEW);
            LegacyGL.glActiveTexture(GL_TEXTURE0);
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i != 1 && i != 2 && i != 10);
                grid.reflections(new float[64]);
                float angle = i == 3 ? 1.26f : i == 5 || i == 6 ? 3.14f : 0;
                if (i >= 4 && i <= 6) grid.sun(0, 1, 0, 0);
                else grid.sun((float) -Math.sin(angle), (float) Math.cos(angle), 0, .6f);
                grid.atmosphere(angle, i == 4 ? 1 : 0, 1, false);
                grid.details(new float[16], new float[16]);
                grid.put(0, 0, 0, detail(8, 14, 8, 0));
                grid.put(0, 1, 0, i == 1 ? detail(8, 1, 8, 8) : new int[1152]);
                if (i != 8) {
                    LegacyGL.glTranslatef(0, -.5f, 0);
                    LegacyGL.glRotatef(-90, 1, 0, 0);
                    LegacyGL.glCallList(chunk);
                }
            }
            draw(other, 6); // Later draws must not be tone mapped.
            if (i == 9) draw(other, 4); // Must fail depth against the opaque quad.
            var image = renderer.captureFrame();
            if (!renderer.traced() || renderer.reusedHistory() != (i == 10)) throw new AssertionError("Cinematic state " + i);
            checkColor(image, 800 + i, 6, 0xffffff);
            if (i == 0 || i == 8) checkLightingExtent(image);
            red[i] = channel(image, 0);
            blue[i] = channel(image, 2);
        }
        System.out.println("Cinematic red " + java.util.Arrays.toString(red)
                + " blue " + java.util.Arrays.toString(blue));
        if (red[0] < red[1] + 30 || blue[1] <= red[1] || Math.abs(red[0] - red[2]) > 4
                || red[3] <= blue[3] || red[4] >= red[0] || red[5] > 35 || red[6] < blue[6] + 20
                || Math.abs(red[7] - red[0]) > 4 || blue[8] <= red[8] || Math.abs(red[9] - red[7]) > 4)
            throw new AssertionError("Cinematic daylight, snow, sky, rain, torch, resize or depth regression");
        checkEmitters(renderer, chunk);
        checkReuse(renderer, chunk);
        checkSecondBounce(renderer, chunk);
        checkSkyTransport(renderer, chunk);
        checkNearContact(renderer, chunk);
        checkFoliage(renderer, chunk);
        checkWind(renderer, chunk);
        checkBladeHistory(renderer, chunk);
        checkMaterials(renderer, chunk);
        checkReflectionHistory(renderer, chunk);
        checkAtmosphere(renderer, chunk);
        if (TerrainTargets.TAA) checkTemporal(renderer, chunk);
        if (TerrainTargets.TAA && TerrainTargets.SCALE < 1) checkReconstruction(renderer, chunk);
        checkExposure(renderer, chunk);
        checkChannels(renderer, chunk);
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(8.5f / 16, 15.5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
    }

    private static void checkQuality(VulkanRenderer renderer, int chunk) {
        // The receiver spans two adjacent cubes. The sun disk is half occluded at X=9,
        // completely clear at 8.5 and completely blocked at 9.5.
        int[] receiver = detail(8, 8, 14, 0);
        int[] other = detail(9, 8, 14, 0);
        for (int j = 0; j < receiver.length; j++) receiver[j] |= other[j];
        int[] blocker = detail(9, 8, 7, 0);
        int[] empty = new int[1152];
        int low = 255, high = 0;
        for (int i = 0; i < 31; i++) {
            LegacyGL.glLoadIdentity();
            double x = i == 0 ? 8.5 : i >= 26 ? 9.5 : 9;
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(x, 8.3, 15.5, true);
                grid.compute(i == 0);
                // Last frame also covers the clipped disk at the horizon.
                grid.sun(0, i == 30 ? .01f : .04f, 1, .6f);
                grid.details(new float[16], new float[16]);
                grid.reflections(new float[64]);
                grid.put(0, 0, 0, receiver);
                grid.put(0, 0, 1, i == 28 ? empty : blocker);
                LegacyGL.glTranslatef(0, 0, -.5f);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            if (!renderer.traced() || renderer.reusedHistory() != (i > 0 && i < 28))
                throw new AssertionError("Incorrect quality history at " + i);
            if (i == 0 || i == 28) checkColor(image, 700 + i, 4, 0xffffff);
            if (i >= 26 && i != 28) checkColor(image, 700 + i, 4, 0xb38c79);
            if (i >= 10 && i < 26) {
                int b = channel(image, 2);
                low = Math.min(low, b);
                high = Math.max(high, b);
            }
        }
        if (low < 165 || high > 238 || high - low > 12)
            throw new AssertionError("Unstable penumbra " + low + ".." + high);
        System.out.println("Penumbra blue channel over 16 frames " + low + ".." + high);
        checkSky(renderer, chunk);
    }

    private static void checkSky(VulkanRenderer renderer, int chunk) {
        // Known air above an upward face admits blue sky. Unknown pages and a
        // solid roof must remove that contribution without carrying old energy.
        int[] light = new int[256];
        java.util.Arrays.fill(light, 0xff606060);
        light[8] = 0xff202020;
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(light));
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        float[] palette = new float[64];
        palette[62] = 1;
        int[] empty = new int[1152], roof = new int[1152];
        java.util.Arrays.fill(roof, 0, 8, -1);
        for (int i = 0; i < 21; i++) {
            if (i == 18) {
                palette[60] = 1;
                palette[62] = 0;
            }
            palette[63] = i / 20f;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 15.5, 8.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, 0, .6f);
                grid.details(new float[16], new float[16]);
                for (int y = 0; y <= 2; y++)
                    for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
                        int[] page = y == 0 && x == 0 && z == 0 ? detail(8, 14, 8, 0) : empty;
                        if (y > 0 && i >= 19) page = i == 19 ? null : roof;
                        grid.put(x, y, z, page);
                    }
                LegacyGL.glTranslatef(0, -.5f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var image = renderer.captureFrame();
            int sky = channel(image, 2) - channel(image, 0);
            if (renderer.reusedHistory() != (i > 0 && i < 18))
                throw new AssertionError("Sky discontinuity or wave clock affected history at " + i);
            if ((i == 17 && sky < 7) || (i == 18 && sky > -7) || (i >= 19 && Math.abs(sky) > 2))
                throw new AssertionError("Sky leak or missing energy at " + i + ", gain " + sky);
            if (i >= 17) System.out.println("Sky blue gain at " + i + " = " + sky);
        }
        java.util.Arrays.fill(light, -1);
        light[8] = 0xff804020;
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(light));
        LegacyGL.glActiveTexture(GL_TEXTURE0);
    }

    private static int[] detail(int x, int y, int z, int code) {
        int[] words = new int[1152];
        putDetail(words, x, y, z, code);
        return words;
    }

    private static void putDetail(int[] words, int x, int y, int z, int code) {
        int bit = x + 16 * (z + 16 * y);
        words[bit >> 5] |= 1 << (bit & 31);
        int shift = 8 * (bit & 3);
        int index = 128 + (bit >> 2);
        words[index] = (words[index] & ~(255 << shift)) | (code << shift);
    }

    // Independent geometry for the test pieces. Parameterize the ray by world Z.
    private record Box(double x0, double x1, double y0, double y1, double z0, double z1) {
        boolean blocks(double x, double y) {
            if (x < x0 || x > x1) return false;
            double start = Math.max(17 + z0, 15.002 + (y0 - y) / .01);
            double end = Math.min(17 + z1, 15.002 + (y1 - y) / .01);
            return start < end;
        }
    }

    private static boolean reference(int code, double x, double y) {
        var lower = new Box(0, 1, 0, .5, 0, 1);
        var post = new Box(.375, .625, 0, 1, .375, .625);
        return switch (code) {
            case 0 -> new Box(0, 1, 0, 1, 0, 1).blocks(x, y);
            case 8 -> new Box(0, 1, 0, .125, 0, 1).blocks(x, y);
            case 15 -> new Box(0, 1, 0, 1, 0, 1).blocks(x, y);
            case 32 -> lower.blocks(x, y);
            case 48 -> new Box(0, 1, .5, 1, 0, 1).blocks(x, y);
            case 42 -> lower.blocks(x, y) || new Box(.5, 1, .5, 1, 0, 1).blocks(x, y);
            case 40 -> lower.blocks(x, y) || new Box(.5, 1, .5, 1, .5, 1).blocks(x, y);
            case 16, 17, 18 -> {
                double left = code == 18 ? .5 : 0, right = code == 17 ? .5 : 1;
                yield post.blocks(x, y) || new Box(left, right, .375, .5625, .4375, .5625).blocks(x, y)
                        || new Box(left, right, .75, .9375, .4375, .5625).blocks(x, y);
            }
            case 1 -> true;
            case 2 -> false;
            default -> throw new AssertionError(code);
        };
    }

    private static void checkDetails(VulkanRenderer renderer, int chunk) {
        // An opaque white sprite and a transparent white sprite. The displayed quad samples white.
        LegacyGL.glEnable(GL_TEXTURE_2D);
        LegacyGL.glBindTexture(GL_TEXTURE_2D, LegacyGL.glGenTextures());
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, -1, 0xffffff, -1}));
        float[] leaves = {.25f, .1f, .4f, .9f, .54f, .1f, .7f, .9f, 0, 0, 0, 0, 0, 0, 0, 0};
        // The ray enters z=17 at y + .020 and exits at y + .030.
        record Sample(int shape, float x, float y, boolean blocked) {}
        Sample[] cases = {
                new Sample(0, 8.5f, 8.5f, true),
                new Sample(8, 8.5f, 8.05f, true), new Sample(8, 8.5f, 8.2f, false),
                new Sample(15, 8.5f, 8.8f, true),
                new Sample(32, 8.25f, 8.25f, true), new Sample(32, 8.25f, 8.75f, false),
                new Sample(48, 8.25f, 8.25f, false), new Sample(48, 8.25f, 8.75f, true),
                new Sample(42, 8.25f, 8.75f, false), new Sample(42, 8.75f, 8.75f, true),
                new Sample(40, 8.75f, 8.75f, true), new Sample(40, 8.25f, 8.75f, false),
                new Sample(16, 8.5f, 8.25f, true), new Sample(16, 8.25f, 8.25f, false),
                new Sample(17, 8.25f, 8.45f, true), new Sample(18, 8.25f, 8.45f, false),
                new Sample(48, 8.25f, 8.475f, true), // crosses midplane inside the cell
                new Sample(48, 8.25f, 8.45f, false),
                new Sample(1, 8.5f, 8.5f, true), new Sample(2, 8.5f, 8.5f, false)
        };
        // Keep the whole reconstruction footprint on one side of the tested boundary.
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glScalef(1, 16, 1);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        for (int i = 0; i < cases.length; i++) {
            var sample = cases[i];
            if (reference(sample.shape, sample.x - 8, sample.y - 8) != sample.blocked)
                throw new AssertionError("CPU geometry mismatch for " + sample);
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(sample.x, sample.y, 15.5, true);
                if (COMPUTE) grid.compute(false);
                grid.sun(0, .01f, 1, .6f);
                grid.details(leaves, new float[16]);
                grid.put(0, 0, 0, detail(8, 8, 14, 0));
                var blocker = detail(8, 8, 1, sample.shape);
                grid.put(0, 0, 1, blocker);
                geometry(grid, blocker);
                LegacyGL.glTranslatef(0, 0, -.5f);
                LegacyGL.glCallList(chunk);
            }
            checkColor(renderer.captureFrame(), 100 + i, 4, sample.blocked ? 0xb38c79 : 0xffffff);
            if (COMPUTE && !renderer.traced()) throw new AssertionError("Missing compute dispatch for " + sample);
            if (NATIVE && !renderer.tracedNative()) throw new AssertionError("Missing native dispatch for " + sample);
        }

        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] light = new int[256];
        java.util.Arrays.fill(light, -1);
        light[0] = 0xff000000;
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(light));
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(8.5f / 16, .5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        for (int i = 0; i < 8; i++) {
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.5, 15.5, true);
                if (COMPUTE) grid.compute(false);
                grid.sun(0, 1, 0, 0);
                float[] lights = {8.5f, 8.5f, 19.5f, 14, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
                if (i == 2) lights[3] = 0; // removed
                if (i == 4) lights[2] = 16.5f; // blocker behind light
                if (i == 5) lights[1] = 6.5f; // downward
                if (i == 6) lights[2] = 30; // outside range
                if (i == 7) System.arraycopy(new float[]{8.5f, 8.5f, 16.5f, 14}, 0, lights, 4, 4);
                grid.details(leaves, lights);
                grid.put(0, 0, 1, switch (i) {
                    case 1 -> new int[1152];
                    case 3 -> null;
                    case 5 -> detail(8, 7, 1, 0);
                    default -> detail(8, 8, 1, 0);
                });
                LegacyGL.glTranslatef(0, 0, -.5f);
                LegacyGL.glCallList(chunk);
            }
            int expected = switch (i) {
                case 0, 5 -> 0x595959;
                case 7 -> 0xbababa; // one of two lights blocked, weight 7.5 / (7.5 + 10.5)
                default -> 0xffffff;
            };
            checkColor(renderer.captureFrame(), 200 + i, 4, expected);
            if (COMPUTE && !renderer.traced()) throw new AssertionError("Missing torch compute dispatch");
        }
    }

    private static void checkSplitPass(VulkanRenderer renderer, int chunk, int other) {
        LegacyGL.glLoadIdentity();
        try (var scope = Display.beginTerrainLighting()) {
            var grid = scope.voxels(8.5, 8.5, 15.5, true);
            grid.compute(false);
            grid.sun(0, 1, 0, 0);
            grid.details(new float[16], new float[]{8.5f, 8.5f, 19.5f, 14, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0});
            LegacyGL.glTranslatef(0, 0, -.5f);
            LegacyGL.glCallList(chunk);
            draw(other, 6);
            LegacyGL.glLoadIdentity();
            LegacyGL.glTranslatef(-2f / 9, 0, -.5f);
            LegacyGL.glCallList(chunk);
        }
        var capture = renderer.captureFrame();
        if (renderer.traced()) throw new AssertionError("Split terrain used a partial G-buffer");
        checkColor(capture, 400, 4, 0x595959);
        checkColor(capture, 400, 6, 0xffffff);
    }

    private static void checkWater(VulkanRenderer renderer, int chunk) {
        // A white receiver and a red brick sprite. Only the water quad is drawn.
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, 0xffff0000, 0xffff0000, -1}));
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(8.5f / 16, 15.5f / 16, 0);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        LegacyGL.glEnable(GL_BLEND);
        LegacyGL.glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        int minWave = 255, maxWave = 0, firstWave = 0;
        for (int i = 0; i < (QUALITY ? 31 : 13); i++) {
            // Shift the entire test scene by a multiple of the spatial period into negative coordinates.
            int sx = i == 30 ? -1_500_000 : 0;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef((float) Math.toDegrees(Math.asin(.2)), 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5 + 16.0 * sx, 8.95, 1.5, true);
                grid.compute(false);
                grid.sun(0, 1, 0, .6f);
                float[] palette = new float[64];
                palette[0] = palette[1] = i == 5 ? .05f : -.1f;
                palette[2] = palette[3] = .1f;
                palette[4] = palette[5] = .4f;
                palette[6] = palette[7] = .6f;
                palette[62] = .8f;
                palette[63] = i < 13 ? -1 : i == 30 ? 0 : (i - 13) / 16f;
                if (i != 7) grid.reflections(palette);
                int[] surface = detail(8, 8, 1, i == 4 ? 0 : 5);
                java.util.Arrays.fill(surface, 0, 128, 0);
                grid.put(sx, 0, 0, surface);
                int[] behind = switch (i) {
                    case 1, 2 -> new int[1152];
                    case 3 -> null;
                    case 10, 12 -> detail(8, 9, 14, 48); // clear under an upper slab
                    case 11 -> detail(8, 9, 14, 32);     // lower slab blocks the ray
                    default -> detail(8, 9, 14, 65);
                };
                int[] far = i == 2 ? null : new int[1152];
                grid.put(sx, 0, -1, behind);
                grid.put(sx, 0, -2, far);
                if (NATIVE) {
                    // Ensure an opaque pass and a nonempty TLAS even when the reflected wall is absent.
                    int[] anchor = detail(0, 0, 0, 0);
                    grid.put(1, 0, 0, anchor);
                    var scene = new SectionSurface();
                    scene.detailed(1, 0, 0, anchor);
                    scene.detailed(0, 0, 0, surface);
                    scene.detailed(0, 0, -1, behind);
                    scene.detailed(0, 0, -2, far);
                    publish(grid, scene);
                    LegacyGL.glPushMatrix();
                    LegacyGL.glTranslatef(3, 0, 0);
                    LegacyGL.glCallList(chunk);
                    LegacyGL.glPopMatrix();
                }
            }
            try (var scope = Display.beginTerrainLighting()) {
                if (i == 8) LegacyGL.glTranslatef(0, 0, .01f); // mismatched camera
                scope.water();
                LegacyGL.glPushMatrix();
                LegacyGL.glTranslatef(0, -.1f, -.489898f);
                if (i != 6) LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glCallList(chunk);
                LegacyGL.glPopMatrix();
                if (i == 12) {
                    // This quad wins the depth-free Metal position pass but loses the real depth test.
                    // Its ray intersects the upper slab. The visible layer must still reflect sky.
                    LegacyGL.glTranslatef(0, -.05f, -.244949f);
                    LegacyGL.glRotatef(-90, 1, 0, 0);
                    LegacyGL.glCallList(chunk);
                }
            }
            // Reflectance at cos(theta)=.2 is .362. A miss reflects blue sky.
            int expected = switch (i) {
                case 0, 9, 11 -> 0xeda3a3;
                case 1, 10, 12 -> 0xa3a3ed;
                default -> 0xffffff;
            };
            var water = renderer.captureFrame();
            if ("cinematic".equals(MODE) && renderer.traced() != (i != 7))
                throw new AssertionError("Unexpected cinematic water state " + i);
            if ("cinematic".equals(MODE) && LegacyGL.scene().vk.supportsHdrWater
                    && (i == 1 || i == 10 || i == 12)) {
                if (channel(water, 2) <= channel(water, 0) + 8 || channel(water, 1) < 180)
                    throw new AssertionError("Missing atmospheric sky reflection " + i);
            } else if (i < 13) checkColor(water, 500 + i, 4, expected);
            else {
                int g = channel(water, 1);
                minWave = Math.min(minWave, g);
                maxWave = Math.max(maxWave, g);
                if (i == 13) firstWave = g;
                if (i >= 29 && (Math.abs(firstWave - g) > 1 || maxWave - minWave < 4))
                    throw new AssertionError("Missing or discontinuous waves " + minWave + ".." + maxWave);
                if (i == 29) System.out.println("Water reflection green channel " + minWave + ".." + maxWave);
            }
            if (NATIVE && renderer.nativeWater() != (i != 4 && i != 7 && i != 8))
                throw new AssertionError("Unexpected native water path at " + i);
        }
        LegacyGL.glDisable(GL_BLEND);
    }

    private static void checkPool(VulkanRenderer renderer, int chunk) {
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, 0xffff0000, 0xffff0000, -1}));
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        LegacyGL.glMatrixMode(GL_TEXTURE);
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef(.5f / 16, 15.5f / 16, 0);
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.gluPerspective(60, 2, .1f, 64);
        LegacyGL.glMatrixMode(GL_MODELVIEW);
        int[] red = new int[25], blue = new int[25], air = new int[1152];
        for (int i = 0; i < red.length; i++) {
            int floor = i == 1 ? 3 : 8;
            int sx = i == 21 ? -1_500_000 : 0;
            int[] page = new int[1152];
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                putDetail(page, x, floor - 1, z, 0);
                if (i >= 13 && i < 21) putDetail(page, x, 13, z, 0);
                for (int y = floor; y <= 8; y++) {
                    int bit = x + 16 * (z + 16 * y);
                    page[128 + bit / 4] |= 5 << (8 * (bit & 3));
                }
            }
            float[] palette = new float[64];
            palette[0] = palette[1] = -.1f;
            palette[2] = palette[3] = .1f;
            palette[63] = i < 2 || i >= 22 ? -1 : i == 21 ? 0 : ((i - 2) % 8) / 8f;
            LegacyGL.glLoadIdentity();
            LegacyGL.glRotatef(90, 1, 0, 0);
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(sx * 16.0 + 8.5, 11.875, 8.5, true);
                grid.compute(true);
                grid.sun(0, 1, 0, .6f);
                grid.atmosphere(0, 0, 1, false);
                grid.reflections(palette);
                grid.details(new float[16], new float[16]);
                grid.put(sx, 0, 0, page);
                grid.put(sx, 1, 0, air);
                grid.put(sx, 2, 0, air);
                // The off-axis reflection crosses X=16 before it reaches the sky.
                for (int sy = 0; sy <= 2; sy++) grid.put(sx + 1, sy, 0, air);
                LegacyGL.glPushMatrix();
                LegacyGL.glTranslatef(0, floor - 11.875f, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glScalef(130, 10, 1);
                LegacyGL.glCallList(chunk);
                LegacyGL.glPopMatrix();
                if (i >= 23) {
                    // A red strip ends at a known screen edge. Move it above the
                    // waterline on the next frame without changing its projection.
                    float d = i == 23 ? 3.87f : 2.5f;
                    LegacyGL.glMatrixMode(GL_TEXTURE);
                    LegacyGL.glPushMatrix();
                    LegacyGL.glTranslatef(.5f, 0, 0);
                    LegacyGL.glMatrixMode(GL_MODELVIEW);
                    LegacyGL.glPushMatrix();
                    LegacyGL.glTranslatef(d * .3f, -d, 0);
                    LegacyGL.glRotatef(-90, 1, 0, 0);
                    LegacyGL.glScalef(d, 1, 1);
                    LegacyGL.glCallList(chunk);
                    LegacyGL.glPopMatrix();
                    LegacyGL.glMatrixMode(GL_TEXTURE);
                    LegacyGL.glPopMatrix();
                    LegacyGL.glMatrixMode(GL_MODELVIEW);
                }
            }
            try (var scope = Display.beginTerrainLighting()) {
                scope.water();
                LegacyGL.glTranslatef(0, -3, 0);
                LegacyGL.glRotatef(-90, 1, 0, 0);
                LegacyGL.glScalef(50, 4, 1);
                LegacyGL.glCallList(chunk);
            }
            var capture = renderer.captureFrame();
            red[i] = channel(capture, 0);
            blue[i] = channel(capture, 2);
            if (i >= 22) {
                int x = (int) Math.ceil(capture.width() * (.5 + .1 * Math.sqrt(3)) - .5);
                int offset = (capture.height() / 2 * capture.width() + x) * 4;
                blue[i] = capture.pixels()[offset + (capture.bgra() ? 0 : 2)] & 255;
            }
        }
        System.out.println("Pool red " + java.util.Arrays.toString(red) + " blue " + java.util.Arrays.toString(blue));
        if (GraphicsPipeline.WATER_OPTICS && (red[0] < red[1] + 35 || blue[1] < red[1] + 25))
            throw new AssertionError("Missing depth-dependent water absorption");
        if (!GraphicsPipeline.WATER_OPTICS && Math.abs(red[0] - red[1]) > 2)
            throw new AssertionError("Water optics bypass changed shallow or deep color");
        if (Math.abs(red[2] - red[21]) > 2 || Math.abs(red[2] - red[10]) > 2)
            throw new AssertionError("Water phase at negative coordinates or after a full cycle");
        var lit = java.util.Arrays.stream(red, 2, 10).summaryStatistics();
        var covered = java.util.Arrays.stream(red, 13, 21).summaryStatistics();
        if ((lit.getMax() - lit.getMin() >= 8) != GraphicsPipeline.CAUSTICS || covered.getMax() - covered.getMin() > 4)
            throw new AssertionError("Missing or unshadowed caustics");
        if ((blue[22] - blue[23] > 50) != GraphicsPipeline.REFRACTION || Math.abs(blue[22] - blue[24]) > 8)
            throw new AssertionError("Refracted strip or foreground rejection");
        LegacyGL.glMatrixMode(GL_PROJECTION);
        LegacyGL.glLoadIdentity();
        LegacyGL.glMatrixMode(GL_MODELVIEW);
    }

    private static int[] bounceWall(int code) {
        int[] page = new int[1152];
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++) putDetail(page, x, y, 1, code);
        return page;
    }

    // A gray receiver at Z=15 looks toward an undrawn wall at Z=17.
    // All lightmap entries are equal, so direct shadows cannot change its color.
    private static void checkBounce(VulkanRenderer renderer, int chunk) {
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 4, 1, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(new int[]{-1, 0xffff0000, 0xff0000ff, -1}));
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        LegacyGL.glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        LegacyGL.glActiveTexture(GL_TEXTURE1);
        int[] light = new int[256];
        java.util.Arrays.fill(light, 0xff404040);
        LegacyGL.glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, 16, 16, 0, GL_BGRA,
                GL_UNSIGNED_INT_8_8_8_8_REV, IntBuffer.wrap(light));
        LegacyGL.glActiveTexture(GL_TEXTURE0);
        float[] palette = new float[64];
        palette[4] = .32f;
        palette[6] = .42f;
        palette[8] = .58f;
        palette[10] = .68f;
        palette[7] = palette[11] = 1;
        int[] red = bounceWall(65), blue = bounceWall(66), empty = new int[1152];
        int[] receiver = detail(8, 8, 14, 0);
        int[] roof = new int[1152];
        java.util.Arrays.fill(roof, 0, 8, -1); // solid horizontal layer at Y=16
        for (int i = 0; i < 60; i++) {
            LegacyGL.glLoadIdentity();
            try (var scope = Display.beginTerrainLighting()) {
                var grid = scope.voxels(8.5, 8.5, 15.5, true);
                grid.compute(i == 0);
                grid.reflections(palette);
                grid.sun(0, 1, i == 51 ? 1 : -1, (i >= 34 && i <= 51) || i >= 54 ? .6f : 0);
                float[] lights = new float[16];
                if (i < 34 || i == 53) {
                    lights[0] = lights[1] = 8.5f;
                    lights[2] = i == 53 ? 18.5f : 15.75f;
                    lights[3] = 14;
                }
                grid.details(new float[16], lights);
                grid.put(0, 0, 0, receiver);
                int[] wall = i == 32 ? null : i == 33 ? empty : i < 16 ? red : blue;
                grid.put(0, 0, 1, wall);
                if (NATIVE) {
                    var scene = new SectionSurface();
                    scene.detailed(0, 0, 0, receiver);
                    scene.detailed(0, 0, 1, wall);
                    if (i >= 55) for (int z = -1; z <= 1; z++) scene.detailed(0, 1, z, roof);
                    publish(grid, scene);
                }
                // Along -Z,+Y the sunlight ray leaves the wall through known sky.
                for (int y = 1; y <= 2; y++)
                    for (int z = -1; z <= 1; z++)
                        grid.put(0, y, z, i >= 55 && y == 1 ? roof : empty);
                grid.put(0, 0, -1, empty);
                // Two compatible consecutive draws exercise the indirect path when batching is enabled.
                LegacyGL.glTranslatef(-4f / 9, 0, -.5f);
                LegacyGL.glCallList(chunk);
                LegacyGL.glTranslatef(4f / 9, 0, 0);
                LegacyGL.glCallList(chunk);
            }
            var capture = renderer.captureFrame();
            if (!renderer.traced()) throw new AssertionError("Missing GI dispatch");
            if (NATIVE && renderer.nativeBounce() != (i != 52))
                throw new AssertionError("Unexpected native bounce path at " + i);
            if (i == 15 || i == 31 || i == 50) {
                if (!renderer.reusedHistory()) throw new AssertionError("Missing GI history");
                int offset = (capture.height() / 2 * capture.width() + capture.width() / 2) * 4;
                int r = capture.pixels()[offset + (capture.bgra() ? 2 : 0)] & 255;
                int g = capture.pixels()[offset + 1] & 255;
                int b = capture.pixels()[offset + (capture.bgra() ? 0 : 2)] & 255;
                int gain = i == 15 ? r - g : b - g;
                int leak = i == 15 ? b - g : r - g;
                if (gain < 9 || Math.abs(leak) > 2)
                    throw new AssertionError("Indirect color at " + i + " RGB " + r + "," + g + "," + b);
            }
            if ((i == 16 || i == 32 || i == 34 || i == 51 || i == 55) && renderer.reusedHistory())
                throw new AssertionError("Stale GI history at " + i);
            if (i == 32 || i == 33 || i == 51 || i == 52 || i == 53 || i >= 55) {
                checkColor(capture, 600 + i, 2, 0x404040);
                checkColor(capture, 600 + i, 4, 0x404040);
            }
        }
    }

    private static void checkColor(VulkanRenderer.Capture capture, int frame, int column, int expected) {
        int x = (2 * column + 1) * capture.width() / 18;
        int offset = (capture.height() / 2 * capture.width() + x) * 4;
        for (int i = 0; i < 3; i++) {
            int actual = capture.pixels()[offset + (capture.bgra() ? 2 - i : i)] & 255;
            int linear = expected >> (16 - 8 * i) & 255;
            int srgb = (int) Math.round(255 * (1.055 * Math.pow(linear / 255.0, 1 / 2.4) - .055));
            if (Math.min(Math.abs(actual - linear), Math.abs(actual - srgb)) > 3)
                throw new AssertionError("Grid frame " + frame + " column " + column + " channel " + i
                        + " got " + actual + ", expected " + linear + " or " + srgb);
        }
    }

    private static int compile(boolean chunk) {
        int id = LegacyGL.glGenLists(1);
        if (chunk) Display.beginChunkList(id, GL_COMPILE);
        else LegacyGL.glNewList(id, GL_COMPILE);
        LegacyGL.glEnableClientState(GL_VERTEX_ARRAY);
        LegacyGL.glVertexPointer(3, 0, FloatBuffer.wrap(new float[]{
                -.1f,-.8f,0, .1f,-.8f,0, .1f,.8f,0, -.1f,.8f,0}));
        LegacyGL.glEnableClientState(GL_COLOR_ARRAY);
        LegacyGL.glColorPointer(4, true, 0, ByteBuffer.allocate(16).putLong(-1).putLong(-1).flip());
        LegacyGL.glClientActiveTexture(GL_TEXTURE1);
        LegacyGL.glEnableClientState(GL_TEXTURE_COORD_ARRAY);
        LegacyGL.glTexCoordPointer(2, 0, ShortBuffer.allocate(8));
        LegacyGL.glClientActiveTexture(GL_TEXTURE0);
        LegacyGL.glDrawArrays(GL_QUADS, 0, 4);
        LegacyGL.glEndList();
        return id;
    }

    private static void draw(int id, int column) {
        LegacyGL.glLoadIdentity();
        LegacyGL.glTranslatef((column - 4) * 2f / 9, 0, 0);
        LegacyGL.glCallList(id);
    }

    private static void check(VulkanRenderer.Capture capture) {
        for (int i = 0; i < 9; i++) {
            int x = (2 * i + 1) * capture.width() / 18;
            int offset = (capture.height() / 2 * capture.width() + x) * 4;
            int r = capture.pixels()[offset + (capture.bgra() ? 2 : 0)] & 255;
            int g = capture.pixels()[offset + 1] & 255;
            int b = capture.pixels()[offset + (capture.bgra() ? 0 : 2)] & 255;
            boolean cyan = i == 1 || i == 2 || i == 4;
            // Swapchains can be linear or sRGB. Both encode the tinted red below 140.
            if (g < 250 || b < 250 || (cyan ? r < 45 || r > 140 : r < 250))
                throw new AssertionError("Unexpected RGB at column " + i + ": " + r + "," + g + "," + b);
        }
    }
}
