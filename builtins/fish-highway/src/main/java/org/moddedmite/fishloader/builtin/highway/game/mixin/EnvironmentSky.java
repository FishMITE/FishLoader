package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;
import static org.moddedmite.fishloader.builtin.highway.game.client.ClientEnvironment.*;

@Mixin(RenderGlobal.class)
abstract class EnvironmentSky {
    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getSkyColor(Lnet/minecraft/Entity;F)Lnet/minecraft/Vec3;"))
    private Vec3 highway$sky(Vec3 original, float tick) { return color(SKY_COLOR, tick, original); }

    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldProvider;calcSunriseSunsetColors(FF)[F"))
    private float[] highway$dawn(float[] original, float tick) {
        if (!has(SUNRISE_SUNSET_COLOR)) return original;
        var c = value(SUNRISE_SUNSET_COLOR, tick);
        return c.w() == 0 ? null : new float[]{c.x(), c.y(), c.z(), c.w()};
    }

    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getCelestialAngle(F)F"))
    private float highway$sun(float original, float tick) {
        return has(SUN_ANGLE) ? value(SUN_ANGLE, tick) / 360 : original;
    }

    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getCelestialAngleRadians(F)F"))
    private float highway$radians(float original, float tick) {
        return has(SUN_ANGLE) ? (float)Math.toRadians(value(SUN_ANGLE, tick)) : original;
    }

    @Inject(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;isBloodMoon(Z)Z", ordinal=0))
    private void highway$moon(float tick, CallbackInfo ci) {
        if (has(MOON_ANGLE)) org.lwjgl.opengl.GL11.glRotatef(value(MOON_ANGLE, tick) - 180 - highway$sunDegrees(tick), 1, 0, 0);
    }

    @org.spongepowered.asm.mixin.Unique
    private float highway$sunDegrees(float tick) {
        return has(SUN_ANGLE) ? value(SUN_ANGLE, tick) : Minecraft.getMinecraft().theWorld.getCelestialAngle(tick) * 360;
    }

    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getMoonPhase()I"))
    private int highway$phase(int original, float tick) {
        return has(MOON_PHASE) ? value(MOON_PHASE, tick).index() : original;
    }

    @ModifyExpressionValue(method="renderSky", at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getStarBrightness(F)F"))
    private float highway$stars(float original, float tick) {
        if (has(STAR_ANGLE) || has(MOON_ANGLE)) {
            float from = has(MOON_ANGLE) ? value(MOON_ANGLE, tick) - 180 : highway$sunDegrees(tick);
            float to = has(STAR_ANGLE) ? value(STAR_ANGLE, tick) : highway$sunDegrees(tick);
            org.lwjgl.opengl.GL11.glRotatef(to - from, 1, 0, 0);
        }
        return has(STAR_BRIGHTNESS) ? value(STAR_BRIGHTNESS, tick) : original;
    }

    @ModifyArg(method={"renderClouds","renderCloudsFancy_MITE"}, index=3, require=7,
            at=@At(value="INVOKE", target="Lorg/lwjgl/opengl/GL11;glColor4f(FFFF)V"))
    private float highway$alpha(float alpha) {
        // Leave the white/opaque GL state restore at the end of each pass intact.
        return alpha == .8f && has(CLOUD_COLOR) ? value(CLOUD_COLOR, 1).w() : alpha;
    }

    @ModifyArg(method={"renderCloudsFancy","renderCloudSide"}, index=3, require=6,
            at=@At(value="INVOKE", target="Lnet/minecraft/Tessellator;setColorRGBA_F(FFFF)V"))
    private float highway$vertexAlpha(float alpha) {
        return has(CLOUD_COLOR) ? value(CLOUD_COLOR, 1).w() : alpha;
    }

    @ModifyExpressionValue(method={"renderClouds","renderCloudsFancy","renderCloudsFancy_MITE","renderCloudSide",
            "canViewerSeeCloudTopsFancy","canViewerSeeCloudBottomsFancy"},
            at=@At(value="INVOKE", target="Lnet/minecraft/WorldProvider;getCloudHeight()F"), require=6)
    private float highway$height(float original) { return has(CLOUD_HEIGHT) ? value(CLOUD_HEIGHT, 1) : original; }

    @ModifyExpressionValue(method={"renderClouds","renderCloudsFancy","renderCloudsFancy_MITE","renderCloudSide"},
            at=@At(value="INVOKE", target="Lnet/minecraft/WorldClient;getCloudColour(F)Lnet/minecraft/Vec3;"), require=4)
    private Vec3 highway$cloud(Vec3 original, float tick) {
        if (!has(CLOUD_COLOR)) return original;
        var c = value(CLOUD_COLOR, tick);
        return Vec3.createVectorHelper(c.x(), c.y(), c.z());
    }
}
