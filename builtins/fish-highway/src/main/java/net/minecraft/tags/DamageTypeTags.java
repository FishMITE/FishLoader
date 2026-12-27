package net.minecraft.tags;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.damagesource.DamageType;

public final class DamageTypeTags {
    private DamageTypeTags() {}
    private static TagKey<DamageType> tag(String path) {
        return TagKey.create(Registries.DAMAGE_TYPE, Identifier.withDefaultNamespace(path));
    }
    public static final TagKey<DamageType> IS_FIRE = tag("is_fire");
    public static final TagKey<DamageType> IS_PROJECTILE = tag("is_projectile");
    public static final TagKey<DamageType> IS_EXPLOSION = tag("is_explosion");
    public static final TagKey<DamageType> BYPASSES_ARMOR = tag("bypasses_armor");
}
