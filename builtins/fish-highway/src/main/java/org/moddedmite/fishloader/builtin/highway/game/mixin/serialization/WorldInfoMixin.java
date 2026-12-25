package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.WorldInfoShared;
import net.minecraft.WorldSettings;
import net.xiaoyu233.fml.util.Constants;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.StatSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;

/** Preserve the legacy fml_version field separately from the Highway world format. */
@Mixin(WorldInfoShared.class)
public class WorldInfoMixin {
    public int fmlSaveVersion;

    @Redirect(method = "<init>(Lnet/minecraft/NBTTagCompound;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;getTagList(Ljava/lang/String;)Lnet/minecraft/NBTTagList;"))
    private NBTTagList highway$checkAchievements(NBTTagCompound data, String key) {
        if (!(data.getTag(key) instanceof NBTTagList list)) {
            throw new RegistrySerializationException("Invalid world achievements");
        }
        var seen = new HashSet<Integer>();
        for (int i = 0; i < list.tagCount(); i++) {
            if (!(list.tagAt(i) instanceof NBTTagCompound entry) || !seen.add(StatSerialization.achievementId(entry))) {
                throw new RegistrySerializationException("Invalid or duplicate world achievement at " + i);
            }
        }
        return list;
    }

    @Inject(method = "<init>(Lnet/minecraft/NBTTagCompound;)V", at = @At("RETURN"))
    private void highway$readLegacyVersion(NBTTagCompound compound, CallbackInfo ci) {
        fmlSaveVersion = compound.hasKey("fml_version") ? compound.getInteger("fml_version") : Constants.FML_SAVE_VERSION;
    }

    @Inject(method = "<init>(Lnet/minecraft/WorldSettings;Ljava/lang/String;)V", at = @At("RETURN"))
    private void highway$defaultLegacyVersion(WorldSettings settings, String name, CallbackInfo ci) {
        fmlSaveVersion = Constants.FML_SAVE_VERSION;
    }

    @Inject(method = "updateTagCompound", at = @At("RETURN"))
    private void highway$writeLegacyVersion(NBTTagCompound data, NBTTagCompound player, CallbackInfo ci) {
        data.setInteger("fml_version", fmlSaveVersion);
    }
}
