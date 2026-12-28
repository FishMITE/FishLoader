package net.minecraft.world.level.lighting;

import java.util.*;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Recompute light from actual sources. A level-15 source cannot reach across a full neighboring chunk. */
public final class LevelLightEngine {
    private final HeightRange heights;
    private final int stride;
    private final byte[] opacity, sky, block;
    private final int[][] neighbors;
    private final ArrayDeque<Integer> queue = new ArrayDeque<>();

    public LevelLightEngine(HeightRange heights, int[][] neighbors) {
        this.heights = heights;
        this.neighbors = neighbors;
        stride = heights.height()*256;
        opacity = new byte[stride*neighbors.length];
        sky = new byte[opacity.length];
        block = new byte[opacity.length];
    }

    public int getMinLightSection() { return heights.getMinSectionY()-1; }
    public int getMaxLightSection() { return heights.getMaxSectionY()+2; }
    public int index(int chunk,int x,int y,int z) {
        return chunk*stride+(y-heights.minY())*256+z*16+x;
    }
    public void set(int index,int absorption,int emission,int sunlight) {
        opacity[index] = (byte)Math.clamp(absorption,1,15);
        sky[index] = (byte)sunlight;
        block[index] = (byte)emission;
    }
    public int brightness(int index,boolean skylight) { return (skylight ? sky : block)[index]; }

    private void spread(byte[] light,int to,int value) {
        if (to<0) return;
        int next = value-opacity[to];
        if (next>light[to]) {
            light[to] = (byte)next;
            if (next>1) queue.addLast(to);
        }
    }

    private int across(int chunk,int face,int pos) {
        int adjacent = neighbors[chunk][face];
        return adjacent<0 ? -1 : adjacent*stride+pos;
    }

    public void propagate(boolean skylight) {
        byte[] light = skylight ? sky : block;
        for (int i=0;i<light.length;i++) if (light[i]>1) queue.addLast(i);
        while (!queue.isEmpty()) {
            int i = queue.removeFirst(), c = i/stride, local = i%stride, value = light[i];
            if (local>=256) spread(light,i-256,value);
            if (local<stride-256) spread(light,i+256,value);
            spread(light,(local&15)==0 ? across(c,0,local+15) : i-1,value);
            spread(light,(local&15)==15 ? across(c,1,local-15) : i+1,value);
            spread(light,(local&240)==0 ? across(c,2,local+240) : i-16,value);
            spread(light,(local&240)==240 ? across(c,3,local-240) : i+16,value);
        }
    }
}
