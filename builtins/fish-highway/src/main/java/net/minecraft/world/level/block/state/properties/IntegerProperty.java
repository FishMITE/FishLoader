package net.minecraft.world.level.block.state.properties;

import java.util.AbstractList;
import java.util.List;
import java.util.Objects;

public final class IntegerProperty extends Property<Integer> {
    private final List<Integer> values;

    private IntegerProperty(String name, int min, int max) {
        super(name, Integer.class);
        long count = (long) max - min + 1;
        if (count < 1 || count > Integer.MAX_VALUE) throw new IllegalArgumentException("Invalid range for " + name);
        values = new AbstractList<>() {
            public int size() { return (int) count; }
            public Integer get(int index) { return min + Objects.checkIndex(index, size()); }
            public int indexOf(Object value) {
                return value instanceof Integer i && i >= min && i <= max ? i - min : -1;
            }
            public boolean contains(Object value) { return indexOf(value) >= 0; }
        };
    }

    public static IntegerProperty create(String name, int min, int max) { return new IntegerProperty(name, min, max); }
    @Override public List<Integer> getPossibleValues() { return values; }
    @Override public String getName(Integer value) {
        if (!isValidValue(value)) throw new IllegalArgumentException("Invalid " + getName() + " value: " + value);
        return value.toString();
    }
}
