package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.Block;
import net.minecraft.BlockPistonBase;
import net.minecraft.World;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.minecraft.ITileEntityProvider;
import net.minecraft.TileEntity;
import net.minecraft.core.BlockPos;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.moddedmite.fishloader.builtin.highway.game.block.state.PistonMovement;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Retain the R196 push order, crush rules and sticky retraction events. */
@Mixin(BlockPistonBase.class)
public abstract class BlockPistonBaseStateMixin {
    @Inject(method = "canPushBlock", at = @At("HEAD"), cancellable = true)
    private static void highway$guard(int id, World world, int x, int y, int z, boolean destroy,
            CallbackInfoReturnable<Boolean> result) {
        var block = Block.blocksList[id];
        if (!(block instanceof ITileEntityProvider)) return;
        var state = Highway.getBlockState(world, x, y, z);
        result.setReturnValue(block.getBlockHardness(state.metadata()) != -1
                && state.getPistonPushReaction() == 0
                && PistonMovement.movable(state, world, new BlockPos(x,y,z)));
    }

    @Redirect(method="canPushBlock", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getMobilityFlag()I"))
    private static int highway$canPushBlock(Block block, @Local(index=1) World world,
            @Local(index=2) int x, @Local(index=3) int y, @Local(index=4) int z) {
        return Highway.getBlockState(world, x, y, z).getPistonPushReaction();
    }

    @Redirect(method="canExtend", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getMobilityFlag()I"))
    private static int highway$canExtend(Block block, @Local(index=0) World world,
            @Local(index=5) int x, @Local(index=6) int y, @Local(index=7) int z) {
        return Highway.getBlockState(world, x, y, z).getPistonPushReaction();
    }

    @Redirect(method="tryExtend", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getMobilityFlag()I"))
    private int highway$tryExtend(Block block, @Local(index=1) World world,
            @Local(index=6) int x, @Local(index=7) int y, @Local(index=8) int z) {
        return Highway.getBlockState(world, x, y, z).getPistonPushReaction();
    }

    @Redirect(method="onBlockEventReceived", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getMobilityFlag()I"))
    private int highway$onBlockEventReceived(Block block, @Local(index=1) World world,
            @Local(index=8) int x, @Local(index=9) int y, @Local(index=10) int z) {
        return Highway.getBlockState(world, x, y, z).getPistonPushReaction();
    }

    @ModifyConstant(method="canExtend", constant=@Constant(expandZeroConditions=Constant.Condition.LESS_THAN_OR_EQUAL_TO_ZERO))
    private static int highway$min(int original, World world) {
        var layout = ExtendedChunk.layout(world);
        return layout == null ? -1 : layout.physical().minY() - 1;
    }

    @ModifyConstant(method="canExtend", constant=@Constant(intValue=255))
    private static int highway$end(int original, World world) {
        var layout = ExtendedChunk.layout(world);
        return layout == null ? 256 : layout.physical().endY();
    }

    @ModifyConstant(method="tryExtend", constant=@Constant(expandZeroConditions=Constant.Condition.LESS_THAN_OR_EQUAL_TO_ZERO))
    private int highway$pushMin(int original, World world) { return highway$min(original, world); }

    @ModifyConstant(method="tryExtend", constant=@Constant(intValue=255))
    private int highway$pushEnd(int original, World world) { return highway$end(original, world); }

    @WrapOperation(method={"tryExtend","onBlockEventReceived"}, at=@At(value="INVOKE",
            target="Lnet/minecraft/BlockPistonBase;canPushBlock(ILnet/minecraft/World;IIIZ)Z"), require=2)
    private boolean highway$prepare(int id, World world, int x, int y, int z, boolean destroy,
            Operation<Boolean> original, @Share("plan") LocalRef<PistonMovement.Plan> plan) {
        if (!original.call(id, world, x, y, z, destroy)) return false;
        if (!world.isRemote && Block.blocksList[id] instanceof ITileEntityProvider) {
            if (plan.get() == null) plan.set(new PistonMovement.Plan());
            plan.get().capture(world, new BlockPos(x,y,z));
        }
        return true;
    }

    // The first tile in each method is the head/base. Only the second call transports another block.
    @Redirect(method="tryExtend", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/World;setBlockTileEntity(IIILnet/minecraft/TileEntity;)V"))
    private void highway$push(World world, int x, int y, int z, TileEntity moving,
            @Local(index=14) int sx, @Local(index=15) int sy, @Local(index=16) int sz,
            @Share("source") LocalRef<BlockPos> source, @Share("plan") LocalRef<PistonMovement.Plan> plan) {
        var pos = new BlockPos(sx, sy, sz);
        PistonMovement.install(world, x, y, z, moving, pos, plan.get());
        source.set(pos);
    }

    @Redirect(method="tryExtend", at=@At(value="INVOKE", target="Lnet/minecraft/World;setBlock(IIIIII)Z"))
    private boolean highway$replaceSource(World world, int x, int y, int z, int id, int meta, int flags,
            @Share("source") LocalRef<BlockPos> source) {
        var pos = new BlockPos(x,y,z);
        if (!pos.equals(source.get())) return world.setBlock(x,y,z,id,meta,flags);
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = Placement.restoring(world, () -> world.setBlock(x,y,z,id,meta,0));
        if (changed) Placement.publish(world,pos,old,flags);
        return changed;
    }

    @Redirect(method="onBlockEventReceived", at=@At(value="INVOKE", ordinal=1,
            target="Lnet/minecraft/World;setBlockTileEntity(IIILnet/minecraft/TileEntity;)V"))
    private void highway$pull(World world, int x, int y, int z, TileEntity moving,
            @Local(index=8) int sx, @Local(index=9) int sy, @Local(index=10) int sz,
            @Share("plan") LocalRef<PistonMovement.Plan> plan) {
        PistonMovement.install(world, x, y, z, moving, new BlockPos(sx, sy, sz), plan.get());
    }

    @Redirect(method="onBlockEventReceived", at=@At(value="INVOKE", ordinal=0,
            target="Lnet/minecraft/World;setBlockToAir(III)Z"))
    private boolean highway$clearSource(World world, int x, int y, int z) {
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = Placement.restoring(world, () -> world.setBlock(x,y,z,0,0,0));
        if (changed) Placement.publish(world,new BlockPos(x,y,z),old,3);
        return changed;
    }
}
