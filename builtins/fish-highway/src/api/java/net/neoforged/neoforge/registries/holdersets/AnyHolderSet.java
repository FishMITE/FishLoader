package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public final class AnyHolderSet<T> implements ICustomHolderSet<T> {
    private final Registry<T> registry;
    public Registry<T> registry() { return registry; }
    public AnyHolderSet(Registry<T> registry) { this.registry = Objects.requireNonNull(registry); }
    public int size() { return registry.size(); }
    public List<Holder<T>> contents() {
        var result = new ArrayList<Holder<T>>(size());
        for (var entry : registry) result.add(registry.wrapAsHolder(entry));
        return List.copyOf(result);
    }
    public HolderSetType type() { return TYPE; }
    public static final HolderSetType TYPE = new HolderSetType() {
        public <T> MapCodec<AnyHolderSet<T>> makeCodec(Registry<T> registry, Codec<HolderSet<T>> nested) {
            return MapCodec.unit(new AnyHolderSet<>(registry));
        }
        public <T> StreamCodec<RegistryFriendlyByteBuf, AnyHolderSet<T>> makeStreamCodec(
                Registry<T> registry, StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> nested) {
            return StreamCodec.of((buf, value) -> {}, buf -> new AnyHolderSet<>(registry));
        }
    };
}
