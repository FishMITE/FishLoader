package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(WorldServer.class)
public abstract class LevelEvents {
    @Inject(method="tick", at=@At("HEAD"))
    private void fish$pre(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Pre((World)(Object)this));
    }

    @Inject(method="tick", at=@At("RETURN"))
    private void fish$post(CallbackInfo ci) {
        EVENT_BUS.post(new LevelTickEvent.Post((World)(Object)this));
    }

    @Inject(method="saveAllChunks", at=@At(value="INVOKE", target="Lnet/minecraft/WorldServer;saveLevel()V"))
    private void fish$save(CallbackInfo ci) {
        EVENT_BUS.post(new LevelEvent.Save((World)(Object)this));
    }

    @Inject(method="newExplosion", at=@At(value="INVOKE", target="Lnet/minecraft/Explosion;doExplosionA()V"),
            cancellable=true)
    private void fish$explode(CallbackInfoReturnable<Explosion> ci, @Local Explosion explosion) {
        if (EVENT_BUS.post(new ExplosionEvent.Start((World)(Object)this,explosion)).isCanceled())
            ci.setReturnValue(explosion);
    }
}
