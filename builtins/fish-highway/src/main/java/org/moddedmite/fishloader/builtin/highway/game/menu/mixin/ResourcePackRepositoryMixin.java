package org.moddedmite.fishloader.builtin.highway.game.menu.mixin;

import net.minecraft.ResourcePackRepository;
import org.moddedmite.fishloader.builtin.highway.game.menu.ui.ResourcePackStore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restores ordered multi-pack selections from {@code config/fish-resourcepacks.json}
 * when {@link ResourcePackRepository} initializes on client startup.
 */
@Mixin(ResourcePackRepository.class)
public abstract class ResourcePackRepositoryMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void fish$restoreResourcePacks(CallbackInfo ci) {
        ResourcePackStore.restore((ResourcePackRepository) (Object) this);
    }
}
