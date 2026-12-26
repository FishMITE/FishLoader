package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.GuiCreateWorld;
import net.minecraft.ISaveFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GuiCreateWorld.class)
public abstract class CreateWorldFolderMixin {
    // A failed metadata preview can return null for an occupied directory.
    // MITE's canLoadWorld checks the directory itself without reading level.dat.
    @ModifyReturnValue(method = "func_73913_a", at = @At("RETURN"))
    private static String highway$skipExistingFolders(String folder, ISaveFormat saves) {
        while (saves.canLoadWorld(folder)) folder += "-";
        return folder;
    }
}
