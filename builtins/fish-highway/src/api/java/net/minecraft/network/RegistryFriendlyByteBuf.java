package net.minecraft.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.util.Objects;
import net.minecraft.core.HolderLookup;

public final class RegistryFriendlyByteBuf extends FriendlyByteBuf {
    private final HolderLookup.Provider registries;

    public RegistryFriendlyByteBuf(DataInput input, HolderLookup.Provider registries) {
        super(input);
        this.registries = Objects.requireNonNull(registries);
    }

    public RegistryFriendlyByteBuf(DataOutput output, HolderLookup.Provider registries) {
        super(output);
        this.registries = Objects.requireNonNull(registries);
    }

    public HolderLookup.Provider registryAccess() { return registries; }

    private boolean customHolderSets = true;

    public RegistryFriendlyByteBuf(DataOutput output, HolderLookup.Provider registries, boolean customHolderSets) {
        this(output, registries);
        this.customHolderSets = customHolderSets;
    }

    public boolean supportsCustomHolderSets() { return customHolderSets; }

    // DataInput cannot rewind. Only the first VarInt of a holder set needs lookahead.
    private Integer peeked;

    public int peekVarInt() {
        if (peeked == null) peeked = super.readVarInt();
        return peeked;
    }

    @Override public int readVarInt() {
        if (peeked == null) return super.readVarInt();
        int value = peeked;
        peeked = null;
        return value;
    }

    private int nesting;

    /** Count recursive children per buffer, including custom ingredient wrappers. */
    public static <T> net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf,T> nested(
            net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf,T> codec) {
        return net.minecraft.network.codec.StreamCodec.ofChecked((buf, value) -> {
            if (buf.nesting >= 64) throw new java.io.IOException("Excessive codec nesting");
            buf.nesting++;
            try { codec.encode(buf, value); }
            finally { buf.nesting--; }
        }, buf -> {
            if (buf.nesting >= 64) throw new java.io.IOException("Excessive codec nesting");
            buf.nesting++;
            try { return codec.decode(buf); }
            finally { buf.nesting--; }
        });
    }
}
