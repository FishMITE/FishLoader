package net.minecraft.world.level.levelgen.carver;

import java.util.BitSet;
import java.util.List;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

@FunctionalInterface
public interface WorldCarver {
    void carve(RandomSource random, int sourceX, int sourceZ, Mask output);

    interface Sources { List<WorldCarver> at(int chunkX, int chunkZ); }

    static Mask mask(long seed, int cx, int cz, HeightRange range, Sources sources) {
        var mask = new Mask(cx*16,cz*16,range);
        for (int x = cx-8; x <= cx+8; x++) for (int z = cz-8; z <= cz+8; z++) {
            int index = 0;
            for (var carver : sources.at(x,z))
                carver.carve(WorldgenRandom.forCarver(seed,index++,x,z),x,z,mask);
        }
        return mask;
    }

    final class Mask {
        private final int x0, z0;
        private final HeightRange range;
        private final BitSet bits = new BitSet();

        private Mask(int x, int z, HeightRange range) {
            x0 = x;
            z0 = z;
            this.range = range;
        }

        public HeightRange heights() { return range; }
        public boolean get(int x, int y, int z) {
            return x >= x0 && x < x0+16 && z >= z0 && z < z0+16 && range.contains(y)
                    && bits.get((y-range.minY())*256 + (z-z0)*16 + x-x0);
        }

        public void ellipsoid(double x, double y, double z, double radius, double vertical,
                              double floor, float[] widths) {
            if (radius <= 0 || vertical <= 0 || Math.abs(x-x0-8) > radius+8 || Math.abs(z-z0-8) > radius+8) return;
            int bottom = Math.max(range.minY(), (int)Math.floor(y-vertical));
            int top = Math.min(range.endY()-1, (int)Math.ceil(y+vertical));
            for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
                double dx = (x0+i+0.5-x)/radius, dz = (z0+j+0.5-z)/radius;
                double horizontal = dx*dx + dz*dz;
                if (horizontal >= 1) continue;
                for (int k = bottom; k <= top; k++) {
                    double dy = (k+0.5-y)/vertical;
                    int index = k-range.minY();
                    if (widths == null ? dy > floor && horizontal + dy*dy < 1
                            : horizontal*widths[index] + dy*dy/6 < 1)
                        bits.set(index*256 + j*16 + i);
                }
            }
        }
    }

    static void tunnel(Mask mask, long seed, double x, double y, double z, double yaw, double pitch,
                       double width, double scale, double floor, int start, int length, int smoothness) {
        RandomSource r = RandomSource.create(seed);
        boolean canyon = smoothness > 0;
        float[] widths = null;
        if (canyon) {
            widths = new float[mask.range.height()];
            float factor = 1;
            for (int i = 0; i < widths.length; i++) {
                if (i == 0 || r.nextInt(smoothness) == 0) factor = 1 + r.nextFloat()*r.nextFloat();
                widths[i] = factor*factor;
            }
        }
        int split = canyon ? -1 : r.nextInt(length/2) + length/4;
        boolean steep = !canyon && r.nextInt(6) == 0;
        double turn = 0, rise = 0;
        for (int step = start; step < length; step++) {
            double radius = 1.5 + Math.sin(step*Math.PI/length)*width;
            double vertical = radius*scale;
            if (canyon) {
                radius *= 0.75 + r.nextFloat()*0.25;
                vertical *= 0.75 + r.nextFloat()*0.25;
            }
            x += Math.cos(yaw)*Math.cos(pitch);
            z += Math.sin(yaw)*Math.cos(pitch);
            y += Math.sin(pitch);
            pitch = pitch*(canyon ? 0.7 : steep ? 0.92 : 0.7) + rise*(canyon ? 0.05 : 0.1);
            yaw += turn*(canyon ? 0.05 : 0.1);
            rise = rise*(canyon ? 0.8 : 0.9) + (r.nextFloat()-r.nextFloat())*r.nextFloat()*2;
            turn = turn*(canyon ? 0.5 : 0.75) + (r.nextFloat()-r.nextFloat())*r.nextFloat()*4;
            if (step == split && width > 1) {
                for (int side : new int[]{-1,1})
                    tunnel(mask,r.nextLong(),x,y,z,yaw+side*Math.PI/2,pitch/3,
                            r.nextFloat()*0.5+0.5,1,floor,step,length,0);
                return;
            }
            if (r.nextInt(4) != 0) mask.ellipsoid(x,y,z,radius,vertical,floor,widths);
        }
    }
}
