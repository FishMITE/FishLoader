package org.lwjglx.vulkan;

import java.nio.IntBuffer;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Captures immutable vertex batches on the render thread. Texture data is updated in place. */
public interface DynamicGeometry {
    void scope(long key, int kind, int material);
    boolean capturing();
    boolean shadow(int index);
    boolean depthOnly(int draw);
    boolean skip(int draw);
    void light(TerrainLightingData grid, double x, double y, double z, int kind, float intensity, boolean held);
    void capture(TerrainLightingData grid, int index, int mode, int count, byte[] bytes, Skin skin,
                 Matrix4f model, Matrix4f projection, Matrix4f texture, Vector4f color, float alpha);
    void finish();
    void clear();

    static final class Skin {
        public final int width, height;
        public final int[] pixels;
        private long version;
        public long version() { return version; }
        public Skin(int w, int h) {
            width = w;
            height = h;
            pixels = new int[Math.multiplyExact(w, h)];
        }
        public void upload(int x, int y, int w, int h, IntBuffer source) {
            version++;
            for (int j = 0; j < h; j++)
                source.get(source.position() + j*w, pixels, (y+j)*width+x, w);
        }
    }

}
