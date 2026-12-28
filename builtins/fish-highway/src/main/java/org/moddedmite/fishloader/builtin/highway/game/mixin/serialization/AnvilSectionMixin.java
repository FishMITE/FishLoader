package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.AnvilChunkLoader;
import net.minecraft.Chunk;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.ExtendedBlockStorage;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SectionSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.io.DataInput;

@Mixin(AnvilChunkLoader.class)
public abstract class AnvilSectionMixin {
    @Shadow protected abstract int calcSectionChecksum(int seed, int y, byte[] low);

    // This call only runs after a region stream was found. A decoding error is not an absent chunk.
    @Redirect(method = "loadChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/CompressedStreamTools;read(Ljava/io/DataInput;)Lnet/minecraft/NBTTagCompound;"))
    private NBTTagCompound highway$readChunkTag(DataInput input) {
        try {
            return CompressedStreamTools.read(input);
        } catch (Exception failure) {
            throw new RegistrySerializationException("Cannot decode Anvil NBT", failure);
        }
    }

    // Guard before R196's "missing level/block data" branches can return null and regenerate the chunk.
    @Inject(method = "checkedReadChunkFromNBT", at = @At("HEAD"))
    private void highway$requireSections(World world, int x, int z, NBTTagCompound root,
                                         CallbackInfoReturnable<Chunk> ci) {
        if (!(root.getTag("Level") instanceof NBTTagCompound level)
                || !(level.getTag("Sections") instanceof NBTTagList)) {
            throw new RegistrySerializationException("Missing Level.Sections at [" + x + ", " + z + "]");
        }
        if (!(level.getTag("xPos") instanceof NBTTagInt savedX) || savedX.data != x
                || !(level.getTag("zPos") instanceof NBTTagInt savedZ) || savedZ.data != z) {
            throw new RegistrySerializationException("Wrong chunk coordinates at [" + x + ", " + z + "]");
        }
    }

    @Redirect(method = "writeChunkToNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ExtendedBlockStorage;getBlockLSBArray()[B", ordinal = 1))
    private byte[] highway$captureWide(ExtendedBlockStorage section, @Local(index = 10) NBTTagCompound tag) {
        int[] wide = ((WideSection) (Object) section).highway$blocks();
        if (wide != null) tag.setIntArray(SectionSerialization.WIDE, wide);
        int[] extensions = ((WideSection) (Object) section).highway$extensions();
        if (extensions != null) tag.setIntArray(SectionSerialization.EXTENSIONS, extensions);
        return section.getBlockLSBArray();
    }

    @Redirect(method = "readChunkFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ExtendedBlockStorage;removeInvalidBlocks()V"))
    private void highway$restoreWide(ExtendedBlockStorage section, @Local(index = 12) NBTTagCompound tag) {
        if (tag.hasKey(SectionSerialization.WIDE)) {
            ((WideSection) (Object) section).highway$load(tag.getIntArray(SectionSerialization.WIDE));
        } else section.removeInvalidBlocks();
        if (tag.hasKey(SectionSerialization.EXTENSIONS)) {
            int[] extensions = tag.getIntArray(SectionSerialization.EXTENSIONS);
            var access = (WideSection) (Object) section;
            for (int i = 0; i < extensions.length; i++)
                if (extensions[i] != 0) access.highway$extension(i, extensions[i]);
        }
    }

    @Redirect(method="writeChunkToNBT", at=@At(value="INVOKE",
            target="Lnet/minecraft/Chunk;getBlockStorageArray()[Lnet/minecraft/ExtendedBlockStorage;"))
    private ExtendedBlockStorage[] highway$storage(Chunk chunk) {
        return ExtendedChunk.of(chunk)==null ? chunk.getBlockStorageArray() : new ExtendedBlockStorage[0];
    }

    @Redirect(method="readChunkFromNBT", at=@At(value="INVOKE",
            target="Lnet/minecraft/Chunk;setStorageArrays([Lnet/minecraft/ExtendedBlockStorage;)V"))
    private void highway$restore(Chunk chunk, ExtendedBlockStorage[] sections, World world, NBTTagCompound level) {
        if (ExtendedChunk.of(chunk)==null) chunk.setStorageArrays(sections);
        else SerializableChunkData.read(chunk,level);
    }

    // Capture the same seed component (including invalidate_checksum) used by the rest of Anvil.
    @Redirect(method = "writeChunkToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setTag(Ljava/lang/String;Lnet/minecraft/NBTBase;)V"))
    private void highway$writeSections(NBTTagCompound level, String key, NBTBase value, @Local(index = 4) int seed,
                                       @Local(argsOnly=true) Chunk chunk) {
        if (ExtendedChunk.of(chunk)!=null) { SerializableChunkData.copyOf(chunk,level); return; }
        if (!"Sections".equals(key)) throw new RegistrySerializationException("Unexpected Anvil field " + key);
        SectionSerialization.write(level, (NBTTagList) value, seed);
    }

    @Redirect(method = "readChunkFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getTagList(Ljava/lang/String;)Lnet/minecraft/NBTTagList;"))
    private NBTTagList highway$readSections(NBTTagCompound level, String key, @Local(index = 6) int seed,
                                             @Local(argsOnly=true) World world) {
        if (ExtendedChunk.layout(world)!=null) return new NBTTagList();
        if (!"Sections".equals(key)) throw new RegistrySerializationException("Unexpected Anvil field " + key);
        NBTTagList runtime = SectionSerialization.read(level, seed);
        // Only after validating the disk checksum, supply the transient checksum expected by the MITE loop.
        for (int i = 0; i < runtime.tagCount(); i++) {
            var section = (NBTTagCompound) runtime.tagAt(i);
            section.setInteger("Blocks", calcSectionChecksum(seed, section.getByte("Y"), section.getByteArray("BlockData")));
        }
        return runtime;
    }

    @Inject(method = "handleSectionChecksumFailure", at = @At("HEAD"))
    private void highway$invalidRuntimeSection(CallbackInfo ci) {
        throw new RegistrySerializationException("Runtime section checksum mismatch");
    }

    @Redirect(method = "saveChunk", at = @At(value = "INVOKE", target = "Ljava/lang/Exception;printStackTrace()V"))
    private void highway$failSave(Exception failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof RegistrySerializationException invalid) throw invalid;
        }
        failure.printStackTrace();
    }
}
