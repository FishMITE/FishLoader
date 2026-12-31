package net.minecraft.advancements.predicates;

import net.minecraft.advancements.predicates.entity.*;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.DamageSource;
import net.minecraft.Vec3;
import net.minecraft.advancements.predicates.TagPredicate;
import net.minecraft.World;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.extensions.IDamageSourceExtension;

/** Full 26.4 DamageSourcePredicate. */
public record DamageSourcePredicate(
        List<TagPredicate<DamageType>> tags,
        Optional<EntityPredicate> directEntity,
        Optional<EntityPredicate> sourceEntity,
        Optional<Boolean> isDirect
) {
    public static final Codec<DamageSourcePredicate> CODEC = PredicateCodecs.record(i -> i.group(
            TagPredicate.codec(Registries.DAMAGE_TYPE).listOf().optionalFieldOf("tags", List.of()).forGetter(DamageSourcePredicate::tags),
            EntityPredicate.CODEC.optionalFieldOf("direct_entity").forGetter(DamageSourcePredicate::directEntity),
            EntityPredicate.CODEC.optionalFieldOf("source_entity").forGetter(DamageSourcePredicate::sourceEntity),
            Codec.BOOL.optionalFieldOf("is_direct").forGetter(DamageSourcePredicate::isDirect)
    ).apply(i, DamageSourcePredicate::new));

    public DamageSourcePredicate { tags = List.copyOf(tags); }

    public boolean matches(World world, Vec3 origin, DamageSource source, HolderLookup.Provider registries) {
        return source != null && Runtime.matches(this, world, origin, source, registries);
    }

    private static final class Runtime {
        static boolean matches(DamageSourcePredicate p, World world, Vec3 origin, DamageSource source, HolderLookup.Provider registries) {
            var ext = (IDamageSourceExtension) source;
            for (var tagPred : p.tags) {
                if (!ext.typeHolder(world).map(tagPred::matches).orElse(false)) return false;
            }
            var direct = source.getImmediateEntity();
            var responsible = source.getResponsibleEntity();
            if (p.directEntity.isPresent() && !p.directEntity.get().matches(world, origin, direct, registries)) return false;
            if (p.sourceEntity.isPresent() && !p.sourceEntity.get().matches(world, origin, responsible, registries)) return false;
            if (p.isDirect.isPresent() && (direct == responsible) != p.isDirect.get()) return false;
            return true;
        }
    }

    public static Builder damageType() { return new Builder(); }
    public static final class Builder {
        public static Builder damageType() { return new Builder(); }
        private final List<TagPredicate<DamageType>> tags = new ArrayList<>();
        private Optional<EntityPredicate> directEntity = Optional.empty();
        private Optional<EntityPredicate> sourceEntity = Optional.empty();
        private Optional<Boolean> isDirect = Optional.empty();

        public Builder tag(TagPredicate<DamageType> tag) { tags.add(tag); return this; }
        public Builder direct(EntityPredicate.Builder entity) { directEntity = Optional.of(entity.build()); return this; }
        public Builder source(EntityPredicate.Builder entity) { sourceEntity = Optional.of(entity.build()); return this; }
        public Builder isDirect(boolean value) { isDirect = Optional.of(value); return this; }
        public DamageSourcePredicate build() { return new DamageSourcePredicate(tags, directEntity, sourceEntity, isDirect); }
    }
}
