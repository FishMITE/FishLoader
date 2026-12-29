package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.serialization.BlockSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TileEntityPiston.class)
public abstract class PistonMixin extends TileEntity implements PistonMovement.Carrier {
    @Shadow private int storedBlockID;
    @Shadow private int storedMetadata;
    @Shadow private boolean shouldHeadBeRendered;
    @Unique private BlockState highway$state;
    @Unique private NBTTagCompound highway$tile;

    @Override public void highway$carry(BlockState state, NBTTagCompound tile) {
        if (state.isAir() || state.block().blockID != storedBlockID || state.metadata() != storedMetadata)
            throw new IllegalArgumentException("Moving piston state mismatch");
        highway$state = state;
        highway$tile = tile;
    }

    @Override public BlockState highway$movedState() {
        return highway$state != null ? highway$state : BlockState.of(Block.blocksList[storedBlockID], storedMetadata);
    }

    @Inject(method="writeToNBT", at=@At("RETURN"))
    private void highway$save(NBTTagCompound tag, CallbackInfo ci) {
        if (highway$state != null) PistonMovement.writeProperties(tag, highway$state);
        if (highway$tile != null) tag.setCompoundTag("MovedTile", (NBTTagCompound)highway$tile.copy());
        tag.setBoolean("RenderHead", shouldHeadBeRendered);
    }

    @Inject(method="readFromNBT", at=@At("RETURN"))
    private void highway$load(NBTTagCompound tag, CallbackInfo ci) {
        highway$state = PistonMovement.readState(tag, storedBlockID, storedMetadata);
        highway$tile = tag.hasKey("MovedTile") ? (NBTTagCompound)tag.getCompoundTag("MovedTile").copy() : null;
        shouldHeadBeRendered = tag.getBoolean("RenderHead");
    }

    @Redirect(method={"updateEntity","clearPistonTileEntity"}, at=@At(value="INVOKE",
            target="Lnet/minecraft/World;setBlock(IIIIII)Z"), require=2)
    private boolean highway$finish(World world, int x, int y, int z, int id, int meta, int flags) {
        if (highway$state == null) return world.setBlock(x,y,z,id,meta,flags);
        return PistonMovement.finish(world, new BlockPos(x,y,z), highway$state, highway$tile, flags);
    }

    @Redirect(method = "writeToNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"))
    private void highway$writeBlock(NBTTagCompound tag, String key, int slot) {
        tag.setString(key, BlockSerialization.name(slot));
    }

    @Redirect(method = "readFromNBT", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"))
    private int highway$readBlock(NBTTagCompound tag, String key) {
        return BlockSerialization.readId(tag, key);
    }

    @Shadow private float progress;
    @Shadow private float lastProgress;
    @Override public void highway$progress(float value) { progress = lastProgress = value; }

    @Override public Packet getDescriptionPacket() {
        return new Packet132TileEntityData(xCoord, yCoord, zCoord, PistonMovement.DISPLAY,
                PistonMovement.display((TileEntityPiston)(Object)this));
    }
}
