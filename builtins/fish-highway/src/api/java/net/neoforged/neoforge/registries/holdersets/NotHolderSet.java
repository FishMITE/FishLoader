package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public final class NotHolderSet<T> implements ICustomHolderSet<T> {
    private final Registry<T> registry;
    public Registry<T> registry() { return registry; }
    private final HolderSet<T> value;
    public NotHolderSet(Registry<T> registry, HolderSet<T> value) {
        this.registry = Objects.requireNonNull(registry);
        this.value = Objects.requireNonNull(value);
    }
    public HolderSet<T> value() { return value; }
    public List<Holder<T>> contents() {
        var excluded = new HashSet<Holder<T>>();
        for (var holder : value) excluded.add(holder.getDelegate());
        var result = new ArrayList<Holder<T>>();
        for (var entry : registry) {
            var holder = registry.wrapAsHolder(entry);
            if (!excluded.contains(holder)) result.add(holder);
        }
        return List.copyOf(result);
    }
    public HolderSetType type() { return TYPE; }
    public static final HolderSetType TYPE = new HolderSetType() {
        public <T> MapCodec<NotHolderSet<T>> makeCodec(Registry<T> registry, Codec<HolderSet<T>> nested) {
            return nested.fieldOf("value").xmap(value -> new NotHolderSet<>(registry, value), NotHolderSet::value);
        }
        public <T> StreamCodec<RegistryFriendlyByteBuf, NotHolderSet<T>> makeStreamCodec(
                Registry<T> registry, StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> nested) {
            return nested.map(value -> new NotHolderSet<>(registry, value), NotHolderSet::value);
        }
    };
}
