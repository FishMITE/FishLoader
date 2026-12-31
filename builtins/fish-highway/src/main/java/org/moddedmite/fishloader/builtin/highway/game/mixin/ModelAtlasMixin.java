package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.client.particle.ClientParticles;
import net.minecraft.data.AtlasIds;
import org.moddedmite.fishloader.builtin.highway.game.client.model.AtlasSprites;
import org.moddedmite.fishloader.builtin.highway.game.client.ClientResources;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.injection.At;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.*;

@Mixin(TextureMap.class)
public abstract class ModelAtlasMixin extends AbstractTexture {
    @Shadow @Final private Map<String,TextureAtlasSprite> mapUploadedSprites;
    @Shadow @Final private List<TextureAtlasSprite> listAnimatedSprites;
    @Shadow @Final private TextureAtlasSprite missingImage;
    @Shadow private Map<String,TextureAtlasSprite> mapRegisteredSprites;

    // Only remove entries introduced by our own prepare call, never native registrations.
    @Unique private final Map<String,TextureAtlasSprite> fish$dynamic = new HashMap<>();

    @WrapMethod(method = "loadTextureAtlas")
    private void fish$reload(ResourceManager manager, Operation<Void> original) {
        if (mapUploadedSprites.isEmpty()) {
            fish$stitch(manager,original);
            return;
        }
        var registered=new HashMap<>(mapRegisteredSprites);
        var uploaded=new HashMap<>(mapUploadedSprites);
        var animated=new ArrayList<>(listAnimatedSprites);
        var dynamic=new HashMap<>(fish$dynamic);
        var restore=ClientModels.checkpoint();
        var restoreParticles = ClientParticles.RESOURCES.checkpoint();
        var sprites=new HashSet<>(registered.values());
        sprites.addAll(uploaded.values());
        sprites.add(missingImage);
        var undo=sprites.stream().map(s -> ((ClientModels.SpriteState)s).highway$checkpoint()).toList();
        int previous=glTextureId;
        glTextureId=-1;
        try {
            fish$stitch(manager,original);
        } catch (RuntimeException | Error failure) {
            int failed=glTextureId;
            glTextureId=previous;
            mapRegisteredSprites.clear();
            mapRegisteredSprites.putAll(registered);
            mapUploadedSprites.clear();
            mapUploadedSprites.putAll(uploaded);
            listAnimatedSprites.clear();
            listAnimatedSprites.addAll(animated);
            fish$dynamic.clear();
            fish$dynamic.putAll(dynamic);
            undo.forEach(Runnable::run);
            restore.run();
            restoreParticles.run();
            if (failed>0) org.lwjgl.opengl.GL11.glDeleteTextures(failed);
            throw failure;
        }
        if (previous>0) org.lwjgl.opengl.GL11.glDeleteTextures(previous);
    }

    @Unique private AtlasSprites fish$prepared;

    @WrapOperation(method = "loadTextureAtlas", at = @At(value = "INVOKE", target = "Lnet/minecraft/Stitcher;doStitch()V"), require = 1)
    private void fish$addSprites(Stitcher stitcher, Operation<Void> original) {
        fish$prepared.sprites().forEach(stitcher::addSprite);
        original.call(stitcher);
    }

    @Unique private void fish$stitch(ResourceManager manager,Operation<Void> original) {
        var atlas = (TextureMap)(Object)this;
        fish$dynamic.forEach(mapRegisteredSprites::remove);
        fish$dynamic.clear();
        boolean blocks = atlas.getTextureType() == 0;
        var resources = ClientResources.of(manager);
        var prepared = new AtlasSprites(resources, blocks, mapRegisteredSprites.keySet());
        Runnable bind = blocks ? ClientParticles.RESOURCES.prepare(resources,
                id -> atlas.getAtlasSprite(AtlasSprites.physicalName(AtlasIds.PARTICLES, id)), missingImage) : () -> {};
        IconRegister tracking = name -> {
            if (!mapRegisteredSprites.containsKey(name) && prepared.managed(name)) {
                var sprite = prepared.get(name);
                return sprite == null ? missingImage : sprite;
            }
            boolean owned = !mapRegisteredSprites.containsKey(name);
            var icon = atlas.registerIcon(name);
            if (owned) fish$dynamic.put(name, mapRegisteredSprites.get(name));
            return icon;
        };
        var publish = ClientModels.prepare(manager, blocks, tracking, atlas::getAtlasSprite);
        fish$prepared = prepared;
        try {
            original.call(manager);
        } finally {
            fish$prepared = null;
        }
        bind.run();
        publish.run();
    }
}
