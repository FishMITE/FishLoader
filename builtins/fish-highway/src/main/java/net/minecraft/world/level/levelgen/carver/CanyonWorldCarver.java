package net.minecraft.world.level.levelgen.carver;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;

public record CanyonWorldCarver(float probability, HeightProvider height, double width,
                                double verticalScale, int length, int smoothness) implements WorldCarver {
    public CanyonWorldCarver {
        if (!(probability >= 0 && probability <= 1 && width > 0 && verticalScale > 0
                && length > 0 && smoothness > 0)) throw new IllegalArgumentException("Invalid canyon settings");
    }

    @Override public void carve(RandomSource r, int cx, int cz, Mask mask) {
        if (r.nextFloat() >= probability) return;
        int x = cx*16+r.nextInt(16), y = height.sample(r,mask.heights()), z = cz*16+r.nextInt(16);
        double yaw = r.nextFloat()*Math.PI*2, pitch = (r.nextFloat()-0.5)/4;
        WorldCarver.tunnel(mask,r.nextLong(),x,y,z,yaw,pitch,width,verticalScale,-1,0,length,smoothness);
    }
}
