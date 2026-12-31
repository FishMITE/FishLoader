package org.moddedmite.fishloader.builtin.resource.game.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.MetadataSerializer;
import net.minecraft.ResourceLocation;
import net.minecraft.ResourcePack;
import net.minecraft.SimpleReloadableResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;
import org.moddedmite.fishloader.builtin.resource.game.ClientPackResources;
import org.moddedmite.fishloader.builtin.resource.game.ClientPacks;
import org.moddedmite.fishloader.builtin.resource.game.NativeResource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SimpleReloadableResourceManager.class)
public abstract class SimpleResourceManagerMixin implements ClientPackSource {
    @Unique private ResourceManager fishloader$view;

    @Override
    public synchronized ResourceManager fishloader$clientResources() {
        if (fishloader$view == null) fishloader$view = new MultiPackResourceManager(
                PackType.CLIENT_RESOURCES, ClientPackResources.wrap(fishloader$packs));
        return fishloader$view;
    }

    @Unique private final List<ResourcePack> fishloader$packs = new ArrayList<>();

    @Shadow @Final private MetadataSerializer rmMetadataSerializer;

    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true, require = 1)
    private void fishloader$getResource(ResourceLocation location, CallbackInfoReturnable<net.minecraft.Resource> result)
            throws IOException {
        var id = Identifier.tryBuild(location.getResourceDomain(), location.getResourcePath());
        if (id == null) return; // R196 still has mixed-case names outside the modern identifier grammar.
        var resource = fishloader$clientResources().getResourceOrThrow(id);
        result.setReturnValue(new NativeResource(resource, rmMetadataSerializer));
    }

    @Inject(method = "getAllResources", at = @At("HEAD"), cancellable = true, require = 1)
    private void fishloader$getAllResources(ResourceLocation location, CallbackInfoReturnable<List<net.minecraft.Resource>> result)
            throws IOException {
        var id = Identifier.tryBuild(location.getResourceDomain(), location.getResourcePath());
        if (id == null) return;
        var stack = fishloader$clientResources().getResourceStack(id);
        if (stack.isEmpty()) throw new FileNotFoundException(location.toString());
        var opened = new ArrayList<net.minecraft.Resource>(stack.size());
        try {
            for (var resource : stack) opened.add(new NativeResource(resource, rmMetadataSerializer));
        } catch (IOException | RuntimeException | Error failure) {
            for (var resource : opened) {
                try { resource.getInputStream().close(); }
                catch (IOException e) { failure.addSuppressed(e); }
            }
            throw failure;
        }
        result.setReturnValue(opened);
    }

    // R196 clears its argument and rebuilds just Default and MITE. Give it a private
    // list so the repository selection survives, including across nested reloads.
    @ModifyVariable(method = "reloadResources", at = @At("HEAD"), argsOnly = true, require = 1)
    private List<ResourcePack> fishloader$keepSelection(List<ResourcePack> packs,
            @Share("selection") LocalRef<List<ResourcePack>> selection) {
        selection.set(packs);
        return new ArrayList<>();
    }

    @Inject(method = "reloadResources", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/SimpleReloadableResourceManager;clearResources()V"), require = 1)
    private void fishloader$appendSelected(List<ResourcePack> packs, CallbackInfo ci,
            @Share("selection") LocalRef<List<ResourcePack>> selection) {
        var resolved = ClientPacks.resolve(packs.getFirst(), packs.size() > 1 ? packs.get(1) : null, selection.get());
        packs.clear();
        packs.addAll(resolved);
    }

    @Inject(method = "clearResources", at = @At("HEAD"), require = 1)
    private synchronized void resetPacks(CallbackInfo ci) {
        fishloader$packs.clear();
        fishloader$view = null;
    }

    @Inject(method = "reloadResourcePack", at = @At("RETURN"), require = 1)
    private synchronized void registerPacks(ResourcePack pack, CallbackInfo ci) {
        fishloader$packs.add(pack);
        fishloader$view = null;
    }
}
