package org.lwjglx.vulkan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import org.lwjglx.graphics.TerrainLightingScope.Instance;

/** Admit nearby sections first. A slot may only reference complete BLAS + attribute table pairs. */
final class RtxSceneBudget {
    private final int builds, triangles, lod;
    private final long bytes;
    private RtxScene.Snapshot source, result;
    private boolean complete;
    private int queued, trimmed, fresh, simplified;
    private long estimate;

    RtxSceneBudget() {
        this(Math.clamp(Integer.getInteger("fish.rtx.builds", 8), 1, 256),
                Math.clamp(Integer.getInteger("fish.rtx.buildTriangles", 65536), 1024, 4194304),
                Math.clamp(Integer.getInteger("fish.rtx.sceneMiB", 512), 32, 8192) * 1048576L,
                Math.clamp(Integer.getInteger("fish.rtx.lod", 96), 48, 256));
    }

    RtxSceneBudget(int builds, int triangles, long bytes, int lod) {
        this.builds = builds;
        this.triangles = triangles;
        this.bytes = bytes;
        this.lod = lod;
    }

    static int distance(int x, int y, int z) {
        // Chebyshev distance between section origins. The whole central 5³ is protected.
        return Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
    }

    RtxScene.Snapshot select(RtxScene.Snapshot scene, Predicate<float[]> resident, long maxWords, boolean drain) {
        if (scene == source && complete) {
            fresh = 0;
            return result;
        }
        var order = new ArrayList<Integer>();
        for (int i=0; i<scene.instances().size(); i++) order.add(i);
        order.sort(Comparator.comparingInt(i -> {
            Instance p = scene.instances().get(i);
            return (scene.tables().get(i)[0] & 0x01000000)!=0 ? -1 : distance(p.x(),p.y(),p.z());
        }));
        long words = 0, reservedWords = 0;
        int cost = 0, far = 0;
        estimate = queued = trimmed = fresh = simplified = 0;
        var parts = new ArrayList<Instance>();
        var tables = new ArrayList<int[]>();
        for (int i : order) {
            Instance p = scene.instances().get(i);
            int[] table = scene.tables().get(i);
            int d = distance(p.x(),p.y(),p.z());
            boolean required = d <= 32 || (table[0] & 0x01000000) != 0;
            var coarse = scene.coarse().get(i);
            boolean reduced = d >= lod && coarse.positions() != p.xyz();
            if (reduced) {
                p = new Instance(coarse.positions(),p.x(),p.y(),p.z(),1);
                table = coarse.attributes();
            }
            int faces = p.xyz().length / 9;
            long size = 4096L + faces * 80L + 8L * (table.length+1);
            // The budget is on living terrain, not dynamic actors or transient scratch.
            if (!required && (estimate + size > bytes || reservedWords + table.length + 1 > maxWords)) {
                trimmed++;
                continue;
            }
            // Reserve space even while waiting. Otherwise tiny distant objects can
            // repeatedly displace the next closer section on every other frame.
            estimate += size;
            reservedWords += table.length+1;
            if (!resident.test(p.xyz())) {
                if (!drain && !required && (far >= builds || (far > 0 && cost+faces > triangles))) {
                    queued++;
                    continue;
                }
                fresh++;
                if (!required) { cost += faces; far++; }
            }
            if (reduced) simplified++;
            words += table.length+1;
            parts.add(p);
            tables.add(table);
        }
        source = scene;
        complete = queued == 0;
        if (result == null || result.x()!=scene.x() || result.y()!=scene.y() || result.z()!=scene.z()
                || !parts.equals(result.instances()) || !tables.equals(result.tables()))
            result = new RtxScene.Snapshot(scene.x(),scene.y(),scene.z(),List.copyOf(parts),List.copyOf(tables),words,List.of());
        return result;
    }

    boolean partial() { return queued != 0 || trimmed != 0; }
    int queued() { return queued; }
    int trimmed() { return trimmed; }
    String stats() {
        return " terrainBuilds=" + fresh + " pendingBlas=" + queued + " trimmed=" + trimmed
                + " lodSections=" + simplified + " terrainEstimateBytes=" + estimate;
    }
}
