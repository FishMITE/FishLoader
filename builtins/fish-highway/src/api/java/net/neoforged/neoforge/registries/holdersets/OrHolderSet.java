package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public final class OrHolderSet<T> extends CompositeHolderSet<T> {
    public OrHolderSet(List<HolderSet<T>> values) { super(values); }
    @SafeVarargs public OrHolderSet(HolderSet<T>... values) { this(List.of(values)); }
    public List<Holder<T>> contents() { return combine(false); }
    public HolderSetType type() { return TYPE; }
    public static final HolderSetType TYPE = new HolderSetType() {
        public <T> MapCodec<OrHolderSet<T>> makeCodec(Registry<T> registry, Codec<HolderSet<T>> nested) {
            return nested.listOf().fieldOf("values").xmap(values -> new OrHolderSet<T>(values), OrHolderSet::values);
        }
        public <T> StreamCodec<RegistryFriendlyByteBuf, OrHolderSet<T>> makeStreamCodec(
                Registry<T> registry, StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> nested) {
            return net.minecraft.network.codec.ByteBufCodecs.list(nested, 65536).map(OrHolderSet::new, OrHolderSet::values);
        }
    };
}
