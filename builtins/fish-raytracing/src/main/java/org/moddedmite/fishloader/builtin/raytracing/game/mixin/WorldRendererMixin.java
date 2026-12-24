package org.moddedmite.fishloader.builtin.raytracing.game.mixin;

import net.minecraft.WorldRenderer;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.raytracing.game.RayTracingSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Shadow private int glRenderList;
    @Shadow private int posX;
    @Shadow private int posY;
    @Shadow private int posZ;
    @Shadow public boolean[] skipRenderPass;

    // R196 Tessellator subtracts the section origin. Publish before the first
    // replay releases the vertex snapshot, including off-camera sections.
    @Inject(method = "updateRenderer()V", at = @At("RETURN"), expect = 1)
    private void fish$publish(CallbackInfo ci) {
        if (RayTracingSession.RTX) {
            for (int pass = 0; pass < 2; pass++)
                Display.rtxSection(glRenderList + pass, posX, posY, posZ, skipRenderPass[pass], pass == 1);
        }
    }

    @Inject(method = "setDontDraw()V", at = @At("HEAD"), expect = 1)
    private void fish$remove(CallbackInfo ci) {
        if (RayTracingSession.RTX) {
            Display.rtxSection(glRenderList, 0, 0, 0, true, false);
            Display.rtxSection(glRenderList + 1, 0, 0, 0, true, true);
        }
    }
}
