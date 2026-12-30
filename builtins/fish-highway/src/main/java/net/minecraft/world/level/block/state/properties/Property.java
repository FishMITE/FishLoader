package net.minecraft.world.level.block.state.properties;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.world.level.block.state.BlockState;

/** A named, finite property accepted by an R196 block state. */
public abstract class Property<T extends Comparable<T>> {
    private final String name;
    private final Class<T> valueClass;
    private final Codec<T> codec = Codec.STRING
        .comapFlatMap(
            namex -> this.getValue(namex)
                .map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Unable to read property: " + this + " with value: " + namex)),
            this::getName
        );
    private final Codec<Property.Value<T>> valueCodec = this.codec.xmap(this::value, Property.Value::value);

    protected Property(String name, Class<T> valueClass) {
        if (name == null || !name.matches("[a-z0-9_]+")) throw new IllegalArgumentException("Invalid property name: " + name);
        this.name = name;
        this.valueClass = Objects.requireNonNull(valueClass);
    }
    public Property.Value<T> value(T value) {
        return new Property.Value<>(this, value);
    }

    public Property.Value<T> value(BlockState stateHolder) {
        return new Property.Value<>(this, stateHolder.getValue(this));
    }

    public Stream<Property.Value<T>> getAllValues() {
        return this.getPossibleValues().stream().map(this::value);
    }

    public Codec<T> codec() {
        return this.codec;
    }

    public Codec<Property.Value<T>> valueCodec() {
        return this.valueCodec;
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

    public record Value<T extends Comparable<T>>(Property<T> property, T value) {
        public Value {
            if (!property.getPossibleValues().contains(value)) {
                throw new IllegalArgumentException("Value " + value + " does not belong to property " + property);
            }
        }

        @Override
        public String toString() {
            return this.property.getName() + "=" + this.property.getName(this.value);
        }

        public String valueName() {
            return this.property.getName(this.value);
        }
    }
}
