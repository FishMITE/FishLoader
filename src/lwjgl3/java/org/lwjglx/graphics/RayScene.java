package org.lwjglx.graphics;

import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Predicate;
import org.lwjglx.graphics.TerrainLightingScope.Instance;

/** Renderer-facing contract for immutable terrain geometry and per-slot uploads. */
public interface RayScene extends AutoCloseable {
    int VERTEX_BYTES = 32;
    void enqueue(int id, int x, int y, int z, List<byte[]> batches, boolean translucent);
    void remove(int id);
    void clear();
    void poll(int x, int y, int z, boolean drain);
    int pending();
    boolean streaming();
    Snapshot snapshot(int x, int y, int z);
    @Override void close();

    interface DistantMesh {
        float[] positions();
        int[] attributes();
    }

    interface Budget {
        Snapshot select(Snapshot scene, Predicate<float[]> resident, long maxWords, boolean drain);
        boolean partial();
        int queued();
        int trimmed();
        String stats();
    }

    // Indexed by rayQueryGetIntersectionInstanceIdEXT. Offsets point at
    // (packed normal, three sets of float U, float V, RGBA8) per primitive.
    record Snapshot(int x, int y, int z, List<Instance> instances, List<int[]> tables, long words, List<? extends DistantMesh> coarse) {
    }

    /** Append immutable tables to a frame-local arena. Repack only when
     * the header or tail runs out of space, after this slot's fence. */
    static final class Arena {
        private final IdentityHashMap<int[], Integer> offsets = new IdentityHashMap<>();
        private int header, tail;

        public int update(Snapshot scene, ByteBuffer destination, boolean resized, java.util.function.BiConsumer<Integer, Integer> flush) {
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

    static int normal(float[] p, int i) {
        float a = p[i+3] - p[i], b = p[i+4] - p[i+1], c = p[i+5] - p[i+2];
        float d = p[i+6] - p[i], e = p[i+7] - p[i+1], f = p[i+8] - p[i+2];
        float x = b*f - c*e, y = c*d - a*f, z = a*e - b*d;
        float length = (float)Math.sqrt(x*x + y*y + z*z);
        if (!(length > 0)) return 0;
        return (Math.round(x / length * 127) & 255) | ((Math.round(y / length * 127) & 255) << 8)
                | ((Math.round(z / length * 127) & 255) << 16);
    }

}
