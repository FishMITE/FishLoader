package org.lwjglx.vulkan;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjglx.graphics.TerrainLightingScope.Instance;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** Render-thread mirror. Unchanged pages retain their versions across frames and swapchain rebuilds. */
public final class TerrainLightingData {
    private static final AtomicLong IDS = new AtomicLong();
    long sessionId = IDS.incrementAndGet();

    void reload() {
        sessionId = IDS.incrementAndGet();
        clearGeometry();
    }

    void clearGeometry() {
        instances = lastGeometry = null;
        lastPositions = null;
        lastTranslations = null;
        solidInstances = 0;
    }

    static final int SLOTS = 512;
    private static final int HEADER = 112, STRIDE = 4 + 128;
    static final int PALETTE_BYTES = (VulkanContext.CINEMATIC ? 36 : 16) * 16;
    static final boolean FOLIAGE = VulkanContext.CINEMATIC && !"false".equalsIgnoreCase(System.getProperty("fish.rt.foliage"));
    static final boolean FOLIAGE_AA = FOLIAGE && !"false".equalsIgnoreCase(System.getProperty("fish.rt.foliageAA"));
    static final boolean WIND = FOLIAGE && !VulkanContext.RTX && !"false".equalsIgnoreCase(System.getProperty("fish.rt.wind"));
    static final boolean CONTACTS = FOLIAGE && !"false".equalsIgnoreCase(System.getProperty("fish.rt.contactShadows"));
    public static final boolean MATERIALS = VulkanContext.CINEMATIC && !"false".equalsIgnoreCase(System.getProperty("fish.rt.materials"));
    static final boolean REFLECTION_HISTORY = MATERIALS && !"false".equalsIgnoreCase(System.getProperty("fish.rt.reflectionHistory"));
    static final boolean SKY_TRANSPORT = VulkanContext.CINEMATIC && Boolean.getBoolean("fish.rt.skyTransport");
    static final boolean SECOND_BOUNCE = VulkanContext.CINEMATIC && !"false".equalsIgnoreCase(System.getProperty("fish.rt.secondBounce"))
            && !"false".equalsIgnoreCase(System.getProperty("fish.rt.probes"));
    static final boolean THIRD_BOUNCE = SKY_TRANSPORT && SECOND_BOUNCE && Boolean.getBoolean("fish.rt.thirdBounce")
            && !"false".equalsIgnoreCase(System.getProperty("fish.rt.spatialLights"));
    static final boolean DEEP_BOUNCE = THIRD_BOUNCE && Boolean.getBoolean("fish.rt.deepBounce");
    public static final boolean MATERIAL_MAPS = MATERIALS && !"false".equalsIgnoreCase(System.getProperty("fish.rt.materialMaps"));
    static final boolean ROUGH_REFLECTIONS = MATERIALS && Boolean.getBoolean("fish.rt.roughReflections");
    public static final int MAP_WORDS = 32 * 32 * 32;
    static final int MAX_MAP_WORDS = VulkanContext.RTX ? MAP_WORDS * 51 : MAP_WORDS;
    static final int LIGHT_WORDS = 4096 * 12;
    private static final int EXTRA = VulkanContext.CINEMATIC ? (LIGHT_WORDS + SLOTS) * 4 : 0;
    static final int BYTES = HEADER + 128 + SLOTS * (STRIDE + 1024) * 4 + PALETTE_BYTES + EXTRA + (MATERIAL_MAPS ? MAX_MAP_WORDS * 4 : 0);
    final boolean detailed;
    final int headerSize, stride, bytes;
    private final float[] detail;
    final long[] versions = new long[SLOTS];
    final int[] pages;
    private final BitSet waterPages = VulkanContext.NATIVE_WATER ? new BitSet(SLOTS) : null;
    List<Instance> instances;
    int solidInstances;
    private float[][] lastPositions;
    private int[] lastTranslations;
    private List<Instance> lastGeometry;

    void geometry(float[][] positions, int[] translations, int solids) {
        if (positions != lastPositions || translations != lastTranslations) {
            var parts = new ArrayList<Instance>(positions.length);
            for (int i = 0; i < positions.length; i++) {
                if (positions[i].length == 0 || positions[i].length % 9 != 0)
                    throw new IllegalArgumentException("Expected nonempty triangle list");
                parts.add(new Instance(positions[i],
                        translations[3*i], translations[3*i+1], translations[3*i+2]));
            }
            lastPositions = positions;
            lastTranslations = translations;
            lastGeometry = List.copyOf(parts);
        }
        instances = lastGeometry;
        solidInstances = solids;
    }

    boolean compute, reset, reflections;
    boolean inspectReuse, inspectChannels, inspectProbes, inspectProbePhase, inspectReflection, inspectBlades, inspectTemporal;
    float[] palette;
    final Vector4f glass = new Vector4f();
    long revision, environmentRevision;
    int[] emitters, maps;
    final int[] reject = VulkanContext.CINEMATIC ? new int[SLOTS] : null;
    private final BitSet changed = VulkanContext.CINEMATIC ? new BitSet(SLOTS) : null;
    private int[] previousEmitters;
    private boolean hasLights;

    void emitters(int[] cells) {
        if (!compute || reject == null || cells.length != LIGHT_WORDS)
            throw new IllegalArgumentException("Expected cinematic light grid");
        emitters = cells;
        if (cells == previousEmitters) return;
        hasLights = false;
        for (int i = 0; i < cells.length; i += 12) {
            hasLights |= cells[i] != 0;
            if (previousEmitters == null || Arrays.equals(cells, i, i + 12, previousEmitters, i, i + 12)) continue;
            int cell = i / 12;
            changed.set(((cell >> 1) & 7) | ((cell >> 2) & 56) | ((cell >> 3) & 448));
        }
        previousEmitters = cells;
    }

    // Probe connection + up to 18 blocks between reflectors + a 24-block sun/sky ray.
    void prepareHistory() {
        int diffuseRadius = SECOND_BOUNCE && (sun.w > 0 || SKY_TRANSPORT) && emitters != null ? 3 : 2;
        // A 24-block reflection followed by a shadow ray can also reach the third ring.
        int radius = REFLECTION_HISTORY ? 3 : diffuseRadius;
        if (changed.cardinality() > 32) {
            Arrays.fill(reject, 1);
            return;
        }
        Arrays.fill(reject, 0);
        for (int i = changed.nextSetBit(0); i >= 0; i = changed.nextSetBit(i + 1)) {
            for (int dx = -radius; dx <= radius; dx++)
                for (int dy = -radius; dy <= radius; dy++)
                    for (int dz = -radius; dz <= radius; dz++) {
                        int slot = ((i + dx) & 7) | ((i + dz * 8) & 56) | ((i + dy * 64) & 448);
                        // Even the longest diffuse path (under 44.3 blocks including bias) cannot cross two
                        // 32-block gaps. Keep diagonal edits out of unrelated GI histories.
                        int outerAxes = (Math.abs(dx) == 3 ? 1 : 0) + (Math.abs(dy) == 3 ? 1 : 0)
                                + (Math.abs(dz) == 3 ? 1 : 0);
                        if (outerAxes == 0 || (diffuseRadius == 3 && (!SKY_TRANSPORT || outerAxes == 1)))
                            reject[slot] = 1;
                        else if (reject[slot] == 0) reject[slot] = 2; // Reflection only.
                    }
        }
        // Bit 2 identifies the indirect neighborhood. Ray histories still
        // reject the entire radius. Only unsampled native pixels can wait
        // for their next direct visit outside the changed sections.
        if (TerrainTargets.TEMPORAL_UPSCALE && !changed.isEmpty())
            for (int i = 0; i < reject.length; i++)
                if (reject[i] != 0 && !changed.get(i)) reject[i] |= 4;
    }

    private float lastWind;

    void submitted() {
        if (changed != null) changed.clear();
        if (FOLIAGE_AA && reflections) lastWind = Math.max(0, palette[63]);
    }

    final Matrix4f clip = new Matrix4f();
    float projectionX, projectionY;
    final Matrix4f inverse = new Matrix4f();
    final Vector4f environment = new Vector4f();
    final Vector4f sun = new Vector4f();
    double x, y, z;

    int bufferSize() {
        int extra = palette != null || (VulkanContext.GI && detailed) ? PALETTE_BYTES + EXTRA : 0;
        return bytes + extra + (maps == null ? 0 : maps.length * 4);
    }

    boolean skyTransport() {
        return SKY_TRANSPORT && emitters != null && reflections && VulkanContext.GI;
    }

    public boolean hasSpatialEmitters() { return emitters != null && hasLights; }

    public List<Instance> instances() { return instances; }
    public int solidInstances() { return solidInstances; }
    public Vector4f sun() { return sun; }

    public boolean indirect() {
        // The first light follows four leaf UV rectangles. Its W component is zero for an empty list.
        return VulkanContext.GI && reflections && (sun.w > 0 || skyTransport()
                || (emitters != null ? hasLights : detail[16 + 3] > 0));
    }

    void reflections(float[] colors, int[] materialMaps) {
        if (!MATERIAL_MAPS) materialMaps = null;
        if (materialMaps != null && materialMaps.length != MAP_WORDS
                && !(VulkanContext.RTX && (materialMaps.length == 3 * MAP_WORDS
                || materialMaps.length == 15 * MAP_WORDS || materialMaps.length == MAX_MAP_WORDS)))
            throw new IllegalArgumentException("Unexpected material map size");
        boolean rtxPalette = VulkanContext.RTX && colors.length == 148;
        if (!compute || (!rtxPalette && colors.length != 64 && colors.length != PALETTE_BYTES / 4
                && !(VulkanContext.CINEMATIC && colors.length == 128)))
            throw new IllegalArgumentException("Unexpected reflection palette size");
        if (palette == null) palette = new float[PALETTE_BYTES / 4];
        boolean extended = colors.length >= 128;
        boolean atlasChanged = extended && !Arrays.equals(colors, 64, 124, palette, 64, 124);
        if (VulkanContext.RTX) {
            float u = rtxPalette ? colors[144] : 0, v = rtxPalette ? colors[145] : 0;
            float u1 = rtxPalette ? colors[146] : 0, v1 = rtxPalette ? colors[147] : 0;
            atlasChanged |= !glass.equals(u, v, u1, v1);
            glass.set(u, v, u1, v1);
        }
        if (!extended && palette.length > 64) {
            for (int i = 64; i < 124; i++) atlasChanged |= palette[i] != 0;
            if (atlasChanged) Arrays.fill(palette, 64, 124, 0);
        }
        if (VulkanContext.CINEMATIC) {
            if (colors.length > 128) atlasChanged |= !Arrays.equals(colors, 128, 140, palette, 128, 140);
            else {
                for (int i = 128; i < 140; i++) atlasChanged |= palette[i] != 0;
                Arrays.fill(palette, 128, 140, 0);
            }
        }
        // Allow smooth weather changes but reject abrupt sky changes in quality mode.
        // The water clock is independent of diffuse history.
        boolean skyChanged = VulkanContext.QUALITY && (Math.abs(colors[60] - palette[60]) > .06f
                || Math.abs(colors[61] - palette[61]) > .06f || Math.abs(colors[62] - palette[62]) > .06f);
        if (VulkanContext.GI && (skyChanged || maps != materialMaps || atlasChanged || !Arrays.equals(colors, 0, 60, palette, 0, 60))) {
            revision++;
            environmentRevision++;
        }
        maps = materialMaps;
        System.arraycopy(colors, 0, palette, 0, Math.min(colors.length, palette.length));
        if (VulkanContext.CINEMATIC) {
            palette[124] = MATERIALS ? 1 : 0;
            palette[125] = DEEP_BOUNCE ? 3 : THIRD_BOUNCE ? 2 : SECOND_BOUNCE ? 1 : 0; // extra diffuse segments per probe ray
            palette[126] = maps == null ? 0 : maps.length / MAP_WORDS;
            palette[127] = ROUGH_REFLECTIONS ? 1 : 0;
            palette[140] = FOLIAGE ? 1 : 0;
            palette[141] = WIND ? 1 : 0;
            palette[142] = CONTACTS ? 1 : 0;
            // Zero disables foliage AA. The previous submitted phase is independent of the frame slot.
            palette[143] = FOLIAGE_AA ? 1 + lastWind : 0;
        }
        reflections = true;
    }

    public TerrainLightingData(boolean detailed) {
        this.detailed = detailed;
        detail = detailed ? new float[32] : null;
        headerSize = HEADER + (detailed ? 128 : 0);
        stride = STRIDE + (detailed ? 1024 : 0);
        pages = new int[SLOTS * stride];
        bytes = headerSize + pages.length * 4;
    }

    void details(float[] leafUV, float[] lights) {
        if (!detailed || leafUV.length != 16 || lights.length != 16)
            throw new IllegalArgumentException("Expected four leaf rectangles and four lights in detailed mode");
        System.arraycopy(leafUV, 0, detail, 0, 16);
        System.arraycopy(lights, 0, detail, 16, 16);
    }

    public boolean begin(Matrix4f view, double x, double y, double z) {
        instances = null;
        solidInstances = 0;
        compute = reset = reflections = false;
        inspectReuse = inspectChannels = inspectProbes = inspectProbePhase = inspectReflection = inspectBlades = inspectTemporal = false;
        emitters = null;
        environment.zero();
        sun.set(0, 0, 0, -1);
        if (detailed) Arrays.fill(detail, 0);
        this.x = x;
        this.y = y;
        this.z = z;
        return view.invert(inverse).isFinite();
    }

    boolean sameLights(float[] last) {
        return emitters == null ? Arrays.equals(detail, last) : Arrays.equals(detail, 0, 16, last, 0, 16);
    }

    void copyLights(float[] last) {
        System.arraycopy(detail, 0, last, 0, detail.length);
    }

    void header(ByteBuffer out) {
        inverse.get(0, out);
        coordinate(out, 0, x);
        coordinate(out, 4, y);
        coordinate(out, 8, z);
        // Mode 2 shares the cinematic atmosphere with diffuse rays and probes.
        int mode = skyTransport() ? 2 : indirect() ? 1 : 0;
        out.putInt(76, mode).putFloat(92, emitters != null ? -1 : solidInstances);
        sun.get(96, out);
        if (detailed) out.asFloatBuffer().put(HEADER / 4, detail, 0, detail.length);
    }

    private static void coordinate(ByteBuffer out, int offset, double value) {
        int section = (int) Math.floor(value / 16);
        out.putInt(64 + offset, section).putFloat(80 + offset, (float) (value - section * 16.0));
    }

    // One conservative height per two Z rows. A nibble of 15 covers both 15 and 16.
    // Reserve the all-zero label for unknown. Empty pages overestimate one band by one block.
    private static int label(int[] words) {
        if (words == null) return 0;
        int bounds = 0;
        for (int band = 0; band < 8; band++) {
            for (int y = 15; y >= 0; y--) {
                if (words[y * 8 + band] == 0) continue;
                bounds |= Math.min(y + 1, 15) << (4 * band);
                break;
            }
        }
        return bounds == 0 ? 1 : bounds;
    }

    // Translucent terrain can be glass, ice or distant water. Avoid replaying the
    // entire pass into a full-resolution Metal texture when there is no nearby water.
    private static boolean hasWater(int[] words) {
        if (words == null) return false;
        for (int i = 128; i < words.length; i++) {
            int codes = words[i] ^ 0x05050505; // VoxelShape.WATER in any of the four bytes
            if (((codes - 0x01010101) & ~codes & 0x80808080) != 0) return true;
        }
        return false;
    }

    boolean nearbyWater() {
        if (waterPages == null) return false;
        double ex = x + inverse.m30(), ey = y + inverse.m31(), ez = z + inverse.m32();
        for (int i = waterPages.nextSetBit(0); i >= 0; i = waterPages.nextSetBit(i + 1)) {
            int offset = i * stride;
            double dx = Math.max(0, Math.abs(ex - (pages[offset] * 16.0 + 8)) - 8);
            double dy = Math.max(0, Math.abs(ey - (pages[offset+1] * 16.0 + 8)) - 8);
            double dz = Math.max(0, Math.abs(ez - (pages[offset+2] * 16.0 + 8)) - 8);
            if (dx * dx + dy * dy + dz * dz <= 25 * 25) return true;
        }
        return false;
    }

    void put(int sx, int sy, int sz, int[] words) {
        if (words != null && words.length != stride - 4) throw new IllegalArgumentException("Unexpected voxel page size");
        int slot = (sx & 7) | (sz & 7) << 3 | (sy & 7) << 6;
        int offset = slot * stride;
        int bounds = label(words);
        if (pages[offset] == sx && pages[offset + 1] == sy && pages[offset + 2] == sz
                && pages[offset + 3] == bounds && (words == null
                || Arrays.equals(pages, offset + 4, offset + stride, words, 0, words.length))) return;
        if (waterPages != null) waterPages.set(slot, hasWater(words));
        pages[offset] = sx;
        pages[offset + 1] = sy;
        pages[offset + 2] = sz;
        pages[offset + 3] = bounds;
        if (words != null) System.arraycopy(words, 0, pages, offset + 4, words.length);
        if (changed != null) changed.set(slot);
        versions[slot]++;
        revision++;
    }

    public double x() { return x; }
    public double y() { return y; }
    public double z() { return z; }
    public Matrix4f clip() { return clip; }
    public Matrix4f inverse() { return inverse; }
    public Vector4f glass() { return glass; }
    public Vector4f environment() { return environment; }
    public float[] palette() { return palette; }
    public int[] maps() { return maps; }
    public int[] emitters() { return emitters; }
    public boolean reset() { return reset; }
    public long environmentRevision() { return environmentRevision; }
    public long sessionId() { return sessionId; }
}
