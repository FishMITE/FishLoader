package net.minecraft.world.level.block.state.properties;

import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/** A named, finite property accepted by an R196 block state. */
public abstract class Property<T extends Comparable<T>> {
    private final String name;
    private final Class<T> valueClass;
    protected Property(String name, Class<T> valueClass) {
        if (name == null || !name.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Invalid property name: " + name);
        this.name = name;
        this.valueClass = Objects.requireNonNull(valueClass);
    }
    public final String getName() { return name; }
    public final Class<T> getValueClass() { return valueClass; }
    public abstract Collection<T> getPossibleValues();
    public abstract String getName(T value);
    public final Optional<T> getValue(String name) {
        if (this instanceof IntegerProperty) {
            try {
                T value = valueClass.cast(Integer.valueOf(name));
                return isValidValue(value) && getName(value).equals(name) ? Optional.of(value) : Optional.empty();
            } catch (NumberFormatException invalid) {
                return Optional.empty();
            }
        }
        return getPossibleValues().stream().filter(v -> getName(v).equals(name)).findFirst();
    }
    public final boolean isValidValue(Object value) { return valueClass.isInstance(value) && getPossibleValues().contains(value); }
    public static String name(Enum<?> value) { return value.name().toLowerCase(Locale.ROOT); }
}
