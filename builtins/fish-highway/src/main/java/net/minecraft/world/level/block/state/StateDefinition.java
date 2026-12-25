package net.minecraft.world.level.block.state;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.block.state.properties.Property;

/** Finite, deterministic property combinations backed by R196 metadata values. */
public final class StateDefinition<O, S> {
    private static final Map<Object, StateDefinition<?, ?>> DEFINITIONS = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());
    private final O owner;
    private final List<Property<?>> properties;
    private final List<Map<Property<?>, Comparable<?>>> valuesByMetadata;
    private final Map<Map<Property<?>, Comparable<?>>, Integer> metadataByValues;

    private StateDefinition(O owner, List<Property<?>> properties) {
        this.owner = owner;
        this.properties = List.copyOf(properties);
        List<Map<Property<?>, Comparable<?>>> combinations = new ArrayList<>();
        combinations.add(Map.of());
        for (Property<?> property : properties) {
            List<Map<Property<?>, Comparable<?>>> next = new ArrayList<>();
            for (Map<Property<?>, Comparable<?>> prior : combinations) {
                for (Object value : property.getPossibleValues()) {
                    Map<Property<?>, Comparable<?>> map = new LinkedHashMap<>(prior);
                    map.put(property, (Comparable<?>) value);
                    next.add(Map.copyOf(map));
                }
            }
            combinations = next;
        }
        if (combinations.size() > 16) throw new IllegalArgumentException("R196 block state has " + combinations.size() + " combinations, maximum is 16");
        valuesByMetadata = List.copyOf(combinations);
        Map<Map<Property<?>, Comparable<?>>, Integer> reverse = new LinkedHashMap<>();
        for (int i = 0; i < combinations.size(); i++) reverse.put(combinations.get(i), i);
        metadataByValues = Map.copyOf(reverse);
        if (owner instanceof net.minecraft.Block) DEFINITIONS.put(owner, this);
    }

    public O getOwner() { return owner; }
    public List<Property<?>> getProperties() { return properties; }
    public int getStateCount() { return valuesByMetadata.size(); }
    public int getMetadata(Map<Property<?>, ? extends Comparable<?>> values) {
        Integer metadata = metadataByValues.get(Map.copyOf(values));
        if (metadata == null) throw new IllegalArgumentException("Invalid state values " + values);
        return metadata;
    }
    public int getMetadataFor(Property<?> property, Comparable<?> value, int current) {
        Map<Property<?>, Comparable<?>> values = new LinkedHashMap<>(getValues(current));
        if (!properties.contains(property) || !property.isValidValue(value)) throw new IllegalArgumentException("Invalid value for property " + property.getName() + ": " + value);
        values.put(property, value);
        return getMetadata(values);
    }
    public int cycle(Property<?> property, int current) {
        if (!properties.contains(property)) throw new IllegalArgumentException("Property " + property.getName() + " is not defined by this state");
        List<?> possible = List.copyOf(property.getPossibleValues());
        Object present = getValues(current).get(property);
        int next = (possible.indexOf(present) + 1) % possible.size();
        return getMetadataFor(property, (Comparable<?>) possible.get(next), current);
    }
    @SuppressWarnings("unchecked") public <T extends Comparable<T>> T getValue(int metadata, Property<T> property) {
        if (!properties.contains(property)) throw new IllegalArgumentException("Property " + property.getName() + " is not defined by this state");
        if (metadata < 0 || metadata >= valuesByMetadata.size()) throw new IllegalArgumentException("Invalid metadata " + metadata);
        return (T) valuesByMetadata.get(metadata).get(property);
    }
    public Map<Property<?>, Comparable<?>> getValues(int metadata) {
        if (metadata < 0 || metadata >= valuesByMetadata.size()) throw new IllegalArgumentException("Invalid metadata " + metadata);
        return valuesByMetadata.get(metadata);
    }
    public static StateDefinition<?, ?> forBlock(net.minecraft.Block block) { return DEFINITIONS.get(block); }
    public BlockState state(int metadata) {
        if (!(owner instanceof net.minecraft.Block block)) throw new IllegalStateException("State owner is not a block");
        return BlockState.of(block, metadata);
    }

    public static <O, S> Builder<O, S> builder(O owner) { return new Builder<>(owner); }
    public static final class Builder<O, S> {
        private final O owner;
        private final List<Property<?>> properties = new ArrayList<>();
        private Builder(O owner) { this.owner = Objects.requireNonNull(owner); }
        public Builder<O, S> add(Property<?>... additions) {
            for (Property<?> property : additions) {
                Objects.requireNonNull(property);
                if (properties.stream().anyMatch(existing -> existing == property || existing.getName().equals(property.getName())))
                    throw new IllegalArgumentException("Duplicate block property " + property.getName());
                properties.add(property);
            }
            return this;
        }
        public StateDefinition<O, S> create() { return new StateDefinition<>(owner, properties); }
    }
}
