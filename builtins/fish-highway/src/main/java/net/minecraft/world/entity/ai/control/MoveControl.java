package net.minecraft.world.entity.ai.control;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;

public class MoveControl<T extends Mob> implements Control {
    public static final float MIN_SPEED = 5.0E-4F;
    public static final float MIN_SPEED_SQR = 2.5000003E-7F;
    protected static final int MAX_TURN = 90;
    protected final T mob;
    protected double wantedX;
    protected double wantedY;
    protected double wantedZ;
    protected double speedModifier;
    protected float strafeForwards;
    protected float strafeRight;
    protected MoveControl.Operation operation = MoveControl.Operation.WAIT;

    public MoveControl(T mob) {
        this.mob = mob;
    }

    public boolean hasWanted() {
        return this.operation == MoveControl.Operation.MOVE_TO;
    }

    public double getSpeedModifier() {
        return this.speedModifier;
    }

    public void setWantedPosition(double x, double y, double z, double speedModifier) {
        this.wantedX = x;
        this.wantedY = y;
        this.wantedZ = z;
        this.speedModifier = speedModifier;
        if (this.operation != MoveControl.Operation.JUMPING) {
            this.operation = MoveControl.Operation.MOVE_TO;
        }
    }

    public void strafe(float forwards, float right) {
        this.operation = MoveControl.Operation.STRAFE;
        this.strafeForwards = forwards;
        this.strafeRight = right;
        this.speedModifier = 0.25;
    }

    public void tick() {
        if (this.operation == MoveControl.Operation.STRAFE) {
            float speed = (float)this.mob.getEntityAttributeValue(net.minecraft.SharedMonsterAttributes.movementSpeed);
            float speedModified = (float)this.speedModifier * speed;
            float xa = this.strafeForwards;
            float za = this.strafeRight;
            float dist = (float)Math.sqrt(xa * xa + za * za);
            if (dist < 1.0F) {
                dist = 1.0F;
            }

            dist = speedModified / dist;
            xa *= dist;
            za *= dist;
            float sin = Mth.sin(this.mob.rotationYaw * (float) (Math.PI / 180.0));
            float cos = Mth.cos(this.mob.rotationYaw * (float) (Math.PI / 180.0));
            float dx = xa * cos - za * sin;
            float dz = za * cos + xa * sin;
            if (!this.isWalkable(dx, dz)) {
                this.strafeForwards = 1.0F;
                this.strafeRight = 0.0F;
            }

            this.mob.setAIMoveSpeed(speedModified);
            this.mob.setMoveForward(this.strafeForwards);
            this.mob.moveStrafing = this.strafeRight;
            this.operation = MoveControl.Operation.WAIT;
        } else if (this.operation == MoveControl.Operation.MOVE_TO) {
            this.operation = MoveControl.Operation.WAIT;
            double xd = this.wantedX - this.mob.posX;
            double zd = this.wantedZ - this.mob.posZ;
            double yd = this.wantedY - this.mob.posY;
            double dd = xd * xd + yd * yd + zd * zd;
            if (dd < 2.5000003E-7F) {
                this.mob.setMoveForward(0.0F);
                return;
            }

            if (this.mob.isLookControlActive()) {
                float yRotD = (float)(Math.atan2(zd, xd) * 180.0F / (float)Math.PI) - 90.0F;
                this.mob.rotationYaw = this.rotlerp(this.mob.rotationYaw, yRotD, 90.0F);
            }

            this.mob.setAIMoveSpeed((float)(this.speedModifier * this.mob.getEntityAttributeValue(net.minecraft.SharedMonsterAttributes.movementSpeed)));
            BlockPos pos = this.mob.blockPosition();
            var world = this.mob.worldObj;
            var block = world.getBlock(pos.getX(), pos.getY(), pos.getZ());
            var shape = world.getCollisionBoundsCombined(pos.getX(), pos.getY(), pos.getZ(), this.mob);
            if (yd > this.mob.stepHeight && xd * xd + zd * zd < Math.max(1.0F, this.mob.width)
                    || shape != null && this.mob.posY < shape.maxY
                    && !(block instanceof net.minecraft.BlockDoor) && !(block instanceof net.minecraft.BlockFence)) {
                this.mob.getJumpControl().jump();
                this.operation = MoveControl.Operation.JUMPING;
            }
        } else if (this.operation == MoveControl.Operation.JUMPING) {
            this.mob.setAIMoveSpeed((float)(this.speedModifier * this.mob.getEntityAttributeValue(net.minecraft.SharedMonsterAttributes.movementSpeed)));
            if (this.mob.onGround || this.mob.isInWater() || this.mob.isInsideOfMaterial(net.minecraft.Material.lava)) {
                this.operation = MoveControl.Operation.WAIT;
            }
        } else {
            this.mob.setMoveForward(0.0F);
        }
    }

    private boolean isWalkable(float dx, float dz) {
        PathNavigation pathNavigation = this.mob.getNavigation();
        if (pathNavigation != null) {
            NodeEvaluator nodeEvaluator = pathNavigation.getNodeEvaluator();
            if (nodeEvaluator != null
                && nodeEvaluator.getPathType(this.mob, BlockPos.containing(this.mob.posX + dx, this.mob.getBlockPosY(), this.mob.posZ + dz))
                    != PathType.WALKABLE) {
                return false;
            }
        }

        return true;
    }

    protected float rotlerp(float a, float b, float max) {
        float diff = Mth.wrapDegrees(b - a);
        if (diff > max) {
            diff = max;
        }

        if (diff < -max) {
            diff = -max;
        }

        float result = a + diff;
        if (result < 0.0F) {
            result += 360.0F;
        } else if (result > 360.0F) {
            result -= 360.0F;
        }

        return result;
    }

    public double getWantedX() {
        return this.wantedX;
    }

    public double getWantedY() {
        return this.wantedY;
    }

    public double getWantedZ() {
        return this.wantedZ;
    }

    public void setWait() {
        this.operation = MoveControl.Operation.WAIT;
    }

    protected enum Operation {
        WAIT,
        MOVE_TO,
        STRAFE,
        JUMPING;
    }
}
