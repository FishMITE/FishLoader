package net.minecraft.world.level.block.state.properties;

import java.util.List;
import java.util.stream.IntStream;

public final class IntegerProperty extends Property<Integer> {
    private final List<Integer> values;
    private IntegerProperty(String name, int min, int max) {
        super(name, Integer.class);
        if (min > max || (long) max - min > 15) throw new IllegalArgumentException("R196 property range must contain 1 to 16 values");
        values = IntStream.rangeClosed(min, max).boxed().toList();
    }
    public static IntegerProperty create(String name, int min, int max) { return new IntegerProperty(name, min, max); }
    @Override public List<Integer> getPossibleValues() { return values; }
    @Override public String getName(Integer value) { if (!isValidValue(value)) throw new IllegalArgumentException("Invalid " + getName() + " value: " + value); return value.toString(); }
}
