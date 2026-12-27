package org.moddedmite.fishloader.builtin.highway.game.menu.mixin;

import net.minecraft.Entity;
import net.minecraft.GameSettings;
import net.minecraft.SoundManager;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.SoundOptions;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.SoundOptions.Category;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Loads {@link SoundOptions} before OpenAL initializes, applies per-category volume
 * scaling across sound effects / music / records, and updates live music & record
 * streams whenever sound options change.
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @Shadow @Final private GameSettings options;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fish$initSoundOptions(CallbackInfo ci) {
        SoundOptions.ensureLoaded(options);
    }

    @ModifyArg(
            method = "onSoundOptionsChanged",
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setVolume(Ljava/lang/String;F)V", ordinal = 1),
            index = 1
    )
    private float fish$syncRecordStreamVolume(float volume) {
        return SoundOptions.effective(Category.RECORDS);
    }

    @Inject(method = "playStreaming", at = @At("HEAD"), cancellable = true)
    private void fish$muteStreaming(String name, float x, float y, float z, CallbackInfo ci) {
        if (name != null && SoundOptions.effective(Category.RECORDS) <= 0.0F) {
            ci.cancel();
        }
    }

    @ModifyArg(
            method = "playStreaming",
            at = @At(value = "INVOKE", target = "Lpaulscode/sound/SoundSystem;setVolume(Ljava/lang/String;F)V"),
            index = 1
    )
    private float fish$scaleStreamingVolume(float volume) {
        return volume * SoundOptions.categoryFactor(Category.RECORDS);
    }

    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void fish$mutePlaySound(String name, float x, float y, float z, float volume, float pitch, CallbackInfo ci) {
        if (SoundOptions.effective(SoundOptions.classify(name)) <= 0.0F) ci.cancel();
    }

    @ModifyVariable(method = "playSound", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float fish$scalePlaySound(float volume, String name) {
        return volume * SoundOptions.categoryFactor(SoundOptions.classify(name));
    }

    @Inject(method = "playLongDistanceSound", at = @At("HEAD"), cancellable = true)
    private void fish$muteLongDistance(String name, float x, float y, float z, float volume, float pitch, CallbackInfo ci) {
        if (SoundOptions.effective(SoundOptions.classify(name)) <= 0.0F) ci.cancel();
    }

    @ModifyVariable(method = "playLongDistanceSound", at = @At("HEAD"), ordinal = 3, argsOnly = true)
    private float fish$scaleLongDistance(float volume, String name) {
        return volume * SoundOptions.categoryFactor(SoundOptions.classify(name));
    }

    @Inject(method = "playEntitySound", at = @At("HEAD"), cancellable = true)
    private void fish$muteEntitySound(String name, Entity entity, float volume, float pitch, boolean priority, CallbackInfo ci) {
        if (SoundOptions.effective(SoundOptions.classify(name)) <= 0.0F) ci.cancel();
    }

    @ModifyVariable(method = "playEntitySound", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private float fish$scaleEntitySound(float volume, String name) {
        return volume * SoundOptions.categoryFactor(SoundOptions.classify(name));
    }

    @Inject(method = "playSoundFX", at = @At("HEAD"), cancellable = true)
    private void fish$muteSoundFX(String name, float volume, float pitch, CallbackInfo ci) {
        if (SoundOptions.effective(Category.VOICE) <= 0.0F) ci.cancel();
    }

    @ModifyVariable(method = "playSoundFX", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private float fish$scaleSoundFX(float volume) {
        return volume * SoundOptions.categoryFactor(Category.VOICE);
    }
}
