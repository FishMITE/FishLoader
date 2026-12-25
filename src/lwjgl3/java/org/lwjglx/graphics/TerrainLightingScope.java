package org.lwjglx.graphics;

/** Marks a terrain replay on the render thread. Closing never alters draws already recorded. */
public interface TerrainLightingScope extends AutoCloseable {
    /** Only the first view may edit this frame's grid. Null means draw normally. */
    default Voxels voxels(double x, double y, double z) { return voxels(x, y, z, false); }

    Voxels voxels(double x, double y, double z, boolean detailed);

    /** Reuse the opaque view's frozen grid for a translucent replay in this frame. */
    void water();

    /** Published local-space triangles remain immutable until all frame slots retire them. */
    record Instance(float[] xyz, int x, int y, int z, int mask) {
        public Instance(float[] xyz, int x, int y, int z) { this(xyz, x, y, z, 255); }
    }

    interface Voxels {
        boolean wantsGeometry();
        /** Pass only primitive arrays across the game/renderer class loader boundary. Never mutate after publishing. */
        void geometry(float[][] positions, int[] translations, int solidInstances);

        /** Changes on renderer replacement or chunk resource reload. Only retain this ID. */
        long sessionId();

        /** Enable directional shadows for this view. Without a sun, show the occupancy grid. */
        void sun(float x, float y, float z, float strength);

        /** Request the half-resolution path for this view. Invalidate history on world replacement. */
        void compute(boolean reset);

        /** Time of day in radians, rain opacity, lunar brightness and cloud preference. */
        void atmosphere(float angle, float rain, float moon, boolean clouds);

        /** Four atlas rectangles and four section-relative flame positions with light levels. */
        void details(float[] leafUV, float[] lights);

        /** Immutable 16³ ring of eight-block light cells, twelve packed candidates per cell. */
        void emitters(int[] cells);

        /** Still-water UV, fourteen cube UVs, then sky RGB and wave phase. Cinematic may append 16 material and 4 vegetation vec4s. */
        default void reflections(float[] palette) { reflections(palette, null); }

        /** Immutable 32 x 32 x 32 material planes, flags in slot zero. RTX may append two PBR planes and three 64² or 128² detail planes. */
        void reflections(float[] palette, int[] maps);

        /** 128 occupancy words in x,z,y order, plus 1024 packed shape words in detailed mode. Null invalidates. */
        void put(int sx, int sy, int sz, int[] words);
    }

    @Override void close();
}
