package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.ClientModels;
import org.spongepowered.asm.mixin.*;

@Mixin(TextureAtlasSprite.class)
abstract class SpriteCheckpoint implements ClientModels.SpriteState {
    @Shadow protected List<int[]> framesTextureData;
    @Shadow private AnimationMetadataSection animationMetadata;
    @Shadow protected int frameCounter;
    @Shadow protected int tickCounter;

    public void highway$animation(AnimationMetadataSection animation) {
        animationMetadata = animation;
    }

    public Runnable highway$checkpoint() {
        var sprite=(TextureAtlasSprite)(Object)this;
        var bounds=new ClientModels.SpriteCopy(sprite);
        var frames=new ArrayList<>(framesTextureData);
        var animation=animationMetadata;
        int frame=frameCounter, tick=tickCounter;
        return () -> {
            sprite.copyFrom(bounds);
            framesTextureData=frames;
            animationMetadata=animation;
            frameCounter=frame;
            tickCounter=tick;
        };
    }
}
