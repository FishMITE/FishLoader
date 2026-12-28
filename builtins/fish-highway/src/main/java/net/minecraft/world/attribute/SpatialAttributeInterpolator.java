package net.minecraft.world.attribute;

import net.minecraft.Vec3;

/** Optional host sampler passed through to position-dependent layers. */
@FunctionalInterface
public interface SpatialAttributeInterpolator {
    double weight(Vec3 position);
}
