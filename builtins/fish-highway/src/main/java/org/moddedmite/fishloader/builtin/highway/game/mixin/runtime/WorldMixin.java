package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.block.state.StateWrite;
import org.moddedmite.fishloader.builtin.highway.game.chunk.WideSection;
import net.minecraft.ExtendedBlockStorage;
import net.minecraft.World;
import net.minecraft.Entity;
import net.minecraft.Material;
import net.minecraft.AxisAlignedBB;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import net.minecraft.Chunk;
import net.minecraft.Block;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import net.neoforged.neoforge.capabilities.CapabilityListenerHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin implements WorldBlockStateAccess, CapabilityListenerHolder.Access, TimelineReload.Access {
    @org.spongepowered.asm.mixin.Unique private TimelineReload highway$timelines;

    public TimelineReload highway$timelines() {
        if (!((Object)this instanceof net.minecraft.WorldServer world)) throw new IllegalStateException("Server timelines only");
        if (highway$timelines == null) {
            highway$timelines = new TimelineReload(world);
            if (world.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider custom
                    && custom.dimensionType() != null) {
                highway$timelines.bindDimensionType(custom.dimensionType());
            }
        }
        return highway$timelines;
    }

    @org.spongepowered.asm.mixin.Unique private CapabilityListenerHolder highway$capabilities;

    @Override public CapabilityListenerHolder highway$listeners() {
        if (highway$capabilities == null) highway$capabilities = new CapabilityListenerHolder();
        return highway$capabilities;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void highway$cleanListeners(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (highway$capabilities != null) highway$capabilities.clean();
    }

    @Override public BlockState getBlockState(BlockPos pos) {
        World world = (World) (Object) this;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        if (!world.isWithinBlockBounds(x, y, z)) return BlockState.AIR;
        var chunk = world.getChunkFromChunkCoords(x >> 4, z >> 4);
        if (chunk.isEmpty()) return BlockState.AIR;
        var section = chunk.getBlockStorageArray()[ExtendedChunk.index(chunk,y)];
        return section == null ? BlockState.AIR :
                ((WideSection) (Object) section).highway$state(x & 15, y & 15, z & 15);
    }

    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags) {
        World world = (World) (Object) this;
        if (state == null) throw new NullPointerException("state");
        int id = state.isAir() ? 0 : state.getBlock().blockID;
        return StateWrite.apply(world, pos, state, () ->
                world.setBlock(pos.getX(), pos.getY(), pos.getZ(), id, state.getMetadata(), flags));
    }

    @Inject(method = "getBlockId", cancellable = true, at = @At(value = "FIELD",
            target = "Lnet/minecraft/ExtendedBlockStorage;blockMSBArray:Lnet/minecraft/NibbleArray;", ordinal = 0))
    private void highway$readBlock(int x, int y, int z, CallbackInfoReturnable<Integer> result,
                                   @Local ExtendedBlockStorage section) {
        result.setReturnValue(section.getExtBlockID(x & 15, y & 15, z & 15));
    }

    @WrapOperation(method="setBlock(IIIIII)Z", at=@At(value="INVOKE",
            target="Lnet/minecraft/Chunk;setBlockIDWithMetadata(IIIIII)Z"))
    private boolean highway$replace(Chunk chunk, int x, int y, int z, int id, int meta, int old, Operation<Boolean> write) {
        var pos = new BlockPos((chunk.xPosition << 4) + x, y, (chunk.zPosition << 4) + z);
        var before = getBlockState(pos);
        if (!write.call(chunk, x, y, z, id, meta, old)) return false;
        highway$changed(chunk, pos, before);
        return true;
    }

    @WrapOperation(method="setBlockMetadataWithNotify", at=@At(value="INVOKE",
            target="Lnet/minecraft/Chunk;setBlockMetadata(IIII)Z"))
    private boolean highway$meta(Chunk chunk, int x, int y, int z, int meta, Operation<Boolean> write) {
        var pos = new BlockPos((chunk.xPosition << 4) + x, y, (chunk.zPosition << 4) + z);
        var before = getBlockState(pos);
        if (!write.call(chunk, x, y, z, meta)) return false;
        highway$changed(chunk, pos, before);
        return true;
    }

    @org.spongepowered.asm.mixin.Unique
    private void highway$changed(Chunk chunk, BlockPos pos, BlockState before) {
        var level = (World)(Object)this;
        var after = getBlockState(pos);
        if (before.equals(after)) return;
        if (before.hasDynamicLightEmission() || after.hasDynamicLightEmission())
            level.propagateBlocklight(pos.getX(), pos.getY(), pos.getZ(), false, chunk);
        if (!Placement.capturing(level) && !Placement.restoring(level)) after.onBlockStateChange(level, pos, before);
    }

    @Redirect(method={"computeLightValue", "computeLightValueMITE", "computeSkylightValueMITE", "computeBlocklightValueMITE"},
            at=@At(value="FIELD", target="Lnet/minecraft/Block;lightValue:[I", args="array=get"))
    private int highway$emission(int[] table, int id, @Local(index=1) int x, @Local(index=2) int y, @Local(index=3) int z) {
        if (id == 0) return 0;
        var pos = new BlockPos(x,y,z);
        return Math.clamp(getBlockState(pos).getLightEmission((World)(Object)this, pos), 0, 15);
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="setBlock(IIIIII)Z")
    private boolean highway$place(int x, int y, int z, int id, int meta, int flags, Operation<Boolean> original) {
        var world = (World)(Object)this;
        if (!Placement.capturing(world) || !world.isWithinBlockBounds(x,y,z))
            return original.call(x,y,z,id,meta,flags);
        return Placement.write(world,new BlockPos(x,y,z),flags,() -> original.call(x,y,z,id,meta,0));
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="setBlockMetadataWithNotify")
    private boolean highway$metadata(int x, int y, int z, int meta, int flags, Operation<Boolean> original) {
        var world = (World)(Object)this;
        if (!Placement.capturing(world) || !world.isWithinBlockBounds(x,y,z))
            return original.call(x,y,z,meta,flags);
        return Placement.write(world,new BlockPos(x,y,z),flags,() -> original.call(x,y,z,meta,0));
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="playSoundAtBlock(IIILjava/lang/String;FF)V")
    private void highway$blockSound(int x, int y, int z, String sound, float volume, float pitch, Operation<Void> original) {
        var world = (World)(Object)this;
        if (Placement.capturing(world)) Placement.afterCommit(world, () -> original.call(x,y,z,sound,volume,pitch));
        else if (!Placement.restoring(world)) original.call(x,y,z,sound,volume,pitch);
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="playSoundAtEntity(Lnet/minecraft/Entity;Ljava/lang/String;FF)V")
    private void highway$entitySound(net.minecraft.Entity entity, String sound, float volume, float pitch, Operation<Void> original) {
        var world = (World)(Object)this;
        if (Placement.capturing(world)) Placement.afterCommit(world, () -> original.call(entity,sound,volume,pitch));
        else if (!Placement.restoring(world)) original.call(entity,sound,volume,pitch);
    }

    @Redirect(method="getIndirectPowerLevelTo", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;isBlockNormalCube(III)Z"))
    private boolean highway$conductor(World level, int x, int y, int z, @Local(index=4) int side) {
        var pos = new BlockPos(x,y,z);
        return getBlockState(pos).shouldCheckWeakPower(level,pos,net.minecraft.EnumFace.get(side));
    }

    @Redirect(method="handleMaterialAcceleration", at=@At(value="INVOKE",
            target="Lnet/minecraft/Entity;isPushedByWater()Z"))
    private boolean highway$current(Entity entity, AxisAlignedBB bounds, Material material, Entity target) {
        if (material != Material.water && material != Material.lava) return entity.isPushedByWater();
        return ((IEntityExtension)entity).isPushedByFluid(material == Material.water ? Fluids.WATER : Fluids.LAVA);
    }

    @org.spongepowered.asm.mixin.injection.ModifyConstant(method="handleMaterialAcceleration",
            constant=@org.spongepowered.asm.mixin.injection.Constant(doubleValue=0.014D))
    private double highway$scale(double original, AxisAlignedBB bounds, Material material, Entity entity) {
        if (material != Material.water && material != Material.lava) return original;
        return ((IEntityExtension)entity).getFluidMotionScale(material == Material.water ? Fluids.WATER : Fluids.LAVA);
    }
}
