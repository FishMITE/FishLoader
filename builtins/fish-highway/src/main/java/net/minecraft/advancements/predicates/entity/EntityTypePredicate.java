package net.minecraft.advancements.predicates.entity;

import net.minecraft.advancements.predicates.*;

import com.mojang.serialization.Codec;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.Entity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public record EntityTypePredicate(HolderSet<net.minecraft.world.entity.EntityType<?>> types) {
    public static final Codec<EntityTypePredicate> CODEC = RegistryCodecs.holderSet(Registries.ENTITY_TYPE).xmap(
            EntityTypePredicate::new, EntityTypePredicate::types);

    public static EntityTypePredicate of(HolderSet<net.minecraft.world.entity.EntityType<?>> types) {
        return new EntityTypePredicate(types);
    }

    public static EntityTypePredicate of(net.minecraft.core.HolderGetter<net.minecraft.world.entity.EntityType<?>> lookup,
                                         TagKey<net.minecraft.world.entity.EntityType<?>> tag) {
        return of(lookup.getOrThrow(tag));
    }

    public boolean matches(Entity entity) {
        if (entity == null) return false;
        return Runtime.matches(this, entity);
    }

    private static final class Runtime {
        static boolean matches(EntityTypePredicate pred, Entity entity) {
            var type = Highway.getEntityType(entity.getClass());
            if (type.isEmpty()) return false;
            return pred.types.contains(BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type.get()));
        }
    }
}
