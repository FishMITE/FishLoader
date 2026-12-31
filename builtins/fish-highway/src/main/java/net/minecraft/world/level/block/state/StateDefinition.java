package net.minecraft.world.level.block.state;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Supplier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.block.state.properties.Property;

/** Finite, deterministic property combinations with a legacy prefix and an extended suffix. */
public final class StateDefinition<O, S> {
    private static final Map<Object, StateDefinition<?, ?>> DEFINITIONS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private final O owner;
    private final List<Property<?>> properties;
    private final List<List<?>> domains = new ArrayList<>();
    private final int[] strides;
    private final int count;
    private final int extensions;
    private final int legacySize;
    private ImmutableList<S> possibleStates;
    private final MapCodec<BlockState> propertiesCodec;

    public boolean isSingletonState() {
        return properties.isEmpty();
    }

    public MapCodec<BlockState> propertiesCodec() {
        return propertiesCodec;
    }

    private static <T extends Comparable<T>> MapCodec<BlockState> appendPropertyCodec(
            MapCodec<BlockState> codec, Supplier<BlockState> defaults, Property<T> property) {
        return Codec.mapPair(codec, property.valueCodec().fieldOf(property.getName())
                        .orElseGet(error -> {}, () -> property.value(defaults.get())))
                .xmap(pair -> pair.getFirst().setValue(property, pair.getSecond().value()),
                        state -> Pair.of(state, property.value(state)));
    }

    private StateDefinition(O owner, List<Property<?>> properties, int legacySize) {
        this.owner = owner;
        this.properties = List.copyOf(properties);
        this.legacySize = legacySize;
        strides = new int[properties.size()];
        for (var property : properties) domains.add(domain(property));
        long product = 1;
        for (int i = strides.length - 1; i >= 0; i--) {
            strides[i] = (int) product;
            product *= domains.get(i).size();
            if (product > Integer.MAX_VALUE) throw new IllegalArgumentException("Too many states at " + properties.get(i).getName());
        }
        extensions = legacySize == 0 ? (int) product : strides[legacySize - 1];
        count = (int) product;
        if (count / extensions > 16) throw new IllegalArgumentException("Use extendedStateProperties beyond 16 metadata values");
        Supplier<BlockState> defaults = () -> ((BlockStateAccess) owner).defaultBlockState();
        MapCodec<BlockState> codec = MapCodec.unit(defaults);
        for (var property : properties.stream().sorted(java.util.Comparator.comparing(Property::getName)).toList()) {
            codec = appendPropertyCodec(codec, defaults, property);
        }
        propertiesCodec = codec;
        if (owner instanceof net.minecraft.Block) {
            if (net.minecraft.core.registries.BuiltInRegistries.isFrozen())
                throw new IllegalStateException("Block states already frozen");
            if (DEFINITIONS.putIfAbsent(owner, this) != null) throw new IllegalStateException("Duplicate state definition");
        }
    }

    private static <T extends Comparable<T>> List<T> domain(Property<T> property) {
        var values = property.getPossibleValues();
        if (values.isEmpty()) throw new IllegalArgumentException("Empty property " + property.getName());
        if (property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty) return (List<T>) values;
        var names = new java.util.HashSet<String>();
        for (T value : values) {
            if (!names.add(Objects.requireNonNull(property.getName(value))))
                throw new IllegalArgumentException("Duplicate value name for " + property.getName());
        }
        return List.copyOf(values);
    }

    public O getOwner() { return owner; }
    public List<Property<?>> getProperties() { return properties; }
    public Property<?> getProperty(String name) {
        for (var property : properties) if (property.getName().equals(name)) return property;
        return null;
    }

    // Variant and multipart dispatch use identity maps. Only materialize domains requested by a caller.
    @SuppressWarnings("unchecked")
    public synchronized ImmutableList<S> getPossibleStates() {
        if (possibleStates == null) {
            var states = ImmutableList.<S>builder();
            for (int i = 0; i < count; i++) states.add((S) state(i));
            possibleStates = states.build();
        }
        return possibleStates;
    }

    public int getLegacyPropertyCount() { return legacySize; }
    public int getExtensionCount() { return extensions; }
    public int getStateCount() { return count; }

    private int position(Property<?> property) {
        int i = properties.indexOf(property);
        if (i < 0) throw new IllegalArgumentException("Unknown property " + property.getName());
        return i;
    }

    private int digit(int index, int i) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("Invalid state index " + index);
        return index / strides[i] % domains.get(i).size();
    }

    public int getStateIndex(Map<Property<?>, ? extends Comparable<?>> values) {
        if (values.size() != properties.size()) throw new IllegalArgumentException("Incomplete state");
        int index = 0;
        for (var entry : values.entrySet()) index = withValue(entry.getKey(), entry.getValue(), index);
        return index;
    }

    public int getMetadata(Map<Property<?>, ? extends Comparable<?>> values) {
        return getStateIndex(values) / extensions;
    }

    public int withValue(Property<?> property, Comparable<?> value, int current) {
        int i = position(property);
        int next = domains.get(i).indexOf(Objects.requireNonNull(value));
        if (next < 0) throw new IllegalArgumentException("Invalid " + property.getName() + " value: " + value);
        return current + (next - digit(current, i)) * strides[i];
    }

    public int cycle(Property<?> property, int current) {
        int i = position(property);
        int next = (digit(current, i) + 1) % domains.get(i).size();
        return withValue(property, (Comparable<?>) domains.get(i).get(next), current);
    }

    public <T extends Comparable<T>> T getValue(int index, Property<T> property) {
        int i = position(property);
        return property.getValueClass().cast(domains.get(i).get(digit(index, i)));
    }

    public Map<Property<?>, Comparable<?>> getValues(int index) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("Invalid state index " + index);
        Map<Property<?>, Comparable<?>> result = new LinkedHashMap<>();
        for (var property : properties) result.put(property, getValue(index, property));
        return Map.copyOf(result);
    }
    @SuppressWarnings("unchecked")
    public static StateDefinition<net.minecraft.Block, BlockState> forBlock(net.minecraft.Block block) {
        return (StateDefinition<net.minecraft.Block, BlockState>) DEFINITIONS.get(block);
    }
    public BlockState state(int index) {
        if (!(owner instanceof net.minecraft.Block block)) throw new IllegalStateException("State owner is not a block");
        return BlockState.fromIndex(block, index);
    }

    public static <O, S> Builder<O, S> builder(O owner) { return new Builder<>(owner); }
    public static final class Builder<O, S> {
        private final O owner;
        private final List<Property<?>> properties = new ArrayList<>();
        private int boundary = -1;
        public Builder<O, S> addExtended(Property<?>... additions) {
            if (boundary < 0) boundary = properties.size();
            return append(additions);
        }
        private Builder(O owner) { this.owner = Objects.requireNonNull(owner); }
        public Builder<O, S> add(Property<?>... additions) {
            if (boundary >= 0) throw new IllegalStateException("Legacy properties must precede extensions");
            return append(additions);
        }
        private Builder<O, S> append(Property<?>[] additions) {
            for (Property<?> property : additions) {
                Objects.requireNonNull(property);
                if (properties.stream().anyMatch(existing -> existing == property || existing.getName().equals(property.getName())))
                    throw new IllegalArgumentException("Duplicate block property " + property.getName());
                properties.add(property);
            }
            return this;
        }
        public StateDefinition<O, S> create() { return new StateDefinition<>(owner, properties, boundary < 0 ? properties.size() : boundary); }
    }
}
