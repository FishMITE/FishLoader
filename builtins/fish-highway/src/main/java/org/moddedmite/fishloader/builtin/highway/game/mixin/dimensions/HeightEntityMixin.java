package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.ExtendedChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class HeightEntityMixin {
    @Inject(method="getChunkCurrentlyInSectionIndex",at=@At("HEAD"),cancellable=true)
    private void highway$bucket(CallbackInfoReturnable<Integer> ci) {
        var entity = (Entity)(Object)this;
        var layout = ExtendedChunk.layout(entity.worldObj);
        if (layout!=null) ci.setReturnValue(ExtendedChunk.bucket(layout.physical(),
                entity instanceof EntityLivingBase living ? living.getFootPosY() : entity.posY));
    }

    @ModifyConstant(method="onEntityUpdate",constant=@Constant(doubleValue=-64.0))
    private double highway$void(double vanilla) {
        var layout = ExtendedChunk.layout(((Entity)(Object)this).worldObj);
        return layout==null ? vanilla : layout.physical().minY()+vanilla;
    }
}
