package net.minecraft.world.level.levelgen.carver;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;

public record CaveWorldCarver(float probability, HeightProvider height, int systems,
                              double verticalScale, double floor) implements WorldCarver {
    public CaveWorldCarver {
        if (!(probability >= 0 && probability <= 1 && systems >= 0 && verticalScale > 0 && floor >= -1 && floor < 1))
            throw new IllegalArgumentException("Invalid cave settings");
    }

    @Override public void carve(RandomSource r, int cx, int cz, Mask mask) {
        if (r.nextFloat() >= probability) return;
        for (int i = 0; i < systems; i++) {
            int x = cx*16+r.nextInt(16), y = height.sample(r,mask.heights()), z = cz*16+r.nextInt(16);
            int count = 1;
            if (r.nextInt(4) == 0) {
                double radius = 2.5 + r.nextFloat()*6;
                mask.ellipsoid(x+1,y,z,radius,radius*verticalScale,floor,null);
                count += r.nextInt(4);
            }
            for (int j = 0; j < count; j++) {
                double yaw = r.nextFloat()*Math.PI*2, pitch = (r.nextFloat()-0.5)/4;
                double width = r.nextFloat()*2+r.nextFloat();
                int length = 112-r.nextInt(28);
                WorldCarver.tunnel(mask,r.nextLong(),x,y,z,yaw,pitch,width,verticalScale,floor,0,length,0);
            }
        }
    }
}
