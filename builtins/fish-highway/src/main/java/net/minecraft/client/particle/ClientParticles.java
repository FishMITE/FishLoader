package net.minecraft.client.particle;

import net.minecraft.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.core.registries.BuiltInClientRegistries;

public final class ClientParticles {
    @SuppressWarnings("unchecked")
    public static <T extends ParticleOptions> boolean addParticle(T value, double x, double y, double z,
            double vx, double vy, double vz) {
        var mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.effectRenderer == null || mc.renderViewEntity == null
                || !Double.isFinite(x+y+z+vx+vy+vz) || mc.renderViewEntity.getDistanceSq(x,y,z) > 1024) return false;
        int setting = mc.gameSettings.particleSetting;
        if (setting >= 2 || setting == 1 && mc.theWorld.rand.nextInt(3) == 0) return false;
        var id = BuiltInRegistries.PARTICLE_TYPE.getKey(value.getType());
        if (id == null) return false;
        var factory = (ParticleProvider<T>)BuiltInClientRegistries.PARTICLE_PROVIDER.getValue(id);
        if (factory == null) return false;
        var effect = factory.createParticle(value, mc.theWorld, x,y,z,vx,vy,vz);
        if (effect == null || effect.worldObj != mc.theWorld || effect.getFXLayer() < 0 || effect.getFXLayer() > 3) return false;
        mc.effectRenderer.addEffect(effect);
        return true;
    }
}
