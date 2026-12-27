package net.neoforged.neoforge.common.extensions;

import java.util.Optional;
import net.minecraft.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;

public interface IDamageSourceExtension {
    default Optional<ResourceKey<DamageType>> typeKey() { return DamageSources.identify((DamageSource)this); }
    default boolean is(ResourceKey<DamageType> key) { return typeKey().filter(key::equals).isPresent(); }
    default Optional<Holder.Reference<DamageType>> typeHolder(World world) {
        return typeKey().flatMap(k -> DamageSources.forWorld(world).registry().getHolder(k));
    }
    default boolean is(World world, TagKey<DamageType> tag) {
        return typeHolder(world).filter(h -> h.is(tag)).isPresent();
    }
}
