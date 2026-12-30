package net.minecraft.world.level.block.state.properties;

import java.util.List;

public final class EnumProperty<E extends Enum<E> & Comparable<E>> extends Property<E> {
    private final List<E> values;
    private EnumProperty(String name, Class<E> type, List<E> values) {
        super(name, type);
        this.values = List.copyOf(values);
    }

    public static <E extends Enum<E>> EnumProperty<E> create(String name, Class<E> type) {
        return create(name, type, type.getEnumConstants());
    }

    @SafeVarargs
    public static <E extends Enum<E>> EnumProperty<E> create(String name, Class<E> type, E... values) {
        return create(name, type, List.of(values));
    }

    public static <E extends Enum<E>> EnumProperty<E> create(String name, Class<E> type, List<E> values) {
        return new EnumProperty<>(name, type, values);
    }

    @Override public List<E> getPossibleValues() { return values; }
    @Override public String getName(E value) { if (!isValidValue(value)) throw new IllegalArgumentException("Invalid " + getName() + " value: " + value); return Property.name(value); }
}
