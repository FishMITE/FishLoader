package net.minecraft.world.level.block.state.properties;

import java.util.List;

public final class EnumProperty<E extends Enum<E> & Comparable<E>> extends Property<E> {
    private final List<E> values;
    private EnumProperty(String name, Class<E> type) { super(name, type); values = List.of(type.getEnumConstants()); }
    public static <E extends Enum<E> & Comparable<E>> EnumProperty<E> create(String name, Class<E> type) { return new EnumProperty<>(name, type); }
    @Override public List<E> getPossibleValues() { return values; }
    @Override public String getName(E value) { if (!isValidValue(value)) throw new IllegalArgumentException("Invalid " + getName() + " value: " + value); return Property.name(value); }
}
