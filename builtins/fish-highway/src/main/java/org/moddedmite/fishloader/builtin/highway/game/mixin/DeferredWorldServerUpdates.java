package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(WorldServer.class)
abstract class DeferredWorldServerUpdates {
    @Inject(method = "scheduleBlockUpdate", at = @At("HEAD"), cancellable = true)
    private void highway$scheduleBlockUpdate(int x, int y, int z, int id, int delay, CallbackInfo ci) {
        var world = (WorldServer)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.scheduleBlockUpdate(x,y,z,id,delay));
            ci.cancel();
        }
    }

    @Inject(method = "scheduleBlockUpdateWithPriority", at = @At("HEAD"), cancellable = true)
    private void highway$scheduleBlockUpdateWithPriority(int x, int y, int z, int id, int delay, int priority, CallbackInfo ci) {
        var world = (WorldServer)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.scheduleBlockUpdateWithPriority(x,y,z,id,delay,priority));
            ci.cancel();
        }
    }

    @Inject(method = "scheduleBlockChange", at = @At("HEAD"), cancellable = true)
    private void highway$scheduleBlockChange(int x, int y, int z, int from, int to, int meta, int delay, CallbackInfo ci) {
        var world = (WorldServer)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.scheduleBlockChange(x,y,z,from,to,meta,delay));
            ci.cancel();
        }
    }

    @Inject(method = "addBlockEvent", at = @At("HEAD"), cancellable = true)
    private void highway$addBlockEvent(int x, int y, int z, int id, int event, int data, CallbackInfo ci) {
        var world = (WorldServer)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.addBlockEvent(x,y,z,id,event,data));
            ci.cancel();
        }
    }
}
