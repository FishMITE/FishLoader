package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Chunk;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import org.moddedmite.fishloader.builtin.highway.game.network.ChunkPalettes;
import net.minecraft.ExtendedBlockStorage;
import org.moddedmite.fishloader.builtin.highway.game.network.RegistryConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Chunk.class)
public abstract class NetworkChunkMixin {
    // Partial updates can reuse a section with high bits left over from the previous local mapping.
    @Redirect(method = "fillChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ExtendedBlockStorage;getBlockLSBArray()[B"))
    private byte[] highway$startSection(ExtendedBlockStorage section, byte[] data, int primary, int extra, boolean full) {
        ((WideSection) (Object) section).highway$reset();
        if (!full && section.getBlockMSBArray() != null && (extra & (1 << (section.getYLocation() >> 4))) == 0) {
            section.clearMSBArray();
        }
        return section.getBlockLSBArray();
    }

    @Redirect(method = "fillChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ExtendedBlockStorage;removeInvalidBlocks()V"))
    private void highway$translateSection(ExtendedBlockStorage section) {
        if (ChunkPalettes.restore(section)) return;
        RegistryConnection.ids().section(section);
        section.removeInvalidBlocks();
    }
}
