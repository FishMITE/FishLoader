package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import net.minecraft.GameSettings;
import net.minecraft.KeyBinding;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameSettings.class)
public abstract class GameSettingsMixin {
    @Shadow
    public KeyBinding[] keyBindings;

    @Inject(method = "initKeybindings", at = @At("RETURN"))
    private void highway$appendKeyMappings(CallbackInfo ci) {
        var extra = RegisterKeyMappingsEvent.registered();
        if (extra.isEmpty()) return;
        var existing = new HashSet<String>();
        var merged = new ArrayList<KeyBinding>(keyBindings.length + extra.size());
        for (KeyBinding binding : keyBindings) {
            merged.add(binding);
            if (binding != null && binding.keyDescription != null) existing.add(binding.keyDescription);
        }
        boolean added = false;
        for (KeyBinding binding : extra) {
            if (existing.add(binding.keyDescription)) {
                merged.add(binding);
                added = true;
            }
        }
        if (added) {
            keyBindings = merged.toArray(KeyBinding[]::new);
            KeyBinding.resetKeyBindingArrayAndHash();
        }
    }
}
