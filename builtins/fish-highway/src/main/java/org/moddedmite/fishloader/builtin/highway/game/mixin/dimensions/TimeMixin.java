package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(WorldInfoShared.class)
public abstract class TimeMixin {
    @Unique private int dimensions$clientId;
    @Unique private String dimensions$clientKey;
    @Unique private NBTTagCompound dimensions$times;

    @Inject(method="<init>(Lnet/minecraft/NBTTagCompound;)V",at=@At("RETURN"))
    private void dimensions$read(NBTTagCompound tag, CallbackInfo ci) {
        if (tag.hasKey("fish:dimension_times")) dimensions$times = tag.getCompoundTag("fish:dimension_times");
    }

    @Inject(method="updateTagCompound",at=@At("RETURN"))
    private void dimensions$write(NBTTagCompound tag, NBTTagCompound player, CallbackInfo ci) {
        if (dimensions$times != null) tag.setCompoundTag("fish:dimension_times",dimensions$times);
    }

    @Inject(method="getTotalWorldTime",at=@At("HEAD"),cancellable=true)
    private void dimensions$get(int id, CallbackInfoReturnable<Long> ci) {
        var layout = Dimensions.layout();
        String key = dimensions$clientKey != null && dimensions$clientId == id ? dimensions$clientKey
                : layout == null || !layout.keys().containsKey(id) ? null : layout.keys().get(id).toString();
        if (key != null)
            ci.setReturnValue(dimensions$times == null ? 0L : dimensions$times.getLong(key));
    }

    @Inject(method="setTotalWorldTime",at=@At("HEAD"),cancellable=true)
    private void dimensions$set(World world, long time, CallbackInfo ci) {
        if (!(world.provider instanceof Dimensions.Provider provider)) return;
        if (world.isRemote) {
            dimensions$clientId = world.getDimensionId();
            dimensions$clientKey = provider.key.toString();
        }
        if (dimensions$times == null) dimensions$times = new NBTTagCompound();
        dimensions$times.setLong(provider.key.toString(),time);
        world.updateTickFlags();
        ci.cancel();
    }
}
