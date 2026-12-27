package net.minecraft.core.particles;

public final class SimpleParticleType extends ParticleType<SimpleParticleType> implements ParticleOptions {
    public SimpleParticleType getType() { return this; }
    public void write(java.io.DataOutput out, SimpleParticleType options) {}
    public SimpleParticleType read(java.io.DataInput in) { return this; }
}
