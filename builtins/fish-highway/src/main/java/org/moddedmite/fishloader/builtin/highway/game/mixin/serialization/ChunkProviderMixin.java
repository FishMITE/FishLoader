package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.ChunkProviderServer;
import net.minecraft.ReportedException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkProviderServer.class)
public abstract class ChunkProviderMixin {
    // The vanilla exception handler returns null, which makes loadChunk generate a replacement chunk.
    @Redirect(method = "safeLoadChunk", at = @At(value = "INVOKE",
            target = "Ljava/lang/Exception;printStackTrace()V"), require = 1)
    private void highway$preserveChunk(Exception failure, int x, int z) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof MissingRegistryEntryException missing) {
                throw new MissingRegistryEntryException("Cannot load chunk [" + x + ", " + z + "]: "
                        + missing.getMessage(), failure);
            }
            if (cause instanceof RegistrySerializationException invalid) {
                throw new RegistrySerializationException("Cannot load chunk [" + x + ", " + z + "]: "
                        + invalid.getMessage(), failure);
            }
            // R196's typed NBT getters wrap an unexpected tag type in a crash report.
            if (cause instanceof ReportedException && cause.getCause() instanceof ClassCastException) {
                throw new RegistrySerializationException("Invalid NBT type in chunk [" + x + ", " + z + "]", failure);
            }
        }
        failure.printStackTrace();
    }
}
