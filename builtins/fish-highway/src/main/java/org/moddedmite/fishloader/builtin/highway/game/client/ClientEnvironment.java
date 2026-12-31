package org.moddedmite.fishloader.builtin.highway.game.client;

import net.minecraft.*;
import net.minecraft.client.particle.ClientParticles;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.*;
import net.minecraft.world.phys.Vec3;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;

public final class ClientEnvironment {
    private static final EnvironmentAttributeProbe PROBE = new EnvironmentAttributeProbe();
    private static final RandomSource RANDOM = RandomSource.create();
    private static TimelineReload state;
    private static Entity camera;

    public static void tick(Minecraft mc) {
        var eye = mc.renderViewEntity;
        if (eye != camera || mc.theWorld == null || eye == null || eye.worldObj != mc.theWorld) {
            PROBE.reset();
            camera = null;
            state = null;
            if (eye == null || mc.theWorld == null || eye.worldObj != mc.theWorld) return;
            camera = eye;
        }
        if (mc.isGamePaused) return;
        state = ((TimelineReload.Access)(World)mc.theWorld).highway$timelines();
        PROBE.tick(mc.theWorld, new Vec3(eye.posX, eye.posY + eye.getEyeHeight(), eye.posZ));
        var env = state.get();
        if (env.hasLayer(AMBIENT_PARTICLES)) {
            // ClientLevel.animateTick samples two triangular distributions around the camera.
            for (int i = 0; i < 667; i++) {
                animate(mc.theWorld, env, 16);
                animate(mc.theWorld, env, 32);
            }
        }
    }

    private static void animate(World world, EnvironmentAttributeSystem env, int radius) {
        int x = (int)Math.floor(camera.posX) + RANDOM.nextInt(radius) - RANDOM.nextInt(radius);
        int y = (int)Math.floor(camera.posY) + RANDOM.nextInt(radius) - RANDOM.nextInt(radius);
        int z = (int)Math.floor(camera.posZ) + RANDOM.nextInt(radius) - RANDOM.nextInt(radius);
        if (!world.blockExists(x,y,z) || world.isBlockNormalCube(x,y,z)) return;
        for (var particle : env.getValue(AMBIENT_PARTICLES, new net.minecraft.core.BlockPos(x,y,z))) {
            if (particle.canSpawn(RANDOM)) ClientParticles.addParticle(particle.particle(),
                    x + RANDOM.nextDouble(), y + RANDOM.nextDouble(), z + RANDOM.nextDouble(), 0, 0, 0);
        }
    }

    public static boolean has(EnvironmentAttribute<?> key) {
        return state != null && camera.worldObj == Minecraft.getMinecraft().theWorld
                && (state.configured(key) || PROBE.hasBiomeValue(key));
    }

    public static <T> T value(EnvironmentAttribute<T> key, float tick) {
        return PROBE.getValue(key, tick);
    }

    public static net.minecraft.Vec3 color(EnvironmentAttribute<org.joml.Vector3fc> key, float tick, net.minecraft.Vec3 original) {
        if (!has(key)) return original;
        var c = value(key, tick);
        return net.minecraft.Vec3.createVectorHelper(c.x(), c.y(), c.z());
    }
}
