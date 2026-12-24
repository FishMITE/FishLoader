package org.moddedmite.fishloader.builtin.raytracing.game;

import net.minecraft.*;
import org.lwjglx.opengl.Display;
import org.moddedmite.fishloader.builtin.raytracing.scene.LightGrid;

/** Visual emitters only. Never change block light, mob spawning or inventory state. */
public final class DynamicLightTracker {
    private static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("fish.rtx.dynamicLights"))
            && !"false".equalsIgnoreCase(System.getProperty("fish.rtx.lights"));
    private static final int CAP = 16;
    private static final int METAL = 16;
    private final Source[] nearest = new Source[CAP];
    private int count;

    private record Source(double distance, double x, double y, double z, int kind, float intensity) {}

    private static int emission(ItemStack stack) {
        if (stack == null) return 0;
        var item = stack.getItem();
        if (item instanceof ItemBucket bucket && bucket.getContents() == Material.lava) return LightGrid.LAVA;
        if (!(item instanceof ItemBlock)) return 0;
        var block = BlockClassifier.registered(stack.itemID);
        if (block == null || block.blockID >= Block.lightValue.length || Block.lightValue[block.blockID] <= 0) return 0;
        return EmissiveRegistry.material(block);
    }

    public static int material(ItemStack stack) {
        int kind = ENABLED ? emission(stack) : 0;
        if (kind != 0 || stack == null) return kind;
        var item = stack.getItem();
        return item != null && item.isTool() && item.getHardestMetalMaterial() != null ? METAL : 0;
    }

    private static float flicker(int kind, int id, double time) {
        if (kind != LightGrid.TORCH && kind != LightGrid.FIRE && kind != LightGrid.LAVA) return 1;
        double phase = time + id * .718;
        return (float)(1 + .045*Math.sin(.63*phase) + .022*Math.sin(1.37*phase));
    }

    private void offer(Source source, int limit) {
        int i = count;
        while (i > 0 && nearest[i-1].distance > source.distance) {
            if (i < limit) nearest[i] = nearest[i-1];
            i--;
        }
        if (i < limit) {
            nearest[i] = source;
            count = Math.min(limit, count+1);
        }
    }

    void collect(EntityLivingBase view, double tick, double x, double y, double z) {
        if (!ENABLED) return;
        count = 0;
        double time = view.worldObj.getTotalWorldTime() + tick;
        int held = emission(view.getHeldItemStack());
        boolean first = Minecraft.getMinecraft().gameSettings.thirdPersonView == 0;
        if (held != 0) {
            double yaw = Math.toRadians(view.rotationYaw);
            Display.rtxLight(x - .38*Math.cos(yaw), y + view.getEyeHeight() - .22, z - .38*Math.sin(yaw),
                    held, flicker(held,view.entityId,time), first);
        }
        int limit = held == 0 ? CAP : CAP-1;
        for (Object object : view.worldObj.loadedEntityList) {
            if (!(object instanceof Entity entity) || entity.isDead) continue;
            double ex = entity.lastTickPosX + (entity.posX - entity.lastTickPosX)*tick;
            double ey = entity.lastTickPosY + (entity.posY - entity.lastTickPosY)*tick;
            double ez = entity.lastTickPosZ + (entity.posZ - entity.lastTickPosZ)*tick;
            double d = (ex-x)*(ex-x) + (ey-y)*(ey-y) + (ez-z)*(ez-z);
            if (d > 40*40 || !Double.isFinite(d)) continue;
            if (entity.isBurning()) {
                offer(new Source(d,ex,ey-entity.yOffset+entity.height*.6,ez,LightGrid.FIRE,
                        flicker(LightGrid.FIRE,entity.entityId,time)),limit);
            }
            if (entity == view) continue;
            int kind;
            if (entity instanceof EntityItem drop) {
                kind = emission(drop.getEntityItem());
                ey += .2;
            } else if (entity instanceof EntityLivingBase living) {
                kind = emission(living.getHeldItemStack());
                if (kind == 0) continue;
                double yaw = Math.toRadians(entity.rotationYaw);
                ex -= .42*Math.cos(yaw) + .25*Math.sin(yaw);
                ez += .25*Math.cos(yaw) - .42*Math.sin(yaw);
                ey += living.getEyeHeight() - .3;
            } else continue;
            if (kind != 0) offer(new Source(d,ex,ey,ez,kind,flicker(kind,entity.entityId,time)),limit);
        }
        for (int i = 0; i < count; i++) {
            var light = nearest[i];
            Display.rtxLight(light.x,light.y,light.z,light.kind,light.intensity,false);
        }
    }
}
