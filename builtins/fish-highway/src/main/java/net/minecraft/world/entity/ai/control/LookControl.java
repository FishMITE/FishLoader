package net.minecraft.world.entity.ai.control;

import net.minecraft.Entity;
import net.minecraft.world.phys.Vec3;

public interface LookControl extends Control {
    default void setLookAt(Vec3 vec) {
        this.setLookAt(vec.x, vec.y, vec.z);
    }

    default void setLookAt(Entity target) {
        this.setLookAt(target.posX, (target.posY + target.getEyeHeight()), target.posZ);
    }

    default void setLookAt(Entity target, float yMaxRotSpeed, float xMaxRotAngle) {
        this.setLookAt(target.posX, (target.posY + target.getEyeHeight()), target.posZ, yMaxRotSpeed, xMaxRotAngle);
    }

    void setLookAt(double x, double y, double z);

    void setLookAt(double x, double y, double z, float yMaxRotSpeed, float xMaxRotAngle);

    void tick();

    boolean isLookingAtTarget();

    Vec3 getWantedPosition();
}
