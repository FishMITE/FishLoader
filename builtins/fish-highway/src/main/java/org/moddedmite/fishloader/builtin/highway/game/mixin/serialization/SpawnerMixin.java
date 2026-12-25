package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import net.minecraft.MobSpawnerBaseLogic;
import net.minecraft.NBTTagCompound;
import org.moddedmite.fishloader.builtin.highway.game.serialization.SpawnSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MobSpawnerBaseLogic.class)
public abstract class SpawnerMixin {
    @ModifyVariable(method = "setMobID", at = @At("HEAD"), argsOnly = true)
    private String highway$resolveName(String name) {
        return SpawnSerialization.spawnerName(name);
    }

    @ModifyVariable(method = "readFromNBT", at = @At("HEAD"), argsOnly = true)
    private NBTTagCompound highway$readSpawnTypes(NBTTagCompound input) {
        return SpawnSerialization.readSpawner(input);
    }

    @Inject(method = "writeToNBT", at = @At("RETURN"))
    private void highway$writeSpawnTypes(NBTTagCompound output, CallbackInfo ci) {
        SpawnSerialization.writeSpawner(output);
    }
}
