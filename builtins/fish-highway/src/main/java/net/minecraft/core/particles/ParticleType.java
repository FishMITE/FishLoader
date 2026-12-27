package net.minecraft.core.particles;

import java.io.*;

public abstract class ParticleType<T extends ParticleOptions> {
    public abstract void write(DataOutput out, T options) throws IOException;
    public abstract T read(DataInput in) throws IOException;
}
