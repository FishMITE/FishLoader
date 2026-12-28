package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.*;

@Mixin(TextureMap.class)
public abstract class ModelAtlasMixin {
    @Shadow private Map<String,TextureAtlasSprite> mapRegisteredSprites;

    // Only remove entries introduced by our own prepare call, never native registrations.
    @Unique private final Map<String,TextureAtlasSprite> fish$dynamic = new HashMap<>();

    @WrapMethod(method = "loadTextureAtlas")
    private void fish$reload(ResourceManager manager, Operation<Void> original) {
        var atlas = (TextureMap)(Object)this;
        fish$dynamic.forEach(mapRegisteredSprites::remove);
        fish$dynamic.clear();
        IconRegister tracking = name -> {
            boolean owned = !mapRegisteredSprites.containsKey(name);
            var icon = atlas.registerIcon(name);
            if (owned) fish$dynamic.put(name, mapRegisteredSprites.get(name));
            return icon;
        };
        var publish = ClientModels.prepare(manager, atlas.getTextureType() == 0, tracking, atlas::getAtlasSprite);
        original.call(manager);
        publish.run();
    }
}
