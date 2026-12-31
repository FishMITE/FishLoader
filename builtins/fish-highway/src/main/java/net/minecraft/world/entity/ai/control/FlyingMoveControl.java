package net.minecraft.world.entity.ai.control;

import net.minecraft.world.entity.Mob;

public class FlyingMoveControl<T extends Mob> extends MoveControl<T> {
    private final int maxTurn;
    private final boolean hoversInPlace;

    public FlyingMoveControl(T mob, int maxTurn, boolean hoversInPlace) {
        super(mob);
        this.maxTurn = maxTurn;
        this.hoversInPlace = hoversInPlace;
    }

    @Override
    public void tick() {
        if (this.operation == MoveControl.Operation.MOVE_TO) {
            this.operation = MoveControl.Operation.WAIT;
            this.mob.setNoGravity(true);
            double xd = this.wantedX - this.mob.posX;
            double yd = this.wantedY - this.mob.posY;
            double zd = this.wantedZ - this.mob.posZ;
            double dd = xd * xd + yd * yd + zd * zd;
            if (dd < 2.5000003E-7F) {
                this.mob.setYya(0.0F);
                this.mob.setMoveForward(0.0F);
                return;
            }

            float yRotD = (float)(Math.atan2(zd, xd) * 180.0F / (float)Math.PI) - 90.0F;
            this.mob.rotationYaw = this.rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
            float speed;
            if (this.mob.onGround) {
                speed = (float)(this.speedModifier * this.mob.getEntityAttributeValue(net.minecraft.SharedMonsterAttributes.movementSpeed));
            } else {
                speed = (float)(this.speedModifier * this.mob.getFlyingSpeed());
            }

            this.mob.setAIMoveSpeed(speed);
            double sd = Math.sqrt(xd * xd + zd * zd);
            if (Math.abs(yd) > 1.0E-5F || Math.abs(sd) > 1.0E-5F) {
                float xRotD = (float)(-(Math.atan2(yd, sd) * 180.0F / (float)Math.PI));
                this.mob.rotationPitch = this.rotlerp(this.mob.rotationPitch, xRotD, this.maxTurn);
                this.mob.setYya(yd > 0.0 ? speed : -speed);
            }
        } else {
            if (!this.hoversInPlace) {
                this.mob.setNoGravity(false);
            }

            this.mob.setYya(0.0F);
            this.mob.setMoveForward(0.0F);
        }
    }
}
