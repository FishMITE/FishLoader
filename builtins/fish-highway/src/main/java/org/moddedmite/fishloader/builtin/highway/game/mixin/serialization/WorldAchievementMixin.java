package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.WorldAchievement;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WorldAchievement.class)
public abstract class WorldAchievementMixin {
    @Redirect(method = "<init>(Lnet/minecraft/NBTTagCompound;)V", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;getInteger(Ljava/lang/String;)I"))
    private static int highway$readAchievement(NBTTagCompound tag, String key) {
        return StatSerialization.achievementId(tag);
    }

    @Redirect(method = "getAsNBTTagCompound", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/NBTTagCompound;setInteger(Ljava/lang/String;I)V"))
    private void highway$writeAchievement(NBTTagCompound tag, String key, int id) {
        tag.setString(key, StatSerialization.achievementName(id));
    }
}
