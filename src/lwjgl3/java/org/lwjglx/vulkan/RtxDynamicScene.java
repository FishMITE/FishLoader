package org.lwjglx.vulkan;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjglx.graphics.TerrainLightingScope.Instance;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

import static org.lwjgl.opengl.GL11.*;

/** CPU capture on the render thread. Only two new BLAS at most per frame, even for
 * articulated models with hundreds of display list calls. Terrain stays immutable. */
final class RtxDynamicScene {
    static final int WORLD = 2, HAND = 4;
    static final int LIGHTS = 16, REPROJECTION = 4 + LIGHTS * 8, HEADER = REPROJECTION + 16, ROW = 20;
    private static final int[] CORNERS = {0, 1, 2, 2, 3, 0};
    private static final int MAX_TRIANGLES = 65536, MAX_TEXELS = (4 << 20) + 2;
    private static final boolean ENTITIES = enabled("entities"), HANDS = enabled("hand");
    private static boolean enabled(String name) {
        return !"false".equalsIgnoreCase(System.getProperty("fish.rtx." + name));
    }

    static final class Skin {
        final int width, height;
        final int[] pixels;
        long version;
        Skin(int w, int h) {
            width = w;
            height = h;
            pixels = new int[Math.multiplyExact(w, h)];
        }
        void upload(int x, int y, int w, int h, IntBuffer source) {
            version++;
            for (int j = 0; j < h; j++)
                source.get(source.position() + j*w, pixels, (y+j)*width+x, w);
        }
    }

    private static final class Scope {
        final long key;
        final int kind, material;
        int part;
        Scope(long key, int kind, int material) {
            this.key = key;
            this.kind = kind;
            this.material = material;
        }
    }

    private record Part(long key, int kind, int ordinal) {}
    private record Pose(Matrix4f transform, Skin skin, int count, byte[] vertices) {}
    private record Light(float x, float y, float z, int kind, float intensity, float radius) {}
    private final ArrayDeque<Scope> stack = new ArrayDeque<>();
    private final BitSet depthOnly = new BitSet(), shadows = new BitSet();
    private final Set<Long> traced = new HashSet<>();
    private final List<Light> lights = new ArrayList<>();
    private final IdentityHashMap<Skin, Integer> offsets = new IdentityHashMap<>();
    private final List<Skin> skins = new ArrayList<>();
    private final Batch models = new Batch(), hand = new Batch();
    private Map<Part, Pose> previous = Map.of(), poses = new HashMap<>();
    private int texels, rejected, prevX, prevY, prevZ, ox, oy, oz;
    private boolean submitted, held;
    private int previousClock, lens;

    void lens(float clock,float radius,float focus) {
        previousClock = Float.floatToRawIntBits(clock);
        lens = (Float.floatToFloat16(radius) & 65535) | (Float.floatToFloat16(focus) << 16);
    }
    private final Vector3f handMin = new Vector3f(), handMax = new Vector3f();

    void scope(long key, int kind, int material) {
        if (kind == 0) {
            if (!stack.isEmpty()) stack.pop();
        } else stack.push(new Scope(key, kind, material));
    }

    boolean capturing() { return !stack.isEmpty(); }
    boolean depthOnly(int draw) { return submitted && depthOnly.get(draw); }
    boolean skip(int draw) { return submitted && shadows.get(draw); }

    static int origin(double v) { return (int)Math.floor(v / 16) * 16; }

    void light(TerrainLightingData grid, double x, double y, double z, int kind, float intensity, boolean held) {
        if (lights.size() >= LIGHTS || kind < 1 || kind > 9 || !Float.isFinite(intensity) || intensity <= 0) return;
        var center = held ? grid.inverse.transformPosition(new Vector3f(.28f,-.21f,-.38f))
                : new Vector3f((float)(x-grid.x), (float)(y-grid.y), (float)(z-grid.z));
        if (!center.isFinite()) return;
        center.add((float)(grid.x-origin(grid.x)), (float)(grid.y-origin(grid.y)), (float)(grid.z-origin(grid.z)));
        if (held && lights.isEmpty()) {
            this.held = true;
            handMin.set(Float.POSITIVE_INFINITY);
            handMax.set(Float.NEGATIVE_INFINITY);
        }
        lights.add(new Light(center.x, center.y, center.z, kind, Math.min(2, intensity), held ? 0f : kind == 4 ? .58f : .19f));
    }

    // Undo view and rebase in double precision before converting to the GPU's local coordinates.
    // The hand uses the game's own FOV. Convert its view-plane extents to world-camera extents.
    static Matrix4f transform(TerrainLightingData grid, Matrix4f model, Matrix4f projection, boolean hand) {
        var world = new Matrix4f().translation((float)(grid.x-origin(grid.x)), (float)(grid.y-origin(grid.y)),
                (float)(grid.z-origin(grid.z))).mul(grid.inverse);
        if (hand) {
            var lens = new Matrix4f(grid.clip).mul(grid.inverse);
            world.scale(projection.m00()/lens.m00(), projection.m11()/lens.m11(), 1);
        }
        return world.mul(model);
    }

    void capture(LegacyScene scene, LegacyScene.Draw draw) {
        var scope = stack.peek();
        if (scope.kind == 3) {
            if (traced.contains(scope.key)) shadows.set(draw.index());
            return;
        }
        boolean first = scope.kind == 2;
        if (first ? !HANDS : !ENTITIES) return;
        var mesh = draw.mesh();
        var style = draw.style();
        if (mesh.chunk || mesh.indices != null || mesh.count == 0 || draw.clip() != null || draw.lineWidth() != 0
                || !style.writeDepth() || style.selection() || style.bias() || style.colorMask() != 15
                || style.depth() == GL_EQUAL - GL_NEVER || draw.color().w < .99f
                || !(style.blend().equals(LegacyScene.Blend.REPLACE) || style.blend().equals(LegacyScene.Blend.ALPHA))
                || (mesh.mode != GL_QUADS && mesh.mode != GL_TRIANGLES)
                || scene.enabled.contains(GL_TEXTURE_GEN_S)) return;
        var bytes = mesh.dynamic != null ? mesh.dynamic : mesh.modelVertices;
        var skin = scene.textures.modelSkin();
        if (bytes == null || skin == null || mesh.count % (mesh.mode == GL_QUADS ? 4 : 3) != 0) return;
        var grid = scene.grid;
        var pose = transform(grid, scene.model, scene.projection, first);
        if (!pose.isFinite() || !pose.isAffine() || Math.abs(pose.determinant3x3()) < 1e-12f) return;
        var part = new Part(scope.key, scope.kind, scope.part++);
        var before = grid.reset ? null : previous.get(part);
        boolean matched = before != null && before.skin == skin && before.count == mesh.count
                && before.vertices.length == bytes.length;
        var old = matched
                ? new Matrix4f(before.transform).translateLocal(prevX-origin(grid.x), prevY-origin(grid.y), prevZ-origin(grid.z))
                : pose;
        var batch = first ? hand : models;
        int faces = mesh.mode == GL_QUADS ? mesh.count / 2 : mesh.count / 3;
        if (batch.count + faces > MAX_TRIANGLES || (!offsets.containsKey(skin) && texels + 2 + skin.pixels.length > MAX_TEXELS)) {
            rejected++;
            return;
        }
        int texture = offsets.computeIfAbsent(skin, value -> {
            int start = texels;
            texels += 2 + value.pixels.length;
            skins.add(value);
            return start;
        });
        if (!batch.append(bytes, mesh.mode, pose, old, scene.texture[0], draw.color(), texture, scope.material, draw.alpha(),
                matched ? before.vertices : null)) {
            rejected++;
            return;
        }
        if (first && held && scope.material == lights.getFirst().kind) {
            // Track the actual equipped model, including the swing and lowering animation.
            var point = new Vector3f();
            for (int i = 9*(batch.count-faces); i < 9*batch.count; i += 3) {
                point.set(batch.xyz[i],batch.xyz[i+1],batch.xyz[i+2]);
                handMin.min(point);
                handMax.max(point);
            }
        }
        poses.put(part, new Pose(pose, skin, mesh.count,bytes));
        if (!first) traced.add(scope.key);
        depthOnly.set(draw.index());
    }

    static final class Batch {
        int count;
        float[] xyz = new float[0], last;
        int[] rows = new int[0];

        private static int tint(int rgba, Vector4f color) {
            int packed = 0;
            for (int k = 0; k < 4; k++)
                packed |= Math.round(((rgba >>> (8*k)) & 255) * Math.clamp(color.get(k), 0f, 1f)) << (k*8);
            return packed;
        }

        boolean append(byte[] bytes, int mode, Matrix4f pose, Matrix4f old, Matrix4f texture,
                       Vector4f color, int skin, int material, float alpha) {
            return append(bytes,mode,pose,old,texture,color,skin,material,alpha,bytes);
        }

        boolean append(byte[] bytes, int mode, Matrix4f pose, Matrix4f old, Matrix4f texture,
                       Vector4f color, int skin, int material, float alpha, byte[] prior) {
            var lastVertices = ByteBuffer.wrap(prior == null ? bytes : prior).order(ByteOrder.nativeOrder());
            int stride = VertexArrays.STRIDE;
            int vertices = mode == GL_QUADS ? 4 : 3;
            if (bytes.length == 0 || bytes.length % (vertices * stride) != 0) return false;
            int faces = bytes.length / stride / vertices * (vertices == 4 ? 2 : 1);
            if (faces + count > MAX_TRIANGLES) return false;
            if ((count+faces)*9 > xyz.length) {
                int size = Math.min(MAX_TRIANGLES, Math.max(128, (count+faces)*2));
                xyz = Arrays.copyOf(xyz, size*9);
                rows = Arrays.copyOf(rows, size*ROW);
            }
            var src = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder());
            var point = new Vector3f();
            for (int f = 0; f < faces; f++) {
                int row = (count+f)*ROW, start = (count+f)*9;
                for (int j = 0; j < 3; j++) {
                    int i = (vertices == 4 ? (f/2)*4 + CORNERS[(f%2)*3+j] : 3*f+j)*stride;
                    float x = src.getFloat(i), y = src.getFloat(i+4), z = src.getFloat(i+8);
                    pose.transformPosition(x,y,z,point);
                    if (!point.isFinite()) return false;
                    xyz[start+j*3] = point.x;
                    xyz[start+j*3+1] = point.y;
                    xyz[start+j*3+2] = point.z;
                    old.transformPosition(lastVertices.getFloat(i),lastVertices.getFloat(i+4),lastVertices.getFloat(i+8),point);
                    if (!point.isFinite()) return false;
                    int prev = row+11+j*3;
                    rows[prev] = Float.floatToRawIntBits(point.x);
                    rows[prev+1] = Float.floatToRawIntBits(point.y);
                    rows[prev+2] = Float.floatToRawIntBits(point.z);
                    texture.transformPosition(src.getFloat(i+12),src.getFloat(i+16),0,point);
                    if (!point.isFinite()) return false;
                    rows[row+1+3*j] = Float.floatToRawIntBits(point.x);
                    rows[row+2+3*j] = Float.floatToRawIntBits(point.y);
                    rows[row+3+3*j] = tint(src.getInt(i+20), color);
                }
                rows[row] = RtxScene.normal(xyz,start) | (material & 127) << 24 | (prior == null ? Integer.MIN_VALUE : 0);
                rows[row+10] = skin | (Math.round(Math.clamp(alpha,0f,1f)*255) << 24);
            }
            count += faces;
            return true;
        }

        void release() {
            count = 0;
            last = null;
            xyz = new float[0];
            rows = new int[0];
        }

        void instance(List<Instance> instances, int mask) {
            if (count == 0) { last = null; return; }
            if (last == null || last.length != count*9 || !Arrays.equals(last,0,last.length,xyz,0,count*9))
                last = Arrays.copyOf(xyz, count*9);
            instances.add(new Instance(last,0,0,0,mask));
        }
    }

    int flags() { return (models.count > 0 ? 512 : 0) | (hand.count > 0 ? 1024 : 0) | (lights.isEmpty() ? 0 : 2048); }
    int bytes() { return 4*(HEADER + ROW*(models.count+hand.count) + texels); }
    int triangles() { return models.count + hand.count; }
    String diagnostics() {
        return " actors=" + traced.size() + " modelTriangles=" + models.count + " handTriangles=" + hand.count
                + " movingLights=" + lights.size() + " dynamicBytes=" + bytes() + " rejectedDraws=" + rejected;
    }

    List<Instance> instances(RtxScene.Snapshot world) {
        if (triangles() == 0) {
            models.last = hand.last = null;
            return world.instances();
        }
        var all = new ArrayList<>(world.instances());
        models.instance(all, WORLD);
        hand.instance(all, HAND);
        return List.copyOf(all);
    }

    // Frame-local texture cache. A changing pose moves only the triangle prefix. Invalidate
    // texel ranges on reorder, animation, buffer replacement or a changed prefix length.
    static final class Upload {
        private record Region(int offset, long version) {}
        // A frame slot can sit idle after leaving a world. Its upload metadata must
        // not keep unloaded CPU texture mirrors alive until the next RTX dispatch.
        private final Map<Skin, Region> uploaded = new WeakHashMap<>();

        void write(RtxDynamicScene frame, ByteBuffer buffer, int sections, boolean resized,
                   BiConsumer<Integer,Integer> flush) {
            if (resized) uploaded.clear();
            var out = buffer.asIntBuffer();
            frame.writeGeometry(out,sections);
            flush.accept(0,out.position()*4);
            uploaded.keySet().retainAll(frame.offsets.keySet());
            for (var skin : frame.skins) {
                int start = out.position();
                Region old = uploaded.get(skin);
                if (old == null || old.offset != start || old.version != skin.version) {
                    out.put(skin.width).put(skin.height).put(skin.pixels);
                    uploaded.put(skin,new Region(start,skin.version));
                    flush.accept(4*start,4*(out.position()-start));
                } else out.position(start+2+skin.pixels.length);
            }
        }
    }

    private void writeGeometry(IntBuffer out, int sections) {
        if (held && handMin.isFinite()) {
            var light = lights.getFirst();
            var source = new Vector3f(handMin).lerp(handMax,.5f);
            source.y += (handMax.y-handMin.y)*(light.kind == 1 ? .33f : .07f);
            lights.set(0,new Light(source.x,source.y,source.z,light.kind,light.intensity,light.radius));
        }
        out.put(sections).put(models.count).put(HEADER + ROW*triangles()).put(lights.size());
        for (var light : lights) {
            out.put(Float.floatToRawIntBits(light.x)).put(Float.floatToRawIntBits(light.y)).put(Float.floatToRawIntBits(light.z))
                    .put(light.kind).put(Float.floatToRawIntBits(light.intensity)).put(Float.floatToRawIntBits(light.radius))
                    .put(0).put(0);
        }
        out.put(10,previousClock).put(11,lens);
        out.position(HEADER);
        out.put(models.rows,0,models.count*ROW).put(hand.rows,0,hand.count*ROW);
    }

    void submitted(RtxScene.Snapshot world) {
        submitted = true;
        ox = world.x(); oy = world.y(); oz = world.z();
    }

    void finish() {
        previous = submitted ? poses : Map.of();
        poses = new HashMap<>();
        prevX = ox; prevY = oy; prevZ = oz;
        stack.clear();
        models.count = hand.count = texels = rejected = 0;
        depthOnly.clear();
        shadows.clear();
        traced.clear();
        lights.clear();
        skins.clear();
        offsets.clear();
        submitted = held = false;
    }

    void clear() {
        finish();
        previous = Map.of();
        models.release();
        hand.release();
    }
}
