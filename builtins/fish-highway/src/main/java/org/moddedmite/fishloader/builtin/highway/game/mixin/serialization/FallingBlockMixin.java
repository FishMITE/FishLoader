package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.EntityFallingSand;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityFallingSand.class)
public abstract class FallingBlockMixin {
    @Shadow public int blockID;
    @Shadow public int metadata;

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void highway$writeState(NBTTagCompound tag, CallbackInfo ci) {
        if (blockID == 0 || (metadata & ~255) != 0) {
            throw new RegistrySerializationException("Invalid falling BlockState");
        }
        var state = new NBTTagCompound();
        state.setString("Name", BlockSerialization.name(blockID));
        state.setByte("Meta", (byte) metadata);
        tag.setCompoundTag("BlockState", state);
        tag.removeTag("Tile");
        tag.removeTag("TileID");
        tag.removeTag("Data");
    }

    // R196 also restores damage, timing and nested tile data. Give it a private numeric view.
    @ModifyVariable(method = "readEntityFromNBT", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private NBTTagCompound highway$readState(NBTTagCompound tag) {
        if (tag.hasKey("Tile") || tag.hasKey("TileID") || tag.hasKey("Data")
                || !(tag.getTag("BlockState") instanceof NBTTagCompound state)
                || !(state.getTag("Meta") instanceof NBTTagByte meta)) {
            throw new RegistrySerializationException("Expected a falling BlockState with byte Meta");
        }
        int slot = BlockSerialization.readId(state, "Name");
        if (slot == 0) throw new RegistrySerializationException("Air cannot be a falling BlockState");
        var view = (NBTTagCompound) tag.copy();
        view.setInteger("TileID", slot);
        view.setByte("Data", meta.data);
        return view;
    }
}
