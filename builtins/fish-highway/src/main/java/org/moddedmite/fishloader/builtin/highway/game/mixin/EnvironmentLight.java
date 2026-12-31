package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import static org.lwjgl.opengl.GL11.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;
import static org.moddedmite.fishloader.builtin.highway.game.client.ClientEnvironment.*;

@Mixin(EntityRenderer.class)
abstract class EnvironmentLight {
    @ModifyExpressionValue(method="updateFogColor", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getSkyColor(Lnet/minecraft/Entity;F)Lnet/minecraft/Vec3;"))
    private Vec3 highway$sky(Vec3 original, float tick) { return color(SKY_COLOR, tick, original); }

    @ModifyExpressionValue(method="updateFogColor", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getFogColor(FLnet/minecraft/EntityLivingBase;)Lnet/minecraft/Vec3;"))
    private Vec3 highway$fog(Vec3 original, float tick) { return color(FOG_COLOR, tick, original); }

    // Only touch the normal linear air branch, leaving blindness and fluid density alone.
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="setupFog",
            slice=@Slice(from=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;isUnderworld()Z", ordinal=0)),
            at=@At(value="INVOKE", target="Lorg/lwjgl/opengl/GL11;glFogf(IF)V"), require=6)
    private void highway$distance(int parameter, float original,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> call, int mode, float tick) {
        if (parameter == GL_FOG_START && mode >= 0 && has(FOG_START_DISTANCE))
            original = value(FOG_START_DISTANCE, tick);
        var end = mode < 0 && has(SKY_FOG_END_DISTANCE) ? SKY_FOG_END_DISTANCE : FOG_END_DISTANCE;
        call.call(parameter, parameter == GL_FOG_END && has(end) ? Math.min(original, value(end, tick)) : original);
    }

    // Replace just the two exponential water-density calls (with/without water breathing).
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="setupFog", require=2,
            slice=@Slice(from=@At(value="FIELD", target="Lnet/minecraft/Material;water:Lnet/minecraft/Material;"),
                    to=@At(value="FIELD", target="Lnet/minecraft/Material;lava:Lnet/minecraft/Material;")),
            at=@At(value="INVOKE", target="Lorg/lwjgl/opengl/GL11;glFogf(IF)V"))
    private void highway$water(int parameter, float original,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> call, int mode, float tick) {
        if (!has(WATER_FOG_START_DISTANCE) && !has(WATER_FOG_END_DISTANCE)) {
            call.call(parameter, original);
            return;
        }
        glFogi(GL_FOG_MODE, GL_LINEAR);
        glFogf(GL_FOG_START, value(WATER_FOG_START_DISTANCE, tick));
        glFogf(GL_FOG_END, value(WATER_FOG_END_DISTANCE, tick));
    }

    @ModifyExpressionValue(method="updateLightmap", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getSunBrightness(F)F"))
    private float highway$light(float original, float tick) {
        return has(SKY_LIGHT_FACTOR) ? value(SKY_LIGHT_FACTOR, tick) : original;
    }
}
