package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import org.moddedmite.fishloader.builtin.highway.game.advancements.MiteAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class MiteAchievementMixin {
    @Inject(method = "onUpdate", at = @At("RETURN"))
    private void highway$tick(CallbackInfo ci) {
        var player = (ServerPlayer)(Object)this;
        CriteriaTriggers.TICK.trigger(player);
        if (player.ticksExisted % 20 == 0) CriteriaTriggers.LOCATION.trigger(player);
    }

    @Inject(method = "tryToSleepInBedAt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ServerPlayer;getIntoBed(IIII)V", shift = At.Shift.AFTER))
    private void highway$bed(int x, int y, int z, CallbackInfo ci) {
        CriteriaTriggers.SLEPT_IN_BED.trigger((ServerPlayer)(Object)this);
    }

    @Inject(method = "mountEntity", at = @At("RETURN"))
    private void highway$mounted(Entity target, CallbackInfo ci) {
        var player = (ServerPlayer)(Object)this;
        if (target != null && player.ridingEntity == target) CriteriaTriggers.START_RIDING_TRIGGER.trigger(player);
    }

    @Inject(method = {"addStat", "addStatForThisWorldOnly"}, at = @At("HEAD"), cancellable = true)
    private void highway$action(StatBase stat, int amount, CallbackInfo ci) {
        if (!(stat instanceof Achievement)) return;
        var id = MiteAdvancements.id(stat);
        if (id == null) return;
        ci.cancel();
        if (amount > 0) MiteAdvancements.action((ServerPlayer)(Object)this, id);
    }
}
