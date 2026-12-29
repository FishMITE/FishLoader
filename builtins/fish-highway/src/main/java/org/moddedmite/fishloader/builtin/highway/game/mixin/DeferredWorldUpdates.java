package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import org.moddedmite.fishloader.builtin.highway.game.events.WorldChanges;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(World.class)
abstract class DeferredWorldUpdates {
    @Inject(method = "notifyBlockChange", at = @At("HEAD"), cancellable = true)
    private void highway$notifyBlockChange(int x, int y, int z, int id, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.notifyBlockChange(x,y,z,id));
            ci.cancel();
        }
    }

    @Inject(method = "notifyBlockOfNeighborChange", at = @At("HEAD"), cancellable = true)
    private void highway$notifyBlockOfNeighborChange(int x, int y, int z, int id, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.notifyBlockOfNeighborChange(x,y,z,id));
            ci.cancel();
        }
    }

    @Inject(method = "func_96440_m", at = @At("HEAD"), cancellable = true)
    private void highway$func_96440_m(int x, int y, int z, int id, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.func_96440_m(x,y,z,id));
            ci.cancel();
        }
    }

    @Inject(method = "markBlockForUpdate", at = @At("HEAD"), cancellable = true)
    private void highway$markBlockForUpdate(int x, int y, int z, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.markBlockForUpdate(x,y,z));
            ci.cancel();
        }
    }

    @Inject(method = "playAuxSFXAtEntity", at = @At("HEAD"), cancellable = true)
    private void highway$playAuxSFXAtEntity(EntityPlayer player, int effect, int x, int y, int z, int data, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.playAuxSFXAtEntity(player,effect,x,y,z,data));
            ci.cancel();
        }
    }

    @Inject(method = "blockFX(Lnet/minecraft/EnumBlockFX;IIILnet/minecraft/SignalData;)V", at = @At("HEAD"), cancellable = true)
    private void highway$blockFX(EnumBlockFX fx, int x, int y, int z, SignalData data, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.blockFX(fx,x,y,z,data));
            ci.cancel();
        }
    }

    @Inject(method = "playSoundToNearExcept", at = @At("HEAD"), cancellable = true)
    private void highway$playSoundToNearExcept(EntityPlayer player, String sound, float volume, float pitch, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.playSoundToNearExcept(player,sound,volume,pitch));
            ci.cancel();
        }
    }

    @Inject(method = "setBlockTileEntity", at = @At("HEAD"))
    private void highway$setBlockTileEntity(int x, int y, int z, TileEntity tile, CallbackInfo ci) {
        WorldChanges.beforeTileChange((World)(Object)this,x,y,z);
    }

    @Inject(method = "removeBlockTileEntity", at = @At("HEAD"))
    private void highway$removeBlockTileEntity(int x, int y, int z, CallbackInfo ci) {
        WorldChanges.beforeTileChange((World)(Object)this,x,y,z);
    }

    @Inject(method = "playSoundEffect(DDDLjava/lang/String;FF)V", at = @At("HEAD"), cancellable = true)
    private void highway$sound(double x, double y, double z, String sound, float volume, float pitch, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.playSoundEffect(x,y,z,sound,volume,pitch));
            ci.cancel();
        }
    }
}
