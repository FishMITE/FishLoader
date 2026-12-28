package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundManager.class)
public abstract class SoundEventMixin {
    @Inject(method = "onResourceManagerReload", at = @At("RETURN"))
    private void highway$reload(ResourceManager manager, CallbackInfo ci) { ClientSounds.reload(manager); }

    @WrapOperation(method = {"playSound", "playSoundFX", "playEntitySound", "playLongDistanceSound"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/SoundPool;getRandomSoundFromSoundPool(Ljava/lang/String;)Lnet/minecraft/SoundPoolEntry;"))
    private SoundPoolEntry highway$resolve(SoundPool pool, String name, Operation<SoundPoolEntry> original,
            @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        var sound = ClientSounds.select(name);
        selected.set(sound);
        return sound == null ? original.call(pool, name) : sound.entry();
    }

    @ModifyArg(method = {"playSound", "playSoundFX", "playEntitySound", "playLongDistanceSound"},
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setPitch(Ljava/lang/String;F)V", remap = false), index = 1)
    private float highway$pitch(float value, @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        return selected.get() == null ? value : value * selected.get().pitch();
    }

    @ModifyArg(method = {"playSound", "playSoundFX", "playEntitySound", "playLongDistanceSound"},
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setVolume(Ljava/lang/String;F)V", remap = false), index = 1)
    private float highway$volume(float value, @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        return selected.get() == null ? value : value * selected.get().volume();
    }
}
