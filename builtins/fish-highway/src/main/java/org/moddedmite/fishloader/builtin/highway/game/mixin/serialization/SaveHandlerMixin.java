package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.AnvilSaveHandler;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistryPreservation;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagInt;
import net.minecraft.SaveHandler;
import net.minecraft.WorldInfo;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.WorldRegistryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.File;

@Mixin(SaveHandler.class)
public abstract class SaveHandlerMixin implements HighwayResourceReload.SaveDirectory, RegistryPreservation.Access {
    @Unique private final RegistryPreservation highway$preserved = new RegistryPreservation();

    @Override public RegistryPreservation highway$preservation() { return highway$preserved; }

    @Unique private static final int HIGHWAY_ANVIL_VERSION = 19133;
    @Shadow protected abstract File getWorldDirectory();
    @Shadow public abstract WorldInfo loadWorldInfo();
    @Unique private boolean highway$verified;

    @Override public java.nio.file.Path highway$dataDirectory() { return getWorldDirectory().toPath(); }

    @Inject(method = "loadWorldInfo", at = @At("HEAD"))
    private void highway$checkWorld(CallbackInfoReturnable<WorldInfo> ci) {
        boolean firstLoad = !highway$verified;
        highway$verified = false;
        WorldRegistryValidator.requireReady();
        if (firstLoad) WorldRegistryValidator.checkDirectory(getWorldDirectory());
    }

    // Both level.dat and the backup run through this call before WorldInfo processes player data.
    @Redirect(method = "loadWorldInfo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;getCompoundTag(Ljava/lang/String;)Lnet/minecraft/NBTTagCompound;"),
            require = 2, expect = 2)
    private NBTTagCompound highway$readData(NBTTagCompound root, String key) {
        if (!"Data".equals(key)) throw new RegistrySerializationException("Unexpected world field " + key);
        var data = highway$preserved.validate(root);
        if ((Object) this instanceof AnvilSaveHandler
                && (!(data.getTag("version") instanceof NBTTagInt version) || version.data != HIGHWAY_ANVIL_VERSION)) {
            throw new RegistrySerializationException("Missing or unsupported Anvil storage version");
        }
        return data;
    }

    // Only an absent primary file may select the backup. A failed read must never signal a new world.
    @Redirect(method = "loadWorldInfo", at = @At(value = "INVOKE", target = "Ljava/lang/Exception;printStackTrace()V"),
            require = 2, expect = 2)
    private void highway$abortLoad(Exception failure) {
        if (failure instanceof RegistrySerializationException invalid) throw invalid;
        throw new RegistrySerializationException("Cannot read world metadata in " + getWorldDirectory(), failure);
    }

    @Inject(method = "loadWorldInfo", at = @At("RETURN"))
    private void highway$loaded(CallbackInfoReturnable<WorldInfo> ci) {
        highway$verified = true;
    }

    @Inject(method = {"saveWorldInfo", "saveWorldInfoWithPlayer"}, at = @At("HEAD"), require = 2, expect = 2)
    private void highway$beforeSave(CallbackInfo ci) {
        // A direct save by a mod must go through the same validation as opening the world.
        if (!highway$verified) loadWorldInfo();
    }

    @Redirect(method = {"saveWorldInfo", "saveWorldInfoWithPlayer"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;setTag(Ljava/lang/String;Lnet/minecraft/NBTBase;)V"),
            require = 2, expect = 2)
    private void highway$writeData(NBTTagCompound root, String key, NBTBase value) {
        if (!"Data".equals(key) || !(value instanceof NBTTagCompound data)) {
            throw new RegistrySerializationException("Unexpected world field " + key);
        }
        // The first integrated save goes through saveWorldInfo, before Anvil sets the storage version.
        if ((Object) this instanceof AnvilSaveHandler) data.setInteger("version", HIGHWAY_ANVIL_VERSION);
        highway$preserved.write(data);
        root.setCompoundTag(key, data);
    }
}
