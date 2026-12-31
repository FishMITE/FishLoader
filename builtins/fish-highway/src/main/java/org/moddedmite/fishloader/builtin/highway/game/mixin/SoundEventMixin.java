package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.sound.ClientSounds;
import org.spongepowered.asm.mixin.*;
import org.moddedmite.fishloader.builtin.highway.game.client.sound.EnvironmentAudio;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import paulscode.sound.SoundSystem;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundManager.class)
public abstract class SoundEventMixin implements EnvironmentAudio.Access {
    @Shadow private SoundSystem sndSystem;
    @Shadow private boolean loaded;
    @Unique private final EnvironmentAudio highway$audio = new EnvironmentAudio();

    @Override public void highway$audio(Minecraft mc) {
        highway$audio.tick(mc, loaded && !SoundManager.muted ? sndSystem : null);
    }

    @Inject(method="stopAllSounds", at=@At("HEAD"))
    private void highway$stopEnvironment(CallbackInfo ci) { highway$audio.reset(); }

    // Publish the new bank before the asynchronous Paulscode initializer starts.
    @Inject(method = "onResourceManagerReload", require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/SoundManager;tryToSetLibraryAndCodecs()V"))
    private void highway$reload(ResourceManager manager, CallbackInfo ci) { highway$audio.reset(); ClientSounds.reload(manager); }

    @Inject(method = "func_130080_a", at = @At("RETURN"), require = 1)
    private static void highway$preload(SoundManager manager, SoundSystem system, CallbackInfoReturnable<SoundSystem> ci) {
        if (system != null) ClientSounds.preload(system);
    }

    @WrapOperation(method = {"playSound", "playSoundFX", "playEntitySound", "playLongDistanceSound"}, require = 4,
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;newSource(ZLjava/lang/String;Ljava/net/URL;Ljava/lang/String;ZFFFIF)V", remap = false))
    private void highway$source(SoundSystem system, boolean priority, String source, java.net.URL url,
            String file, boolean loop, float x, float y, float z, int attenuation, float distance,
            Operation<Void> original, @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        var playback = selected.get();
        if (playback != null) {
            var sound = playback.sound();
            // Positional R196 sources pass 16 * max(1, volume). FX and delayed sounds disable attenuation.
            if (attenuation != 0) distance = sound.getAttenuationDistance(distance / 16.0F);
            if (sound.shouldStream()) {
                system.newStreamingSource(priority, source, url, file, loop, x, y, z, attenuation, distance);
                return;
            }
        }
        original.call(system, priority, source, url, file, loop, x, y, z, attenuation, distance);
    }

    // Scale before R196 computes positional distance and clamps the per-source volume.
    @WrapOperation(method = {"playSound", "playLongDistanceSound"}, require = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/SoundPool;getRandomSoundFromSoundPool(Ljava/lang/String;)Lnet/minecraft/SoundPoolEntry;"))
    private SoundPoolEntry highway$positioned(SoundPool pool, String name, Operation<SoundPoolEntry> original,
            @Local(argsOnly = true, ordinal = 3) LocalFloatRef volume,
            @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        return highway$resolve(pool, name, original, volume, selected);
    }

    @WrapOperation(method = {"playSoundFX", "playEntitySound"}, require = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/SoundPool;getRandomSoundFromSoundPool(Ljava/lang/String;)Lnet/minecraft/SoundPoolEntry;"))
    private SoundPoolEntry highway$other(SoundPool pool, String name, Operation<SoundPoolEntry> original,
            @Local(argsOnly = true, ordinal = 0) LocalFloatRef volume,
            @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        return highway$resolve(pool, name, original, volume, selected);
    }

    @org.spongepowered.asm.mixin.Unique
    private static SoundPoolEntry highway$resolve(SoundPool pool, String name, Operation<SoundPoolEntry> original,
            LocalFloatRef volume, LocalRef<ClientSounds.Playback> selected) {
        var sound = ClientSounds.select(name);
        if (sound == null) return original.call(pool, name);
        selected.set(sound);
        volume.set(volume.get() * sound.volume());
        return sound.entry();
    }

    @ModifyArg(method = {"playSound", "playSoundFX", "playEntitySound", "playLongDistanceSound"}, require = 4,
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setPitch(Ljava/lang/String;F)V", remap = false), index = 1)
    private float highway$pitch(float value, @Share("sound") LocalRef<ClientSounds.Playback> selected) {
        return selected.get() == null ? value : Math.clamp(value * selected.get().pitch(), 0.5F, 2.0F);
    }
}
