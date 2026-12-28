package net.minecraft.world.entity.ai.behavior;

import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.Vec3;
import net.minecraft.core.BlockPos;

public class EntityTracker implements PositionTracker {
    private final Entity entity;
    private final boolean trackEyeHeight;
    private final boolean targetEyeHeight;

    public EntityTracker(Entity entity, boolean trackEyeHeight) {
        this(entity, trackEyeHeight, false);
    }

    public EntityTracker(Entity entity, boolean trackEyeHeight, boolean targetEyeHeight) {
        this.entity = entity;
        this.trackEyeHeight = trackEyeHeight;
        this.targetEyeHeight = targetEyeHeight;
    }

    @Override
    public Vec3 currentPosition() {
        return Vec3.createVectorHelper(entity.posX, entity.posY + (trackEyeHeight ? entity.getEyeHeight() : 0), entity.posZ);
    }

    @Override
    public BlockPos currentBlockPosition() {
        return new BlockPos((int)Math.floor(entity.posX), (int)Math.floor(entity.posY + (targetEyeHeight ? entity.getEyeHeight() : 0)),
            (int)Math.floor(entity.posZ));
    }

    @Override
    public boolean isVisibleBy(EntityLivingBase body) {
        return entity.worldObj == body.worldObj && entity.isEntityAlive() && body.canSeeEntity(entity);
    }

    public Entity getEntity() {
        return this.entity;
    }

    @Override
    public String toString() {
        return "EntityTracker for " + this.entity;
    }
}
