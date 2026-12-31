package net.minecraft.world.entity.ai.control;

import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public class StandardLookControl implements LookControl {
    protected final Mob mob;
    protected float yMaxRotSpeed;
    protected float xMaxRotAngle;
    protected int lookAtCooldown;
    protected double wantedX;
    protected double wantedY;
    protected double wantedZ;

    public StandardLookControl(Mob mob) {
        this.mob = mob;
    }

    @Override
    public void setLookAt(double x, double y, double z) {
        this.setLookAt(x, y, z, this.mob.getHeadRotSpeed(), this.mob.getMaxHeadXRot());
    }

    @Override
    public void setLookAt(double x, double y, double z, float yMaxRotSpeed, float xMaxRotAngle) {
        this.wantedX = x;
        this.wantedY = y;
        this.wantedZ = z;
        this.yMaxRotSpeed = yMaxRotSpeed;
        this.xMaxRotAngle = xMaxRotAngle;
        this.lookAtCooldown = 2;
    }

    @Override
    public void tick() {
        if (this.resetXRotOnTick()) {
            this.mob.rotationPitch = 0.0F;
        }

        if (this.lookAtCooldown > 0) {
            this.lookAtCooldown--;
            this.getYRotD().ifPresent(yRotD -> this.mob.rotationYawHead = this.rotateTowards(this.mob.rotationYawHead, yRotD, this.yMaxRotSpeed));
            this.getXRotD().ifPresent(xRotD -> this.mob.rotationPitch = this.rotateTowards(this.mob.rotationPitch, xRotD, this.xMaxRotAngle));
        } else {
            this.mob.rotationYawHead = this.rotateTowards(this.mob.rotationYawHead, this.mob.renderYawOffset, 10.0F);
        }

        this.clampHeadRotationToBody();
    }

    protected void clampHeadRotationToBody() {
        if (!this.mob.getNavigation().isDone()) {
            this.mob.rotationYawHead = Mth.rotateIfNecessary(this.mob.rotationYawHead, this.mob.renderYawOffset, this.mob.getMaxHeadYRot());
        }
    }

    protected boolean resetXRotOnTick() {
        return true;
    }

    @Override
    public boolean isLookingAtTarget() {
        return this.lookAtCooldown > 0;
    }

    @Override
    public Vec3 getWantedPosition() {
        return new Vec3(this.wantedX, this.wantedY, this.wantedZ);
    }

    protected Optional<Float> getXRotD() {
        double xd = this.wantedX - this.mob.posX;
        double yd = this.wantedY - (mob.posY + mob.getEyeHeight());
        double zd = this.wantedZ - this.mob.posZ;
        double sd = Math.sqrt(xd * xd + zd * zd);
        return !(Math.abs(yd) > 1.0E-5F) && !(Math.abs(sd) > 1.0E-5F) ? Optional.empty() : Optional.of((float)(-(Math.atan2(yd, sd) * 180.0F / (float)Math.PI)));
    }

    protected Optional<Float> getYRotD() {
        double xd = this.wantedX - this.mob.posX;
        double zd = this.wantedZ - this.mob.posZ;
        return !(Math.abs(zd) > 1.0E-5F) && !(Math.abs(xd) > 1.0E-5F)
            ? Optional.empty()
            : Optional.of((float)(Math.atan2(zd, xd) * 180.0F / (float)Math.PI) - 90.0F);
    }
}
