package net.minecraft.client.particle;

import net.minecraft.EntityFX;
import net.minecraft.World;
import net.minecraft.util.RandomSource;
import net.minecraft.core.particles.ParticleOptions;

public interface ParticleProvider<T extends ParticleOptions> {
    EntityFX createParticle(T options, World level, double x, double y, double z, double xAux, double yAux, double zAux, RandomSource random);
}
