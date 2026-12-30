package net.neoforged.neoforge.entity;

import java.io.IOException;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * NeoForge 26.4-aligned interface for entities that transmit extra immutable spawn state
 * before entering the client world. Supported for both living and non-living entities.
 */
public interface IEntityWithComplexSpawn {
    int MAX_BYTES = 4096;

    void writeSpawnData(RegistryFriendlyByteBuf buffer) throws IOException;
    void readSpawnData(RegistryFriendlyByteBuf additionalData) throws IOException;
}
