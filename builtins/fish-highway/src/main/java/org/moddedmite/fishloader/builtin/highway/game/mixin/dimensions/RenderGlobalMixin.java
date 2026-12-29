package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.moddedmite.fishloader.builtin.highway.game.client.renderer.RenderSections;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RenderGlobal.class)
public abstract class RenderGlobalMixin {
    @Shadow private WorldClient theWorld;
    @Shadow public WorldRenderer[] worldRenderers;
    @Shadow private WorldRenderer[] sortedWorldRenderers;
    @Shadow private java.util.List worldRenderersToUpdate;
    @Shadow public java.util.List tileEntities;
    @Shadow private java.util.List glRenderLists;
    @Shadow private int worldRenderersCheckIndex;
    @Shadow int frustumCheckOffset;
    @Shadow public abstract void clearPartialBlockDamage();
    @Unique private RenderSections highway$sections;

    @Inject(method="setWorldAndLoadRenderers",at=@At("HEAD"))
    private void highway$detach(WorldClient next,CallbackInfo ci) {
        if (theWorld==next || (highway$sections==null && ExtendedChunk.layout(next)==null)) return;
        clearPartialBlockDamage();
        glRenderLists.clear();
        worldRenderersCheckIndex = frustumCheckOffset = 0;
        // R196 loadRenderers replaces the arrays and queues only for a non-null target.
        if (next==null) {
            if (worldRenderers!=null) for (var renderer : worldRenderers) renderer.stopRendering();
            worldRenderers = sortedWorldRenderers = null;
            worldRenderersToUpdate.clear();
            tileEntities.clear();
            highway$sections = null;
        }
    }

    @Inject(method="loadRenderers",at=@At("HEAD"))
    private void highway$reset(CallbackInfo ci) {
        var layout = ExtendedChunk.layout(theWorld);
        highway$sections = layout==null ? null : new RenderSections(layout.physical());
    }

    // R196 reserves 34 * 34 * 32 display list groups and occlusion queries.
    @ModifyConstant(method="loadRenderers",constant=@Constant(intValue=16,ordinal=1))
    private int highway$count(int original) {
        return highway$sections==null ? original : highway$sections.range().getSectionsCount();
    }

    @ModifyArg(method="loadRenderers",at=@At(value="INVOKE",
            target="Lnet/minecraft/WorldRenderer;<init>(Lnet/minecraft/World;Ljava/util/List;IIII)V"),index=3)
    private int highway$initial(int y) {
        return highway$sections==null ? y : highway$sections.origin(y);
    }

    @ModifyVariable(method="markRenderersForNewPosition",at=@At("STORE"),index=13)
    private int highway$position(int y) {
        return highway$sections==null ? y : highway$sections.origin(y);
    }

    @ModifyVariable(method="markBlocksForUpdate",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int highway$first(int y) {
        return highway$sections==null ? y : highway$sections.first(y);
    }

    @ModifyVariable(method="markBlocksForUpdate",at=@At("HEAD"),argsOnly=true,ordinal=4)
    private int highway$last(int y) {
        return highway$sections==null ? y : highway$sections.last(y);
    }

    @Redirect(method="renderSky", at=@At(value="FIELD",
            target="Lnet/minecraft/WorldProvider;dimensionId:I", ordinal=0))
    private int highway$endSkybox(WorldProvider provider) {
        return provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider custom
                && custom.environment().endSky() ? 1 : provider.dimensionId;
    }
}
