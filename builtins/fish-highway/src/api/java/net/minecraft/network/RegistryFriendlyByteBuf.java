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
}
