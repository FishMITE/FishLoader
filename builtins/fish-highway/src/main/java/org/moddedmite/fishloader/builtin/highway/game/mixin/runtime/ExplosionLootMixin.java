package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.World;
import net.minecraft.Block;
import net.minecraft.core.BlockPos;
import com.llamalad7.mixinextras.sugar.Local;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.BlockBreakInfo;
import net.minecraft.Explosion;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootPacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Explosion.class)
public abstract class ExplosionLootMixin {
    @WrapOperation(method="doPreExplosionA", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I"))
    private int highway$earlyDrop(Block block, BlockBreakInfo info, Operation<Integer> original) {
        var state = Highway.getBlockState(worldObj, info.x, info.y, info.z);
        var pos = new BlockPos(info.x, info.y, info.z);
        return state.canDropFromExplosion(worldObj, pos, (Explosion)(Object)this)
                ? highway$dispatchLoot(block, info, original) : 0;
    }

    @WrapOperation(method = "doExplosionB", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/Block;dropBlockAsEntityItem(Lnet/minecraft/BlockBreakInfo;)I")})
    private int highway$dispatchLoot(Block block, BlockBreakInfo info, Operation<Integer> original) {
        return org.moddedmite.fishloader.builtin.highway.game.item.WorldComponents.harvest(info.tile_entity,
                net.neoforged.neoforge.common.extensions.IBlockEntityExtension.DropCause.EXPLOSION, () -> {
                    Integer count = LootPacks.dropBlock(block,info);
                    return count == null ? LootPacks.nativeBlock(block, info, () -> original.call(block,info)) : count;
                });
    }

    @Shadow private World worldObj;

    @Redirect(method="doPreExplosionA", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getExplosionResistance(Lnet/minecraft/Explosion;)F"))
    private float highway$preResistance(Block block, Explosion explosion,
            @Local(index=20) int x, @Local(index=21) int y, @Local(index=22) int z) {
        return Highway.getBlockState(worldObj, x, y, z).getExplosionResistance(worldObj, new BlockPos(x,y,z), explosion);
    }

    @Redirect(method="doExplosionA", at=@At(value="INVOKE", target="Lnet/minecraft/Block;getExplosionResistance(Lnet/minecraft/Explosion;)F"))
    private float highway$resistance(Block block, Explosion explosion,
            @Local(index=21) int x, @Local(index=22) int y, @Local(index=23) int z) {
        return Highway.getBlockState(worldObj, x, y, z).getExplosionResistance(worldObj, new BlockPos(x,y,z), explosion);
    }

    @Redirect(method="doExplosionB", at=@At(value="INVOKE", target="Lnet/minecraft/Block;canDropFromExplosion(Lnet/minecraft/Explosion;)Z"))
    private boolean highway$canDrop(Block block, Explosion explosion, @Local BlockBreakInfo info) {
        return Highway.getBlockState(worldObj, info.x, info.y, info.z).canDropFromExplosion(
                worldObj, new BlockPos(info.x, info.y, info.z), explosion);
    }

    // The particle branch also clears the block. Only run that prediction on clients.
    @WrapOperation(method="doExplosionB", at=@At(value="INVOKE", ordinal=0, target="Lnet/minecraft/World;setBlock(IIIIII)Z"))
    private boolean highway$predict(World level, int x, int y, int z, int id, int meta, int flags, Operation<Boolean> original) {
        return level.isRemote && original.call(level, x, y, z, id, meta, flags);
    }

    @Redirect(method="doExplosionB", at=@At(value="INVOKE", ordinal=1, target="Lnet/minecraft/World;setBlock(IIIIII)Z"))
    private boolean highway$explode(World level, int x, int y, int z, int id, int meta, int flags) {
        Highway.getBlockState(level, x, y, z).onBlockExploded(level, new BlockPos(x,y,z), (Explosion)(Object)this);
        return true;
    }

    // The default extension calls the R196 callback after removal.
    @Redirect(method="doExplosionB", at=@At(value="INVOKE",
            target="Lnet/minecraft/Block;onBlockDestroyedByExplosion(Lnet/minecraft/World;IIILnet/minecraft/Explosion;)V"))
    private void highway$alreadyDispatched(Block block, World level, int x, int y, int z, Explosion explosion) {}
}
