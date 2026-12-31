package org.moddedmite.fishloader.builtin.highway.game.mixin;

import org.moddedmite.fishloader.builtin.highway.game.block.state.BlockOverrides;
import net.minecraft.*;
import net.minecraft.world.level.pathfinder.PathType;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.core.BlockPos;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(PathFinder.class)
abstract class PathClearance {
    @Unique
    private static int clearance(PathType type, boolean avoidWater) {
        return switch (type) {
            case WATER -> avoidWater ? -1 : 2;
            case LAVA -> -2;
            case FENCE -> -3;
            case DROP_DOWN -> -4;
            case DAMAGING -> 3;
            default -> type.getMalus() < 0 ? 0 : 1;
        };
    }

    @Inject(method="func_82565_a", at=@At(value="INVOKE_ASSIGN",
            target="Lnet/minecraft/World;getBlockId(III)I"), cancellable=true)
    private static void highway$clearance(Entity entity, int x, int y, int z, PathPoint size,
            boolean avoidWater, boolean move, boolean doors, CallbackInfoReturnable<Integer> result,
            @Local(index=9) int bx, @Local(index=10) int by, @Local(index=11) int bz,
            @Local(index=12) LocalIntRef id, @Local(index=8) LocalBooleanRef water) {
        if (id.get() <= 0 || !BlockOverrides.of(Block.blocksList[id.get()]).path()) return;
        var world = entity.worldObj;
        var type = Highway.getBlockState(world,bx,by,bz).getBlockPathType(world,new BlockPos(bx,by,bz),entity);
        if (type == null) return;
        int code = clearance(type, avoidWater);
        if (code != 1 && code != 2) result.setReturnValue(code);
        else {
            if (code == 2) water.set(true);
            id.set(0);
        }
    }

    @Inject(method="func_82565_a", at=@At("TAIL"), cancellable=true)
    private static void highway$neighbors(Entity entity, int x, int y, int z, PathPoint size,
            boolean avoidWater, boolean move, boolean doors, CallbackInfoReturnable<Integer> result) {
        var world = entity.worldObj;
        if (!org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates.hasAdjacentPaths()) return;
        var original = result.getReturnValueI() == 2 ? PathType.WATER : PathType.OPEN;
        // Only the perimeter can affect a clear volume. Never load chunks to evaluate a neighbor.
        for (int dx=-1; dx<=size.xCoord; dx++) for (int dz=-1; dz<=size.zCoord; dz++) {
            if (dx>=0 && dx<size.xCoord && dz>=0 && dz<size.zCoord) continue;
            int bx=x+dx, bz=z+dz;
            if (!world.blockExists(bx,y,bz)) continue;
            for (int by=y; by<y+size.yCoord; by++) {
                var block = world.getBlock(bx,by,bz);
                if (block == null || !BlockOverrides.of(block).adjacent()) continue;
                var type = Highway.getBlockState(world,bx,by,bz)
                        .getAdjacentBlockPathType(world,new BlockPos(bx,by,bz),entity,original);
                if (type != null && type != original) {
                    result.setReturnValue(clearance(type, avoidWater));
                    return;
                }
            }
        }
    }
}
