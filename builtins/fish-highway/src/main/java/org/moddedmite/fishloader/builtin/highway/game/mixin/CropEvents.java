package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(BlockCrops.class)
public abstract class CropEvents {
    // Only the growth branch. Drought and blight use the same metadata setter.
    @Inject(method="updateTick", at=@At(value="INVOKE", target="Lnet/minecraft/BlockCrops;incrementGrowth(I)I"),
            cancellable=true)
    private void fish$grow(World world, int x, int y, int z, java.util.Random random, CallbackInfoReturnable<Boolean> ci) {
        if (EVENT_BUS.post(new CropGrowEvent.Pre(world,new BlockPos(x,y,z),
                Highway.getBlockState(world,x,y,z))).isCanceled()) ci.setReturnValue(false);
    }

    @WrapOperation(method="updateTick", at=@At(value="INVOKE", ordinal=3,
            target="Lnet/minecraft/World;setBlockMetadataWithNotify(IIIII)Z"))
    private boolean fish$grown(World world, int x, int y, int z, int metadata, int flags, Operation<Boolean> write) {
        var old = Highway.getBlockState(world,x,y,z);
        boolean changed = write.call(world,x,y,z,metadata,flags);
        if (changed) EVENT_BUS.post(new CropGrowEvent.Post(world,new BlockPos(x,y,z),old,
                Highway.getBlockState(world,x,y,z)));
        return changed;
    }
}
