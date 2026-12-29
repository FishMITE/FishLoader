package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.client.model.*;
import net.neoforged.neoforge.client.event.RenderEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(EntityRenderer.class)
abstract class SceneCamera {
    @WrapMethod(method="renderWorld")
    private void highway$renderWorld(float tick,long deadline,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.WORLD,this,tick,()->highway$world(tick,deadline,original));
    }

    @WrapMethod(method="renderHand")
    private void highway$renderHand(float tick,int pass,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.HAND,this,tick,()->original.call(tick,pass));
    }

    @WrapMethod(method="renderRainSnow")
    private void highway$renderRainSnow(float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.WEATHER,this,tick,()->original.call(tick));
    }

    @WrapMethod(method="setupFog")
    private void highway$setupFog(int mode,float tick,Operation<Void> original) {
        RenderEvent.render(RenderEvent.Stage.FOG,mode,tick,()->original.call(mode,tick));
    }


    @Unique private void highway$world(float tick,long deadline,Operation<Void> original) {
        ModelRefresh.flush(Minecraft.getMinecraft().theWorld);
        try { ScopedValue.where(ItemMeshes.TICK,tick).run(()->original.call(tick,deadline)); }
        finally {
            var pending=highway$translucent;
            highway$translucent=null;
            if (pending!=null) RenderEvent.end(pending);
        }
    }

    @Unique private RenderEvent.Context highway$translucent;

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="renderWorld",at=@At(value="INVOKE",
            target="Lnet/minecraft/RenderGlobal;sortAndRender(Lnet/minecraft/EntityLivingBase;ID)I"))
    private int highway$terrain(RenderGlobal renderer,EntityLivingBase eye,int pass,double partial,Operation<Integer> original) {
        float tick=(float)partial;
        var stage=pass==0?RenderEvent.Stage.OPAQUE:RenderEvent.Stage.TRANSLUCENT;
        var context=new RenderEvent.Context(stage,renderer,0,0,0,0,tick);
        if (pass==1) highway$translucent=null;
        if (!RenderEvent.begin(context)) return 0;
        if (pass==1) {
            highway$translucent=context;
            return original.call(renderer,eye,pass,partial);
        }
        try {
            int count=original.call(renderer,eye,pass,partial);
            TerrainFaces.draw(tick,false);
            return count;
        } finally { RenderEvent.end(context); }
    }

    // Fancy water does a depth prepass with color writes masked, then replays the lists.
    @Inject(method="renderWorld",at=@At(value="INVOKE",target="Lorg/lwjgl/opengl/GL11;glDepthMask(Z)V",ordinal=1))
    private void highway$transparent(float tick,long deadline,CallbackInfo ci) {
        if (highway$translucent==null) return;
        var context=highway$translucent;
        highway$translucent=null;
        try { TerrainFaces.draw(tick,true); }
        finally { RenderEvent.end(context); }
    }

    @Inject(method="orientCamera",at=@At("HEAD"))
    private void highway$camera(float tick,CallbackInfo ci) {
        var e=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new RenderEvent.Camera(tick));
        org.lwjgl.opengl.GL11.glRotatef(e.roll,0,0,1);
        org.lwjgl.opengl.GL11.glRotatef(e.pitch,1,0,0);
        org.lwjgl.opengl.GL11.glRotatef(e.yaw,0,1,0);
    }

    @Inject(method="getFOVModifier",at=@At("RETURN"),cancellable=true)
    private void highway$fov(float tick,boolean world,CallbackInfoReturnable<Float> ci) {
        var e=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new RenderEvent.Fov(tick,world,ci.getReturnValue()));
        ci.setReturnValue(e.degrees);
    }
}
