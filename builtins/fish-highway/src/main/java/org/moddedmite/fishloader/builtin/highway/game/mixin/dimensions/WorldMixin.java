package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
public abstract class WorldMixin {
    @Shadow @Final public WorldProvider provider;

    @Shadow protected java.util.Set<ChunkCoordIntPair> activeChunkSet;

    // R196 schedules a fixed radius of seven even at view distance three. Avoid
    // synchronously generating the rest of that square before sending the first chunk.
    @Inject(method="setActivePlayerChunks",at=@At("RETURN"))
    private void dimensions$resident(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var world = (World)(Object)this;
        if (!world.isRemote && provider instanceof Dimensions.Provider)
            activeChunkSet.removeIf(pos -> !world.canUpdateLightByType(pos.chunkXPos<<4,pos.chunkZPos<<4));
    }

    // Let R196 maintain its separate clear-weather field for MITE gameplay.
    @Inject(method="calculateSkylightSubtracted", at=@At("RETURN"), cancellable=true)
    private void dimensions$darken(float tick, CallbackInfoReturnable<Integer> ci) {
        if (provider == null || provider.hasNoSky) return;
        var state = ((org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload.Access)this).highway$timelines();
        var env = state.get();
        var key = net.minecraft.world.attribute.EnvironmentAttributes.SKY_LIGHT_LEVEL;
        if (state.configured(key)) ci.setReturnValue((int)(15f - env.getDimensionValue(key)));
    }

    @Inject(method="doesLavaFlowQuicklyInThisWorld", at=@At("HEAD"), cancellable=true)
    private void dimensions$lava(CallbackInfoReturnable<Boolean> ci) {
        var env = ((net.neoforged.neoforge.common.extensions.ILevelExtension)this).environmentAttributes();
        var key = net.minecraft.world.attribute.EnvironmentAttributes.FAST_LAVA;
        if (env.hasLayer(key)) ci.setReturnValue(env.getDimensionValue(key));
    }

    @Inject(method="getSkyColor",at=@At("HEAD"),cancellable=true)
    private void dimensions$color(Entity viewer, float partial, CallbackInfoReturnable<Vec3> ci) {
        if (provider instanceof Dimensions.Provider custom && custom.environment().skyColor()>=0)
            ci.setReturnValue(custom.color(custom.environment().skyColor()));
    }

    @Inject(method="hasSkylight", at=@At("HEAD"), cancellable=true)
    private void dimensions$sky(CallbackInfoReturnable<Boolean> ci) {
        if (provider instanceof Dimensions.Provider) ci.setReturnValue(!provider.hasNoSky);
    }
}
