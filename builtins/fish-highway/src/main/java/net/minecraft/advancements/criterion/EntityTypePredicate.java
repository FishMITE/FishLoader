package net.minecraft.advancements.criterion;

import com.mojang.serialization.Codec;
import net.minecraft.Entity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

public record EntityTypePredicate(PredicateTargets types) {
    public static final Codec<EntityTypePredicate> CODEC = PredicateTargets.CODEC.xmap(
            EntityTypePredicate::new, EntityTypePredicate::types);

    public static EntityTypePredicate of(Identifier type) { return new EntityTypePredicate(PredicateTargets.ofId(type)); }
    public static EntityTypePredicate of(TagKey<?> tag) { return new EntityTypePredicate(PredicateTargets.ofTag(tag)); }

    public boolean matches(Entity entity) {
        if (entity == null) return false;
        return Runtime.matches(this, entity);
    }

    private static final class Runtime {
        static boolean matches(EntityTypePredicate pred, Entity entity) {
            var type = Highway.getEntityType(entity.getClass());
            if (type.isEmpty()) return false;
            var key = BuiltInRegistries.ENTITY_TYPE.getKey(type.get());
            return pred.types.matches(BuiltInRegistries.ENTITY_TYPE, key);
        }
    }
}
