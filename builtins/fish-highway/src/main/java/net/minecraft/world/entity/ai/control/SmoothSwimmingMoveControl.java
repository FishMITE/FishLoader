package net.minecraft.world.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

public class SmoothSwimmingMoveControl<T extends Mob> extends MoveControl<T> {
    private static final float FULL_SPEED_TURN_THRESHOLD = 10.0F;
    private static final float STOP_TURN_THRESHOLD = 60.0F;
    private final int maxTurnX;
    private final int maxTurnY;
    private final float inWaterSpeedModifier;
    private final float outsideWaterSpeedModifier;
    private final boolean applyGravity;

    public SmoothSwimmingMoveControl(T mob, int maxTurnX, int maxTurnY, float inWaterSpeedModifier, float outsideWaterSpeedModifier, boolean applyGravity) {
        super(mob);
        this.maxTurnX = maxTurnX;
        this.maxTurnY = maxTurnY;
        this.inWaterSpeedModifier = inWaterSpeedModifier;
        this.outsideWaterSpeedModifier = outsideWaterSpeedModifier;
        this.applyGravity = applyGravity;
    }

    @Override
    public void tick() {
        if (this.applyGravity && this.mob.isInWater()) {
            this.mob.motionY += 0.005;
        }

        if (this.operation == MoveControl.Operation.MOVE_TO && !this.mob.getNavigation().isDone()) {
            double xd = this.wantedX - this.mob.posX;
            double yd = this.wantedY - this.mob.posY;
            double zd = this.wantedZ - this.mob.posZ;
            double dd = xd * xd + yd * yd + zd * zd;
            if (dd < 2.5000003E-7F) {
                this.mob.setMoveForward(0.0F);
            } else {
                float yRotD = (float)(Math.atan2(zd, xd) * 180.0F / (float)Math.PI) - 90.0F;
                this.mob.rotationYaw = this.rotlerp(this.mob.rotationYaw, yRotD, this.maxTurnY);
                this.mob.renderYawOffset = this.mob.rotationYaw;
                this.mob.rotationYawHead = this.mob.rotationYaw;
                float speed = (float)(this.speedModifier * this.mob.getEntityAttributeValue(net.minecraft.SharedMonsterAttributes.movementSpeed));
                if (this.mob.isInWater()) {
                    this.mob.setAIMoveSpeed(speed * this.inWaterSpeedModifier);
                    double sqrt = Math.sqrt(xd * xd + zd * zd);
                    if (Math.abs(yd) > 1.0E-5F || Math.abs(sqrt) > 1.0E-5F) {
                        float xRotD = -((float)(Math.atan2(yd, sqrt) * 180.0F / (float)Math.PI));
                        xRotD = Math.clamp(Mth.wrapDegrees(xRotD), -this.maxTurnX, this.maxTurnX);
                        this.mob.rotationPitch = this.rotateTowards(this.mob.rotationPitch, xRotD, 5.0F);
                    }

                    float cos = Mth.cos(this.mob.rotationPitch * (float) (Math.PI / 180.0));
                    float sin = Mth.sin(this.mob.rotationPitch * (float) (Math.PI / 180.0));
                    this.mob.moveForward = cos * speed;
                    this.mob.yya = -sin * speed;
                } else {
                    float leftToTurn = Math.abs(Mth.wrapDegrees(this.mob.rotationYaw - yRotD));
                    float turningSpeedFactor = getTurningSpeedFactor(leftToTurn);
                    this.mob.setAIMoveSpeed(speed * this.outsideWaterSpeedModifier * turningSpeedFactor);
                }
            }
        } else {
            this.mob.setAIMoveSpeed(0.0F);
            this.mob.moveStrafing = 0.0F;
            this.mob.setYya(0.0F);
            this.mob.setMoveForward(0.0F);
        }
    }

    private static float getTurningSpeedFactor(float leftToTurn) {
        return 1.0F - Math.clamp((leftToTurn - 10.0F) / 50.0F, 0.0F, 1.0F);
    }
}
