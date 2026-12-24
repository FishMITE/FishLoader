package org.lwjglx.vulkan;

import org.lwjglx.graphics.TerrainLightingScope.Instance;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Opaque and translucent display lists per section, independent of camera/frustum visibility. */
final class RtxScene {
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};
    private static final int WORDS = 10;
    private final TreeMap<Integer, Mesh> meshes = new TreeMap<>();
    private Snapshot last;

    private record Mesh(int x, int y, int z, float[] positions, int[] attributes, RtxDistantMesh coarse) {}
    private record Pending(int x, int y, int z, boolean water, FutureTask<Mesh> job) {}
    private final TreeMap<Integer, Pending> pending = new TreeMap<>();
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(1,2,10,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(32),Thread.ofPlatform().daemon().name("RTX terrain ",0).factory(),
            new ThreadPoolExecutor.CallerRunsPolicy());
    private final boolean streaming = !"false".equalsIgnoreCase(System.getProperty("fish.rtx.streaming"));
    { workers.allowCoreThreadTimeOut(true); }
    int pending() { return pending.size(); }
    boolean streaming() { return streaming; }

    void close() {
        clear();
        workers.shutdownNow();
    }

    // The list owns immutable vertex snapshots. Workers only see arrays, never GL state,
    // the world or a Vulkan handle. Only the render thread can publish a result.
    void enqueue(int id, int x, int y, int z, List<byte[]> batches, boolean translucent) {
        cancel(id);
        if (!streaming || batches.isEmpty()) {
            publish(id,x,y,z,batches,translucent);
            return;
        }
        Mesh old = meshes.get(id);
        if (old != null && (old.x!=x || old.y!=y || old.z!=z)) remove(id);
        var input = List.copyOf(batches);
        var task = new FutureTask<>(() -> prepare(x,y,z,input,translucent,true));
        pending.put(id,new Pending(x,y,z,translucent,task));
        workers.execute(task);
    }

    private void cancel(int id) {
        var old = pending.remove(id);
        if (old != null) {
            old.job.cancel(false);
            workers.remove(old.job);
        }
    }

    void poll(int x,int y,int z,boolean drain) {
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            var item = entry.getValue();
            if (!item.job.isDone()) {
                if (!drain && !item.water && RtxSceneBudget.distance(item.x-x,item.y-y,item.z-z)>32) continue;
                // Claim a queued near-field job directly, without waiting for the far queue.
                if (workers.remove(item.job)) item.job.run();
            }
            try {
                Mesh mesh = item.job.get();
                int id = entry.getKey();
                it.remove();
                install(id,mesh);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while collecting RTX terrain",e);
            } catch (java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException("Failed to prepare RTX terrain",e.getCause());
            }
        }
    }

    // Indexed by rayQueryGetIntersectionInstanceIdEXT. Offsets point at
    // (packed normal, three sets of float U, float V, RGBA8) per primitive.
    record Snapshot(int x, int y, int z, List<Instance> instances, List<int[]> tables, long words, List<RtxDistantMesh> coarse) {
    }

    /** Append immutable tables to a frame-local arena. Repack only when
     * the header or tail runs out of space, after this slot's fence. */
    static final class Arena {
        private final IdentityHashMap<int[], Integer> offsets = new IdentityHashMap<>();
        private int header, tail;

        int update(Snapshot scene, ByteBuffer destination, boolean resized, java.util.function.BiConsumer<Integer, Integer> flush) {
            int capacity = destination.capacity() / Integer.BYTES;
            int entries = scene.tables.size();
            long end = tail;
            if (!resized && entries <= header) {
                for (int[] table : scene.tables) if (!offsets.containsKey(table)) end += table.length;
            }
            if (resized || entries > header || end > capacity) {
                offsets.clear();
                header = tail = Math.min(Math.max(entries * 2, 1024), capacity - (int)scene.words + entries);
            }
            var out = destination.asIntBuffer();
            int start = tail;
            for (var table : scene.tables) {
                var offset = offsets.get(table);
                if (offset == null) {
                    offsets.put(table, offset = tail);
                    out.put(tail, table);
                    tail += table.length;
                }
                out.put(offset);
            }
            flush.accept(0, entries * 4);
            if (tail > start) flush.accept(start * 4, (tail - start) * 4);
            return tail * 4;
        }
    }

    void clear() {
        for (var item : pending.values()) item.job.cancel(false);
        workers.purge();
        pending.clear();
        meshes.clear();
        last = null;
    }

    void remove(int id) {
        cancel(id);
        if (meshes.remove(id) != null) last = null;
    }

    void publish(int id, int x, int y, int z, List<byte[]> batches) {
        publish(id, x, y, z, batches, false);
    }

    void publish(int id, int x, int y, int z, List<byte[]> batches, boolean translucent) {
        cancel(id);
        install(id,prepare(x,y,z,batches,translucent,false));
    }

    private static Mesh prepare(int x,int y,int z,List<byte[]> batches,boolean translucent,boolean simplify) {
        int quads = 0;
        for (var batch : batches) {
            if (batch.length % (4 * VertexArrays.STRIDE) != 0) return null;
            quads = Math.addExact(quads, batch.length / (4 * VertexArrays.STRIDE));
        }
        if (quads == 0) return null;
        float[] xyz = new float[Math.multiplyExact(quads, 18)];
        int[] table = new int[Math.multiplyExact(quads, 2 * WORDS)];
        int triangle = 0;
        for (var batch : batches) {
            var buffer = ByteBuffer.wrap(batch).order(ByteOrder.nativeOrder());
            for (int q = 0; q < batch.length; q += 4 * VertexArrays.STRIDE) {
                for (int side = 0; side < 2; side++) {
                    int start = triangle * 9, row = triangle * WORDS;
                    for (int i = 0; i < 3; i++) {
                        int source = q + QUAD[side * 3 + i] * VertexArrays.STRIDE;
                        for (int k = 0; k < 3; k++) {
                            xyz[start + 3*i + k] = buffer.getFloat(source + 4*k);
                            table[row + 1 + 3*i + k] = buffer.getInt(source + 12 + 4*k);
                        }
                    }
                    // Bit 24 is transmission. Bits 25..30 encode the +U and -V axes.
                    table[row] = normal(xyz, start) | (translucent ? 1 << 24 : spriteAxes(xyz,start,table,row) << 25);
                    triangle++;
                }
            }
        }
        var full = new RtxDistantMesh(xyz,table);
        return new Mesh(x,y,z,xyz,table,simplify ? full.simplify() : full);
    }

    private void install(int id, Mesh mesh) {
        if (mesh == null) {
            remove(id);
            return;
        }
        // Preserve both BLAS identities on lightmap-only changes and on pure tint edits.
        var old = meshes.get(id);
        if (old != null && Arrays.equals(old.positions, mesh.positions)) {
            if (old.x == mesh.x && old.y == mesh.y && old.z == mesh.z && Arrays.equals(old.attributes, mesh.attributes)) return;
            var far = mesh.coarse;
            if (far.positions()==mesh.positions) far = new RtxDistantMesh(old.positions,mesh.attributes);
            else if (Arrays.equals(old.coarse.positions(),far.positions()))
                far = new RtxDistantMesh(old.coarse.positions(),far.attributes());
            mesh = new Mesh(mesh.x,mesh.y,mesh.z,old.positions,mesh.attributes,far);
        }
        meshes.put(id,mesh);
        last = null;
    }

    // Cube sprites may be rotated or mirrored on either triangle. Reject
    // degenerate and non-axis-aligned bases instead of guessing a rotation.
    static int spriteAxes(float[] p, int i, int[] words, int row) {
        float u = Float.intBitsToFloat(words[row+1]), v = Float.intBitsToFloat(words[row+2]);
        float du = Float.intBitsToFloat(words[row+4])-u, dv = Float.intBitsToFloat(words[row+5])-v;
        float su = Float.intBitsToFloat(words[row+7])-u, sv = Float.intBitsToFloat(words[row+8])-v;
        float det = du*sv - dv*su;
        if (!Float.isFinite(det) || Math.abs(det) < 1e-14f) return 0;
        float sign = Math.signum(det);
        int tangent = axis(p,i,sv*sign,-dv*sign);
        int green = axis(p,i,su*sign,-du*sign);
        if (tangent == 0 || green == 0 || (tangent-1)%3 == (green-1)%3) return 0;
        return tangent | (green << 3);
    }

    private static int axis(float[] p, int i, float a, float b) {
        float x = a*(p[i+3]-p[i]) + b*(p[i+6]-p[i]);
        float y = a*(p[i+4]-p[i+1]) + b*(p[i+7]-p[i+1]);
        float z = a*(p[i+5]-p[i+2]) + b*(p[i+8]-p[i+2]);
        float length2 = x*x + y*y + z*z;
        if (x*x > length2*.9999f) return x > 0 ? 1 : 4;
        if (y*y > length2*.9999f) return y > 0 ? 2 : 5;
        if (z*z > length2*.9999f) return z > 0 ? 3 : 6;
        return 0;
    }

    static int normal(float[] p, int i) {
        float a = p[i+3] - p[i], b = p[i+4] - p[i+1], c = p[i+5] - p[i+2];
        float d = p[i+6] - p[i], e = p[i+7] - p[i+1], f = p[i+8] - p[i+2];
        float x = b*f - c*e, y = c*d - a*f, z = a*e - b*d;
        float length = (float)Math.sqrt(x*x + y*y + z*z);
        if (!(length > 0)) return 0;
        return (Math.round(x / length * 127) & 255) | ((Math.round(y / length * 127) & 255) << 8)
                | ((Math.round(z / length * 127) & 255) << 16);
    }

    Snapshot snapshot(int x, int y, int z) {
        if (last != null && last.x == x && last.y == y && last.z == z) return last;
        var instances = new ArrayList<Instance>();
        var tables = new ArrayList<int[]>();
        var coarse = new ArrayList<RtxDistantMesh>();
        long words = meshes.size();
        for (var mesh : meshes.values()) {
            instances.add(new Instance(mesh.positions, mesh.x - x, mesh.y - y, mesh.z - z, 1));
            tables.add(mesh.attributes);
            coarse.add(mesh.coarse);
            words += mesh.attributes.length;
        }
        return last = new Snapshot(x, y, z, List.copyOf(instances), List.copyOf(tables), words, List.copyOf(coarse));
    }
}
