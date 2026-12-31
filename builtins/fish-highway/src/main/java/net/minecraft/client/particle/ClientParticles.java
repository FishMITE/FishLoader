package net.minecraft.client.particle;

import net.minecraft.*;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;

public final class ClientParticles {
    private static final RandomSource RANDOM = RandomSource.create();
    public static final ParticleResources RESOURCES = new ParticleResources();

    public static <T extends ParticleOptions> boolean addParticle(T value, double x, double y, double z,
            double vx, double vy, double vz) {
        var mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.effectRenderer == null || mc.renderViewEntity == null
                || !Double.isFinite(x+y+z+vx+vy+vz) || mc.renderViewEntity.getDistanceSq(x,y,z) > 1024) return false;
        int setting = mc.gameSettings.particleSetting;
        if (setting >= 2 || setting == 1 && mc.theWorld.rand.nextInt(3) == 0) return false;
        var factory = RESOURCES.getProvider(value);
        if (factory == null) return false;
        var effect = factory.createParticle(value, mc.theWorld, x, y, z, vx, vy, vz, RANDOM);
        if (effect == null || effect.worldObj != mc.theWorld || effect.getFXLayer() < 0 || effect.getFXLayer() > 3) return false;
        mc.effectRenderer.addEffect(effect);
        return true;
    }
}
