package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.AnvilChunkLoader;
import net.minecraft.Chunk;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagList;
import net.minecraft.World;
import org.moddedmite.fishloader.builtin.highway.game.serialization.EntityTypeSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ItemStackSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilChunkLoader.class)
public abstract class AnvilItemChecksumMixin {
    // These two checks bypass ItemStack.calcChecksum on both save and load.
    @Redirect(method = {"calcEntityChecksum", "calcTileEntityChecksum"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/ItemStack;itemID:I"), require = 2)
    private int highway$stableIdentity(ItemStack stack) {
        return ItemStackSerialization.checksumIdentity(stack);
    }

    // Missing numeric tags read as zero and missing lists read as empty in R196.
    @Inject(method = "readChunkFromNBT", at = @At("HEAD"))
    private void highway$checkEntityTags(World world, NBTTagCompound level, CallbackInfoReturnable<Chunk> ci) {
        highway$requireEntities(level, "Entities", "EntityData");
        highway$requireEntities(level, "TileEntities", "TileEntityData");
    }

    @Unique
    private static void highway$requireEntities(NBTTagCompound level, String checksum, String data) {
        if (!(level.getTag(checksum) instanceof NBTTagInt)) {
            throw new RegistrySerializationException("Missing or invalid " + checksum + " checksum");
        }
        if (!(level.getTag(data) instanceof NBTTagList list)) {
            throw new RegistrySerializationException("Missing or invalid " + data);
        }
        for (int i = 0; i < list.tagCount(); i++) {
            if (!(list.tagAt(i) instanceof NBTTagCompound tag)) {
                throw new RegistrySerializationException("Invalid " + data + "[" + i + "]");
            }
            if (data.equals("EntityData")) EntityTypeSerialization.validateEntity(tag);
            else EntityTypeSerialization.validateBlockEntity(tag);
        }
    }

    // Abort before MITE's recovery handlers can remove entities or inventory contents.
    @Inject(method = "handleEntitiesChecksumFailure", at = @At("HEAD"))
    private void highway$invalidEntities(Chunk chunk, CallbackInfo ci) {
        throw new RegistrySerializationException("Entities checksum mismatch at [" + chunk.xPosition + ", " + chunk.zPosition + "]");
    }

    @Inject(method = "handleTileEntitiesChecksumFailure", at = @At("HEAD"))
    private void highway$invalidTileEntities(Chunk chunk, CallbackInfo ci) {
        throw new RegistrySerializationException("TileEntities checksum mismatch at [" + chunk.xPosition + ", " + chunk.zPosition + "]");
    }
}
