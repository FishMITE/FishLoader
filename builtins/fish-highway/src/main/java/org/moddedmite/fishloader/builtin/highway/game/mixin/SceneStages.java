package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.*;
import net.neoforged.neoforge.client.event.RenderEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(RenderGlobal.class)
abstract class SceneStages implements TerrainFaces.Visibility {
    @Shadow private boolean occlusionEnabled;
    public boolean highway$occlusion() { return occlusionEnabled; }
    @Inject(method={"loadRenderers","setWorldAndLoadRenderers"},at=@At("HEAD"))
    private void highway$clear(CallbackInfo ci) {
        TerrainFaces.clear();
    }

    @WrapMethod(method="renderSky")
    private void highway$renderSky(float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.SKY,this,tick,()->original.call(tick));
    }

    @WrapMethod(method="renderClouds")
    private void highway$renderClouds(float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.CLOUDS,this,tick,()->original.call(tick));
    }

    @WrapMethod(method="drawSelectionBox")
    private void highway$drawSelectionBox(EntityPlayer player,RaycastCollision hit,int mode,float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.HIGHLIGHT,hit,tick,()->original.call(player,hit,mode,tick));
    }

    @WrapMethod(method="renderEntities")
    private void highway$renderEntities(Vec3 origin,ICamera camera,float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.ENTITIES,camera,tick,()->original.call(origin,camera,tick));
    }

}
