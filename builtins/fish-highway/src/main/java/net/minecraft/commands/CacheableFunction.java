package net.minecraft.commands;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;

public class CacheableFunction {
    private final Identifier id;
    public CacheableFunction(Identifier id) { this.id = java.util.Objects.requireNonNull(id); }
    public Identifier getId() { return id; }
    @Override public boolean equals(Object other) { return other instanceof CacheableFunction f && id.equals(f.id); }
    @Override public int hashCode() { return id.hashCode(); }
    public static final Codec<CacheableFunction> CODEC = Identifier.CODEC.xmap(CacheableFunction::new, CacheableFunction::getId);
}
