package org.moddedmite.fishloader.builtin.resource.game.mixin;

import java.util.function.Function;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ResourceManager;
import org.moddedmite.fishloader.builtin.resource.api.ClientPackSource;
import org.moddedmite.fishloader.builtin.resource.game.ClientPackResources;
import net.minecraft.DefaultResourcePack;
import net.minecraft.ResourcePack;
import net.minecraft.SimpleReloadableResourceManager;
import net.xiaoyu233.fml.reload.utils.LanguageLoader;
import net.xiaoyu233.fml.reload.utils.ModResourcePack;
import org.moddedmite.fishloader.builtin.resource.game.AtlasTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Mixin(SimpleReloadableResourceManager.class)
public abstract class SimpleResourceManagerMixin implements ClientPackSource, LanguageLoader.PackSource, AtlasTextures.PackSource {
    @Unique private ResourceManager fishloader$view;

    @Override
    public synchronized ResourceManager fishloader$clientResources(Function<List<PackResources>, ResourceManager> factory) {
        if (fishloader$view == null) fishloader$view = factory.apply(ClientPackResources.wrap(fishloader$packs));
        return fishloader$view;
    }

    @Shadow public abstract void reloadResourcePack(ResourcePack pack);
    @Unique private final List<ResourcePack> fishloader$packs = new ArrayList<>();

    @Unique private final Map<String, List<ResourcePack>> fishloader$atlasPacks = new HashMap<>();

    @Override
    public List<ResourcePack> fishloader$atlasPacks(String domain) {
        return fishloader$atlasPacks.computeIfAbsent(domain, key -> fishloader$packs.reversed().stream()
                .filter(pack -> pack.getResourceDomains().contains(key)).toList());
    }

    @Inject(method = "clearResources", at = @At("HEAD"), require = 1)
    private synchronized void resetPacks(CallbackInfo ci) {
        fishloader$packs.clear();
        fishloader$atlasPacks.clear();
        fishloader$view = null;
        ModResourcePack.clearVerificationIndex();
    }

    @Inject(method = "reloadResourcePack", at = @At("RETURN"), require = 1)
    private synchronized void registerPacks(ResourcePack pack, CallbackInfo ci) {
        fishloader$packs.add(pack);
        fishloader$atlasPacks.clear();
        fishloader$view = null;
        if (pack instanceof DefaultResourcePack) {
            for (var mod : ModResourcePack.discover()) reloadResourcePack(mod);
        }
    }

    @Override
    public List<ResourcePack> fishloader$getPacks() {
        return List.copyOf(fishloader$packs);
    }
}
