package net.minecraft.world.attribute;

import com.mojang.serialization.Codec;
import java.util.Objects;

public final class EnvironmentAttribute<T> {
    private final AttributeType<T> type;
    private final T fallback;
    private final boolean positional;
    private final boolean syncable;

    private EnvironmentAttribute(Builder<T> builder) {
        type = builder.type;
        fallback = Objects.requireNonNull(builder.fallback, "Missing environment default");
        positional = builder.positional;
        syncable = builder.syncable;
    }

    public AttributeType<T> type() { return type; }
    public T defaultValue() { return fallback; }
    public Codec<T> valueCodec() { return type.valueCodec(); }
    public boolean isPositional() { return positional; }
    public boolean isSyncable() { return syncable; }

    public static <T> Builder<T> builder(AttributeType<T> type) { return new Builder<>(type); }

    public static final class Builder<T> {
        private final AttributeType<T> type;
        private T fallback;
        private boolean positional = true;
        private boolean syncable = false;

        public Builder(AttributeType<T> type) { this.type = Objects.requireNonNull(type); }
        public Builder<T> defaultValue(T value) { fallback = value; return this; }
        public Builder<T> notPositional() { positional = false; return this; }
        public Builder<T> syncable() { syncable = true; return this; }
        public EnvironmentAttribute<T> build() { return new EnvironmentAttribute<>(this); }
    }
}
