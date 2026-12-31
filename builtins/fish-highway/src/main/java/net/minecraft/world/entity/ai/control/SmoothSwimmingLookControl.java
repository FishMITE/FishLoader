package net.minecraft.world.entity.ai.control;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

public class SmoothSwimmingLookControl extends StandardLookControl {
    private final int maxYRotFromCenter;
    private static final int HEAD_TILT_X = 10;
    private static final int HEAD_TILT_Y = 20;

    public SmoothSwimmingLookControl(Mob mob, int maxYRotFromCenter) {
        super(mob);
        this.maxYRotFromCenter = maxYRotFromCenter;
    }

    @Override
    public void tick() {
        if (this.lookAtCooldown > 0) {
            this.lookAtCooldown--;
            this.getYRotD().ifPresent(yRotD -> this.mob.rotationYawHead = this.rotateTowards(this.mob.rotationYawHead, yRotD + 20.0F, this.yMaxRotSpeed));
            this.getXRotD().ifPresent(xRotD -> this.mob.rotationPitch = this.rotateTowards(this.mob.rotationPitch, xRotD + 10.0F, this.xMaxRotAngle));
        } else {
            if (this.mob.getNavigation().isDone()) {
                this.mob.rotationPitch = this.rotateTowards(this.mob.rotationPitch, 0.0F, 5.0F);
            }

            this.mob.rotationYawHead = this.rotateTowards(this.mob.rotationYawHead, this.mob.renderYawOffset, this.yMaxRotSpeed);
        }

        float headDiffBody = Mth.wrapDegrees(this.mob.rotationYawHead - this.mob.renderYawOffset);
        if (headDiffBody < -this.maxYRotFromCenter) {
            this.mob.renderYawOffset -= 4.0F;
        } else if (headDiffBody > this.maxYRotFromCenter) {
            this.mob.renderYawOffset += 4.0F;
        }
    }
}
