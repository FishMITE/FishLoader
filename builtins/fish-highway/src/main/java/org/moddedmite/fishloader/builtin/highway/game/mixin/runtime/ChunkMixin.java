package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.moddedmite.fishloader.builtin.highway.game.events.WorldChanges;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.Chunk;
import net.minecraft.TileEntity;
import org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement;
import net.minecraft.Block;
import net.minecraft.World;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import org.moddedmite.fishloader.builtin.highway.game.serialization.PoiSectionStorage;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.StructureIndex;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.StructureRules;
import net.minecraft.world.level.block.state.BlockState;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.ExtendedBlockStorage;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Chunk.class)
public abstract class ChunkMixin implements StructureIndex.Holder, PoiSectionStorage.Access {
    @org.spongepowered.asm.mixin.Unique private PoiSectionStorage highway$poiStorage;

    public PoiSectionStorage highway$poi(boolean create) {
        if (create && highway$poiStorage == null) highway$poiStorage = new PoiSectionStorage();
        return highway$poiStorage;
    }

    @org.spongepowered.asm.mixin.Unique
    private StructureIndex highway$index = StructureIndex.EMPTY;

    public StructureIndex highway$structures() { return highway$index; }
    public void highway$structures(StructureIndex index) { highway$index = index; }
    public java.util.List<?> highway$structureSpawns(int x, int y, int z, String category, java.util.List<?> fallback) {
        return StructureRules.spawns(highway$index,x,y,z,category,fallback);
    }

    @org.spongepowered.asm.mixin.Unique
    private void highway$invalidate(int x, int y, int z) {
        var chunk = (Chunk) (Object) this;
        if (highway$poiStorage != null) PoiSectionStorage.changed(chunk, x, y, z);
        if (!chunk.isChunkLoaded || chunk.worldObj == null) return;
        var listeners = CapabilityListenerHolder.of(chunk.worldObj);
        if (!listeners.isEmpty()) listeners.invalidatePos(new net.minecraft.core.BlockPos(
                (chunk.xPosition << 4) + x, y, (chunk.zPosition << 4) + z));
    }

    @Inject(method = "setBlockIDWithMetadata", at = @At("RETURN"))
    private void highway$blockChanged(int x, int y, int z, int id, int meta, int old,
                                      CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) highway$invalidate(x, y, z);
    }

    @Inject(method = "setBlockMetadata", at = @At("RETURN"))
    private void highway$metadataChanged(int x, int y, int z, int meta, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) highway$invalidate(x, y, z);
    }

    @Inject(method = "setChunkBlockTileEntity", at = @At("RETURN"))
    private void highway$tileChanged(int x, int y, int z, net.minecraft.TileEntity tile, CallbackInfo ci) {
        var chunk = (Chunk)(Object)this;
        highway$invalidate(x, y, z);
        if (chunk.isChunkLoaded && !tile.isInvalid() && chunk.chunkTileEntityMap.containsValue(tile))
            WorldChanges.load(chunk.worldObj,tile);
    }

    @Inject(method = "removeChunkBlockTileEntity", at = @At("RETURN"))
    private void highway$tileRemoved(int x, int y, int z, CallbackInfo ci) {
        highway$invalidate(x, y, z);
    }

    @Inject(method="onChunkLoad", at=@At("RETURN"))
    private void highway$fluidEdges(CallbackInfo ci) {
        if (net.neoforged.neoforge.fluids.FluidContact.enabled())
            net.minecraft.world.level.block.LiquidBlock.wakeEdges((Chunk)(Object)this);
    }

    @Inject(method = {"onChunkLoad", "onChunkUnload"}, at = @At("RETURN"))
    private void highway$chunkChanged(CallbackInfo ci) {
        var chunk = (Chunk) (Object) this;
        if (chunk.worldObj != null) CapabilityListenerHolder.of(chunk.worldObj)
                .invalidateChunk(chunk.xPosition, chunk.zPosition);
    }

    @Inject(method = "setBlockIDWithMetadata", cancellable = true,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Chunk;getBlockMetadata(III)I"))
    private void highway$begin(int x, int y, int z, int id, int meta, int old,
                               CallbackInfoReturnable<Boolean> result, @Share("state") LocalRef<BlockState> pending) {
        var chunk = (Chunk) (Object) this;
        var state = StateWrite.take(chunk, x, y, z);
        if (state == null || state.isAir()) return;
        if (state.getBlock().blockID != id || state.getMetadata() != meta)
            throw new IllegalStateException("Unexpected nested state write");
        if (old == id && chunk.getBlockMetadata(x, y, z) == meta) {
            var section = (WideSection) (Object) chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)];
            boolean changed = !section.highway$state(x, y & 15, z).equals(state);
            if (changed) {
                section.highway$store(x, y & 15, z, state);
                chunk.setChunkModified();
                highway$invalidate(x, y, z);
            }
            result.setReturnValue(changed);
        } else pending.set(state);
    }

    @Inject(method = "setBlockIDWithMetadata", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/ExtendedBlockStorage;setExtBlockMetadata(IIII)V"))
    private void highway$commit(int x, int y, int z, int id, int meta, int old,
                                CallbackInfoReturnable<Boolean> result, @Share("state") LocalRef<BlockState> pending,
                                @Local ExtendedBlockStorage section) {
        if (pending.get() != null)
            ((WideSection) (Object) section).highway$store(x, y & 15, z, pending.get());
    }

    // All four terrain providers finish their byte-backed base terrain here. Anvil loads use (World, int, int).
    @Inject(method = "<init>(Lnet/minecraft/World;[BII)V", at = @At("RETURN"))
    private void highway$terrain(CallbackInfo ci) {
        Highway.generateTerrain((Chunk) (Object) this);
    }

    // Keep R196's empty-chunk and missing-section handling. Use the section's full-width read.
    @Inject(method = "getBlockID", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockLSBArray:[B", ordinal = 0))
    private void highway$readBlock(int x, int y, int z, CallbackInfoReturnable<Integer> result,
                                   @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(x & 15, y & 15, z & 15));
    }

    @Inject(method = "getBlockIDOptimized", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockLSBArray:[B"))
    private void highway$readPackedBlock(int xz, int y, CallbackInfoReturnable<Integer> result,
                                         @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(xz & 15, y & 15, (xz >>> 4) & 15));
    }

    @WrapOperation(method="setBlockIDWithMetadata", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;onBlockAdded(Lnet/minecraft/World;III)V"))
    private void highway$added(Block block, World world, int x, int y, int z, Operation<Void> original) {
        var landing = PistonMovement.landing(world, x, y, z);
        if (landing != null) world.setBlockTileEntity(x, y, z, landing);
        if (!Placement.capturing(world) && !Placement.restoring(world)) original.call(block,world,x,y,z);
    }

    @WrapOperation(method="setBlockIDWithMetadata", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;breakBlock(Lnet/minecraft/World;IIIII)V"))
    private void highway$break(Block block, World world, int x, int y, int z, int id, int meta, Operation<Void> original) {
        if (Placement.restoring(world)) world.removeBlockTileEntity(x,y,z);
        else original.call(block,world,x,y,z,id,meta);
    }

    @WrapOperation(method="setBlockIDWithMetadata", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;onBlockPreDestroy(Lnet/minecraft/World;IIII)V"))
    private void highway$destroy(Block block, World world, int x, int y, int z, int meta, Operation<Void> original) {
        if (!Placement.restoring(world)) original.call(block,world,x,y,z,meta);
    }

    // During the tile tick the restored instance may still be in World's pending list.
    @WrapOperation(method="setBlockIDWithMetadata", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/Chunk;getChunkBlockTileEntity(III)Lnet/minecraft/TileEntity;"))
    private TileEntity highway$landing(Chunk chunk, int x, int y, int z, Operation<TileEntity> original) {
        var tile = PistonMovement.landing(chunk.worldObj, chunk.xPosition * 16 + x, y, chunk.zPosition * 16 + z);
        return tile != null ? tile : original.call(chunk, x, y, z);
    }

    @WrapOperation(method={"setChunkBlockTileEntity","removeChunkBlockTileEntity"},
            at=@At(value="INVOKE", target="Lnet/minecraft/TileEntity;invalidate()V"))
    private void highway$discard(TileEntity tile, Operation<Void> original) {
        var chunk = (Chunk)(Object)this;
        boolean loaded = chunk.isChunkLoaded && !tile.isInvalid();
        original.call(tile);
        if (loaded && tile.isInvalid()) WorldChanges.removed(chunk.worldObj,tile);
    }
}
