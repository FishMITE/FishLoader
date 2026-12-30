package net.minecraft.network;

import java.io.DataInput;
import java.io.DataOutput;
import java.util.Objects;
import net.minecraft.core.HolderLookup;
import net.neoforged.neoforge.network.connection.ConnectionType;

public final class RegistryFriendlyByteBuf extends FriendlyByteBuf {
    private final HolderLookup.Provider registries;
    private final ConnectionType connectionType;

    public RegistryFriendlyByteBuf(DataInput input, HolderLookup.Provider registries) {
        this(input, registries, ConnectionType.NEOFORGE);
    }

    public RegistryFriendlyByteBuf(DataOutput output, HolderLookup.Provider registries) {
        this(output, registries, ConnectionType.NEOFORGE);
    }

    public RegistryFriendlyByteBuf(DataInput input, HolderLookup.Provider registries, ConnectionType connectionType) {
        super(input);
        this.registries = Objects.requireNonNull(registries);
        this.connectionType = Objects.requireNonNull(connectionType);
    }

    public RegistryFriendlyByteBuf(DataOutput output, HolderLookup.Provider registries, ConnectionType connectionType) {
        super(output);
        this.registries = Objects.requireNonNull(registries);
        this.connectionType = Objects.requireNonNull(connectionType);
    }

    public HolderLookup.Provider registryAccess() { return registries; }

    public ConnectionType getConnectionType() { return connectionType; }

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
