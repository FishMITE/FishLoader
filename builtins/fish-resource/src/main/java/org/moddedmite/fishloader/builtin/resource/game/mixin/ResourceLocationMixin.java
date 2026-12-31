package org.moddedmite.fishloader.builtin.resource.game.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourceLocation.class)
public abstract class ResourceLocationMixin {
    // MITE's verifier bypasses the manager and consults only the default and MITE packs.
    @Inject(method = "exists", at = @At("HEAD"), cancellable = true, require = 1)
    private void checkMountedPacks(CallbackInfoReturnable<Boolean> result) {
        var location = (ResourceLocation) (Object) this;
        var client = Minecraft.theMinecraft;
        if (client == null || !(client.getResourceManager() instanceof ClientPackSource source)) return;
        var id = Identifier.tryBuild(location.getResourceDomain(), location.getResourcePath());
        if (id == null) return;
        var resources = source.fishloader$clientResources();
        if (!resources.getNamespaces().isEmpty()) result.setReturnValue(resources.getResource(id).isPresent());
    }
}
