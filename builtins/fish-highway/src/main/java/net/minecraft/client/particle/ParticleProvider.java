package net.minecraft.client.particle;

import net.minecraft.*;
import net.minecraft.core.particles.ParticleOptions;

public interface ParticleProvider<T extends ParticleOptions> {
    EntityFX createParticle(T options, World level, double x, double y, double z, double vx, double vy, double vz);
}
