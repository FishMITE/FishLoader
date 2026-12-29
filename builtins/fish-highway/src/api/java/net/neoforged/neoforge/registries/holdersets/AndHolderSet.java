package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

public final class AndHolderSet<T> extends CompositeHolderSet<T> {
    public AndHolderSet(List<HolderSet<T>> values) { super(values); }
    @SafeVarargs public AndHolderSet(HolderSet<T>... values) { this(List.of(values)); }
    public List<Holder<T>> contents() { return combine(true); }
    public HolderSetType type() { return TYPE; }
    public static final HolderSetType TYPE = new HolderSetType() {
        public <T> MapCodec<AndHolderSet<T>> makeCodec(Registry<T> registry, Codec<HolderSet<T>> nested) {
            return nested.listOf().fieldOf("values").xmap(values -> new AndHolderSet<T>(values), AndHolderSet::values);
        }
        public <T> StreamCodec<RegistryFriendlyByteBuf, AndHolderSet<T>> makeStreamCodec(
                Registry<T> registry, StreamCodec<RegistryFriendlyByteBuf, HolderSet<T>> nested) {
            return net.minecraft.network.codec.ByteBufCodecs.list(nested, 65536).map(AndHolderSet::new, AndHolderSet::values);
        }
    };
}
