package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import net.minecraft.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.ToolUseResult;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public abstract class PlaceEvents {
    @WrapMethod(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z")
    private boolean fish$place(World world, int x, int y, int z, EnumFace face, int meta, Entity actor,
                               boolean check, boolean replace, boolean test, Operation<Boolean> original) {
        if (test || world.isRemote || actor == null)
            return original.call(world,x,y,z,face,meta,actor,check,replace,test);
        return Placement.use(world,actor,face,() -> {
            if (!original.call(world,x,y,z,face,meta,actor,check,replace,false)) return ToolUseResult.PASS;
            Placement.afterCommit(world, () -> net.minecraft.world.level.gameevent.GameEvent.BLOCK_PLACE.emit(
                    world,new BlockPos(x,y,z),actor,Highway.getBlockState(world,x,y,z)));
            return ToolUseResult.SUCCESS;
        }) == ToolUseResult.SUCCESS;
    }

    @WrapOperation(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/Block;makeSoundWhenPlaced(Lnet/minecraft/World;IIII)V"))
    private void fish$sound(Block block, World world, int x, int y, int z, int meta, Operation<Void> original) {
        Placement.afterCommit(world, () -> original.call(block,world,x,y,z,meta));
    }

    @WrapOperation(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/World;blockFX(Lnet/minecraft/EnumBlockFX;IIILnet/minecraft/SignalData;)V"))
    private void fish$fx(World world, EnumBlockFX fx, int x, int y, int z, SignalData data, Operation<Void> original) {
        Placement.afterCommit(world, () -> original.call(world,fx,x,y,z,data));
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(
            method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/MinecraftServer;getBuildLimit()I"))
    private int highway$limit(int original,World world) {
        var layout = org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.layout(world);
        // R196 subtracts one before the exclusive comparison.
        return layout==null ? original : layout.physical().endY()+1;
    }

    @WrapMethod(method="tryPlaceFromHeldItem(IIILnet/minecraft/EnumFace;Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;FFFZZZ)Z")
    private boolean fish$fromHand(int x, int y, int z, EnumFace face, ItemStack stack, EntityPlayer player,
                                  float dx, float dy, float dz, boolean check, boolean replace, boolean test,
                                  Operation<Boolean> original) {
        if (test || player.worldObj.isRemote) return original.call(x,y,z,face,stack,player,dx,dy,dz,check,replace,test);
        return Placement.use(player.worldObj,player,face,() ->
                original.call(x,y,z,face,stack,player,dx,dy,dz,check,replace,false)
                        ? ToolUseResult.SUCCESS : ToolUseResult.PASS) == ToolUseResult.SUCCESS;
    }
}
