package org.moddedmite.fishloader.builtin.highway.game.mixin.serialization;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.GuiErrorScreen;
import net.minecraft.Minecraft;
import net.minecraft.WorldSettings;
import org.moddedmite.fishloader.builtin.highway.game.serialization.MissingRegistryEntryException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.RegistrySerializationException;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Minecraft.class)
public abstract class ClientWorldOpenMixin {
    // The client reads level.dat synchronously, before starting the integrated server thread.
    @WrapMethod(method = "launchIntegratedServer")
    private void highway$openWorld(String folder, String name, WorldSettings settings, Operation<Void> original) {
        try {
            original.call(folder, name, settings);
        } catch (RegistrySerializationException failure) {
            System.getLogger("fish-highway").log(System.Logger.Level.ERROR,
                    "Cannot open world " + folder + ": " + failure.getMessage(), failure);
            String reason = failure instanceof MissingRegistryEntryException
                    ? "Missing blocks or items. Check the log."
                    : "Invalid or unsupported save. Check the log.";
            ((Minecraft) (Object) this).displayGuiScreen(new GuiErrorScreen("Cannot open world", reason));
        }
    }
}
