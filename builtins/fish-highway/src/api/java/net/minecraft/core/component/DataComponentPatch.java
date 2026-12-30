package net.minecraft.core.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.io.IOException;
import java.util.LinkedHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** An absent key inherits the prototype. An empty Optional explicitly removes it. */
public final class DataComponentPatch {
    public static final DataComponentPatch EMPTY = new DataComponentPatch(Map.of());

    public static final Codec<DataComponentPatch> CODEC =
            Codec.<PatchKey, Object>dispatchedMap(PatchKey.CODEC, PatchKey::valueCodec).xmap(entries -> {
                var values = new HashMap<DataComponentType<?>, Optional<?>>();
                entries.forEach((key, value) -> values.put(key.type(), Optional.ofNullable(Removed.removedToNull(value))));
                return snapshot(values);
            }, patch -> {
                var entries = new LinkedHashMap<PatchKey, Object>();
                patch.changes.forEach((type, value) -> {
                    if (!type.isTransient())
                        entries.put(new PatchKey(type, value.isEmpty()), Removed.nullToRemoved(value.orElse(null)));
                });
                return entries;
            });

    public static final StreamCodec<RegistryFriendlyByteBuf, DataComponentPatch> STREAM_CODEC =
            StreamCodec.of(DataComponentPatch::write, DataComponentPatch::read);

    private static void write(RegistryFriendlyByteBuf output, DataComponentPatch patch) throws IOException {
        int positive = 0;
        for (var value : patch.changes.values()) if (value.isPresent()) positive++;
        output.writeVarInt(positive);
        output.writeVarInt(patch.size() - positive);
        for (var entry : patch.entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            DataComponentType.STREAM_CODEC.encode(output, entry.getKey());
            patch.writeValue(output, entry.getKey());
        }
        for (var entry : patch.entrySet()) {
            if (entry.getValue().isEmpty()) DataComponentType.STREAM_CODEC.encode(output, entry.getKey());
        }
    }

    private <T> void writeValue(RegistryFriendlyByteBuf output, DataComponentType<T> type) throws IOException {
        valueCodec(type).encode(output, get(type).orElseThrow());
    }

    private static <T> StreamCodec<? super RegistryFriendlyByteBuf, T> valueCodec(DataComponentType<T> type) {
        return type.streamCodec() != null ? type.streamCodec() : ByteBufCodecs.fromCodecWithRegistries(type.codecOrThrow());
    }

    private static DataComponentPatch read(RegistryFriendlyByteBuf input) throws IOException {
        int positive = input.readVarInt();
        int negative = input.readVarInt();
        if (positive == 0 && negative == 0) return EMPTY;
        if (positive < 0 || negative < 0 || (long) positive + negative > input.registryAccess().registryOrThrow(DataComponentType.TYPES).size())
            throw new IOException("Invalid component patch size");
        var values = new HashMap<DataComponentType<?>, Optional<?>>();
        for (int i = 0; i < positive + negative; i++) {
            var type = DataComponentType.STREAM_CODEC.decode(input);
            if (values.containsKey(type)) throw new IOException("Duplicate component in patch");
            values.put(type, i < positive ? Optional.of(valueCodec(type).decode(input)) : Optional.empty());
        }
        return snapshot(values);
    }

    private record PatchKey(DataComponentType<?> type, boolean removed) {
        public static final Codec<DataComponentPatch.PatchKey> CODEC = Codec.STRING
            .flatXmap(
                string -> {
                    boolean removed = string.startsWith("!");
                    if (removed) {
                        string = string.substring("!".length());
                    }

                    Identifier id = Identifier.tryParse(string);
                    DataComponentType<?> type = DataComponentType.registry().getValue(id);
                    if (type == null) {
                        return DataResult.error(() -> "No component with type: '" + id + "'");
                    } else {
                        return type.isTransient()
                            ? DataResult.error(() -> "'" + id + "' is not a persistent component")
                            : DataResult.success(new DataComponentPatch.PatchKey(type, removed));
                    }
                },
                key -> {
                    DataComponentType<?> type = key.type();
                    Identifier id = DataComponentType.registry().getKey(type);
                    return id == null
                        ? DataResult.error(() -> "Unregistered component: " + type)
                        : DataResult.success(key.removed() ? "!" + id : id.toString());
                }
            );

        public Codec<?> valueCodec() {
            return this.removed ? Removed.CODEC : this.type.codecOrThrow();
        }
    }

    private final Map<DataComponentType<?>, Optional<?>> changes;

    private DataComponentPatch(Map<DataComponentType<?>, Optional<?>> changes) {
        this.changes = Map.copyOf(changes);
    }

    static DataComponentPatch snapshot(Map<DataComponentType<?>, Optional<?>> changes) {
        return changes.isEmpty() ? EMPTY : new DataComponentPatch(changes);
    }

    /** Returns null if the component is unchanged. */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> get(DataComponentType<T> type) {
        return (Optional<T>) changes.get(type);
    }

    public <T> T get(DataComponentGetter prototype, DataComponentType<? extends T> type) {
        var change = get(type);
        return change == null ? prototype.get(type) : change.orElse(null);
    }

    public Set<Map.Entry<DataComponentType<?>, Optional<?>>> entrySet() { return changes.entrySet(); }
    public Set<DataComponentType<?>> keySet() { return changes.keySet(); }
    public boolean isPatched(DataComponentType<?> type) { return changes.containsKey(type); }
    public int size() { return changes.size(); }
    public boolean isEmpty() { return changes.isEmpty(); }

    @Override
    public boolean equals(Object other) {
        return other instanceof DataComponentPatch patch && changes.equals(patch.changes);
    }

    @Override
    public int hashCode() { return changes.hashCode(); }

    public DataComponentPatch without(DataComponentType<?> type) {
        if (!changes.containsKey(type)) return this;
        var copy = new HashMap<>(changes);
        copy.remove(type);
        return snapshot(copy);
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final Map<DataComponentType<?>, Optional<?>> changes = new HashMap<>();

        public <T> Builder set(DataComponentType<T> type, T value) {
            changes.put(Objects.requireNonNull(type), Optional.of(value));
            return this;
        }

        public <T> Builder set(TypedDataComponent<T> entry) {
            return set(entry.type(), entry.value());
        }

        public Builder set(Iterable<? extends TypedDataComponent<?>> entries) {
            for (var value : entries) set(value);
            return this;
        }

        public Builder addAll(DataComponentPatch patch) {
            changes.putAll(patch.changes);
            return this;
        }

        public Builder remove(DataComponentType<?> type) {
            changes.put(Objects.requireNonNull(type), Optional.empty());
            return this;
        }

        public DataComponentPatch build() { return snapshot(changes); }
    }
}
