package net.minecraft.core.particles;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.BuiltInRegistries;

public final class ParticleTypes {
    private ParticleTypes() {}

    public static final SimpleParticleType DRIPPING_DRIPSTONE_WATER = new SimpleParticleType();
    public static final SimpleParticleType DRIPPING_DRIPSTONE_LAVA = new SimpleParticleType();
    public static final SimpleParticleType FLAME = new SimpleParticleType();
    public static final SimpleParticleType SMOKE = new SimpleParticleType();
    public static final SimpleParticleType CRIT = new SimpleParticleType();
    public static final Codec<ParticleOptions> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.PARTICLE_TYPE.byNameCodec().dispatch(ParticleOptions::getType, ParticleType::codec));
}
