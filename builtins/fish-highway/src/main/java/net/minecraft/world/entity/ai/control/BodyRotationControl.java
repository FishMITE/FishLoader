package net.minecraft.world.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

public class BodyRotationControl implements Control {
    private final Mob mob;
    private static final int HEAD_STABLE_ANGLE = 15;
    private static final int DELAY_UNTIL_STARTING_TO_FACE_FORWARD = 10;
    private static final int HOW_LONG_IT_TAKES_TO_FACE_FORWARD = 10;
    private int headStableTime;
    private float lastStableYHeadRot;

    public BodyRotationControl(Mob mob) {
        this.mob = mob;
    }

    public void clientTick() {
        if (this.isMoving()) {
            this.mob.renderYawOffset = this.mob.rotationYaw;
            this.rotateHeadIfNecessary();
            this.lastStableYHeadRot = this.mob.rotationYawHead;
            this.headStableTime = 0;
        } else {
            if (this.notCarryingMobPassengers()) {
                if (Math.abs(this.mob.rotationYawHead - this.lastStableYHeadRot) > 15.0F) {
                    this.headStableTime = 0;
                    this.lastStableYHeadRot = this.mob.rotationYawHead;
                    this.rotateBodyIfNecessary();
                } else {
                    this.headStableTime++;
                    if (this.headStableTime > 10) {
                        this.rotateHeadTowardsFront();
                    }
                }
            }
        }
    }

    private void rotateBodyIfNecessary() {
        this.mob.renderYawOffset = Mth.rotateIfNecessary(this.mob.renderYawOffset, this.mob.rotationYawHead, this.mob.getMaxHeadYRot());
    }

    private void rotateHeadIfNecessary() {
        this.mob.rotationYawHead = Mth.rotateIfNecessary(this.mob.rotationYawHead, this.mob.renderYawOffset, this.mob.getMaxHeadYRot());
    }

    private void rotateHeadTowardsFront() {
        int timeSinceStartingToFaceForward = this.headStableTime - 10;
        float faceForwardFraction = Math.clamp(timeSinceStartingToFaceForward / 10.0F, 0.0F, 1.0F);
        float angleRemainingUntilFacingForward = this.mob.getMaxHeadYRot() * (1.0F - faceForwardFraction);
        this.mob.renderYawOffset = Mth.rotateIfNecessary(this.mob.renderYawOffset, this.mob.rotationYawHead, angleRemainingUntilFacingForward);
    }

    private boolean notCarryingMobPassengers() {
        return !(this.mob.riddenByEntity instanceof Mob);
    }

    private boolean isMoving() {
        double xd = this.mob.posX - this.mob.prevPosX;
        double zd = this.mob.posZ - this.mob.prevPosZ;
        return xd * xd + zd * zd > 2.5000003E-7F;
    }
}
