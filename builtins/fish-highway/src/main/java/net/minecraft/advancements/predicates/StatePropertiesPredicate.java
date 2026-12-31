package net.minecraft.advancements.predicates;

import net.minecraft.core.component.predicates.PredicateCodecs;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import java.util.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState;

public record StatePropertiesPredicate(List<PropertyMatcher> matchers) {
    public static final StatePropertiesPredicate ANY = new StatePropertiesPredicate(List.of());

    public StatePropertiesPredicate { matchers = List.copyOf(matchers); }

    private static final Codec<Map<String, ValueMatcher>> MAP_CODEC = Codec.unboundedMap(Codec.STRING, ValueMatcher.CODEC);
    public static final Codec<StatePropertiesPredicate> CODEC = MAP_CODEC.xmap(
            map -> new StatePropertiesPredicate(map.entrySet().stream()
                    .map(e -> new PropertyMatcher(e.getKey(), e.getValue())).toList()),
            pred -> {
                var map = new LinkedHashMap<String, ValueMatcher>();
                for (var pm : pred.matchers) map.put(pm.name(), pm.valueMatcher());
                return map;
            }
    );

    public sealed interface ValueMatcher permits ExactMatcher, RangedMatcher {
        Codec<ValueMatcher> CODEC = Codec.either(ExactMatcher.CODEC, RangedMatcher.CODEC).xmap(
                e -> e.map(v -> v, v -> v),
                v -> v instanceof ExactMatcher em ? Either.left(em) : Either.right((RangedMatcher) v)
        );
        boolean matches(String value);
    }

    public record ExactMatcher(String value) implements ValueMatcher {
        public static final Codec<ExactMatcher> CODEC = Codec.STRING.xmap(ExactMatcher::new, ExactMatcher::value);
        @Override public boolean matches(String actual) { return value.equals(actual); }
    }

    public record RangedMatcher(Optional<String> min, Optional<String> max) implements ValueMatcher {
        public static final Codec<RangedMatcher> CODEC = PredicateCodecs.record(i -> i.group(
                Codec.STRING.optionalFieldOf("min").forGetter(RangedMatcher::min),
                Codec.STRING.optionalFieldOf("max").forGetter(RangedMatcher::max)
        ).apply(i, RangedMatcher::new));
        @Override public boolean matches(String actual) {
            if (actual == null) return false;
            return (min.isEmpty() || compareValues(actual, min.get()) >= 0)
                    && (max.isEmpty() || compareValues(actual, max.get()) <= 0);
        }
        private static int compareValues(String a, String b) {
            try { return Integer.compare(Integer.parseInt(a), Integer.parseInt(b)); }
            catch (NumberFormatException ignored) { return a.compareTo(b); }
        }
    }

    public record PropertyMatcher(String name, ValueMatcher valueMatcher) {
        public boolean matches(Map<String, String> values) {
            var v = values.get(name);
            return v != null && valueMatcher.matches(v);
        }
    }

    public boolean matches(BlockState state) {
        if (matchers.isEmpty()) return true;
        if (state == null || state.isAir()) return false;
        var def = StateDefinition.forBlock(state.getBlock());
        if (def == null) return false;
        var values = new HashMap<String, String>();
        for (Property<?> prop : def.getProperties()) values.put(prop.getName(), BlockItemState.name(state, prop));
        return matches(values);
    }

    public boolean matches(Map<String, String> values) {
        for (var pm : matchers) if (!pm.matches(values)) return false;
        return true;
    }

    public static Builder properties() { return new Builder(); }

    public static final class Builder {
        private final List<PropertyMatcher> matchers = new ArrayList<>();

        public Builder hasProperty(String name, String value) {
            matchers.add(new PropertyMatcher(name, new ExactMatcher(value)));
            return this;
        }
        public Builder hasProperty(String name, int value) { return hasProperty(name, Integer.toString(value)); }
        public Builder hasProperty(String name, boolean value) { return hasProperty(name, Boolean.toString(value)); }
        public Builder hasProperty(Property<?> prop, Comparable<?> value) {
            matchers.add(new PropertyMatcher(prop.getName(), new ExactMatcher(nameOf(prop, value))));
            return this;
        }
        public Builder hasPropertyRange(String name, Optional<String> min, Optional<String> max) {
            matchers.add(new PropertyMatcher(name, new RangedMatcher(min, max)));
            return this;
        }
        @SuppressWarnings("unchecked")
        private static <T extends Comparable<T>> String nameOf(Property<T> prop, Comparable<?> value) {
            return prop.getName((T) value);
        }
        public Optional<StatePropertiesPredicate> build() {
            return matchers.isEmpty() ? Optional.empty() : Optional.of(new StatePropertiesPredicate(matchers));
        }
    }
}
