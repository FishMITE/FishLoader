package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class HeightEntityMixin {
    @Inject(method="travelToDimension",at=@At("HEAD"),cancellable=true)
    private void highway$offlineDestination(int id, CallbackInfo ci) {
        var layout = Dimensions.layout();
        if (layout!=null && layout.offline(id).isPresent()) ci.cancel();
    }

    @Inject(method="getChunkCurrentlyInSectionIndex",at=@At("HEAD"),cancellable=true)
    private void highway$bucket(CallbackInfoReturnable<Integer> ci) {
        var entity = (Entity)(Object)this;
        var layout = ExtendedChunk.layout(entity.worldObj);
        if (layout!=null) ci.setReturnValue(ExtendedChunk.bucket(layout.physical(),
                entity instanceof EntityLivingBase living ? living.getFootPosY() : entity.posY));
    }

    // R196 compares and clamps posY separately. The client player's origin is above its feet.
    @ModifyConstant(method="moveEntity",constant=@Constant(doubleValue=255.0),require=2,allow=2)
    private double highway$upperLimit(double vanilla) {
        var entity = (Entity)(Object)this;
        var layout = ExtendedChunk.layout(entity.worldObj);
        if (layout==null) return vanilla;
        double offset = entity instanceof EntityLivingBase living ? entity.posY-living.getFootPosY() : 0;
        return layout.physical().getMaxY()+offset;
    }

    @ModifyConstant(method="moveEntity",constant=@Constant(doubleValue=-255.0),require=2,allow=2)
    private double highway$lowerLimit(double vanilla) {
        var layout = ExtendedChunk.layout(((Entity)(Object)this).worldObj);
        return layout==null ? vanilla : layout.physical().minY()+vanilla;
    }

    @ModifyConstant(method="onEntityUpdate",constant=@Constant(doubleValue=-64.0))
    private double highway$void(double vanilla) {
        var layout = ExtendedChunk.layout(((Entity)(Object)this).worldObj);
        return layout==null ? vanilla : layout.physical().minY()+vanilla;
    }
}
