package net.minecraft.core.particles;

public final class SimpleParticleType extends ParticleType<SimpleParticleType> implements ParticleOptions {
    @Override public com.mojang.serialization.MapCodec<SimpleParticleType> codec() {
        return com.mojang.serialization.MapCodec.unit(this);
    }
    public SimpleParticleType getType() { return this; }
    public void write(java.io.DataOutput out, SimpleParticleType options) {}
    public SimpleParticleType read(java.io.DataInput in) { return this; }
}
