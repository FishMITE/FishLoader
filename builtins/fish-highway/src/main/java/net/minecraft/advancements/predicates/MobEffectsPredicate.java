package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.PotionEffect;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public record MobEffectsPredicate(Map<Identifier, MobEffectInstancePredicate> effectMap) {
    public record MobEffectInstancePredicate(MinMaxBounds.Ints amplifier, MinMaxBounds.Ints duration,
                                             Optional<Boolean> ambient, Optional<Boolean> visible) {
        public static final MobEffectInstancePredicate ANY =
                new MobEffectInstancePredicate(MinMaxBounds.Ints.ANY, MinMaxBounds.Ints.ANY, Optional.empty(), Optional.empty());
        public static final Codec<MobEffectInstancePredicate> CODEC = PredicateCodecs.record(i -> i.group(
                MinMaxBounds.Ints.CODEC.optionalFieldOf("amplifier", MinMaxBounds.Ints.ANY).forGetter(MobEffectInstancePredicate::amplifier),
                MinMaxBounds.Ints.CODEC.optionalFieldOf("duration", MinMaxBounds.Ints.ANY).forGetter(MobEffectInstancePredicate::duration),
                Codec.BOOL.optionalFieldOf("ambient").forGetter(MobEffectInstancePredicate::ambient),
                Codec.BOOL.optionalFieldOf("visible").forGetter(MobEffectInstancePredicate::visible)
        ).apply(i, MobEffectInstancePredicate::new));

        public boolean matches(PotionEffect effect) {
            return effect != null && Runtime.matchesEffect(this, effect);
        }
    }

    public static final Codec<MobEffectsPredicate> CODEC = Codec.unboundedMap(Identifier.CODEC, MobEffectInstancePredicate.CODEC)
            .xmap(MobEffectsPredicate::new, MobEffectsPredicate::effectMap);

    public MobEffectsPredicate { effectMap = Map.copyOf(effectMap); }

    public boolean matches(Entity entity) {
        return entity != null && Runtime.matches(this, entity);
    }

    private static final class Runtime {
        static boolean matchesEffect(MobEffectInstancePredicate p, PotionEffect effect) {
            if (!p.amplifier.matches(effect.getAmplifier())) return false;
            if (!p.duration.matches(effect.getDuration())) return false;
            if (p.ambient.isPresent() && p.ambient.get() != effect.getIsAmbient()) return false;
            boolean visible = !(effect instanceof net.minecraft.world.effect.MobEffectInstance instance) || instance.isVisible();
            return p.visible.isEmpty() || p.visible.get() == visible;
        }

        static boolean matches(MobEffectsPredicate p, Entity entity) {
            if (!(entity instanceof EntityLivingBase living)) return false;
            for (var entry : p.effectMap.entrySet()) {
                var potion = BuiltInRegistries.MOB_EFFECT.getValue(entry.getKey());
                if (potion == null) return false;
                var inst = living.getActivePotionEffect(BuiltInRegistries.MOB_EFFECT.getId(potion));
                if (!entry.getValue().matches(inst)) return false;
            }
            return true;
        }
    }

    public static Builder effects() { return new Builder(); }
    public static final class Builder {
        private final Map<Identifier, MobEffectInstancePredicate> map = new LinkedHashMap<>();
        public Builder and(Identifier effect) { map.put(effect, MobEffectInstancePredicate.ANY); return this; }
        public Builder and(Identifier effect, MobEffectInstancePredicate pred) { map.put(effect, pred); return this; }
        public Optional<MobEffectsPredicate> build() { return map.isEmpty() ? Optional.empty() : Optional.of(new MobEffectsPredicate(map)); }
    }
}
